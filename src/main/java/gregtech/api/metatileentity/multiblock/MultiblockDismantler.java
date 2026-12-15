package gregtech.api.metatileentity.multiblock;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pattern.CommittedStructureGraph;
import gregtech.api.pattern.PieceRuntime;
import gregtech.api.pattern.StructureIterateResult;
import gregtech.api.pattern.StructureOperationRequest;
import gregtech.api.pattern.StructureOrientation;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Dismantles formed multiblock structures and collects canonical formed block positions.
 *
 * <p>Shared by both structure dismantling and the multiblock mover so position enumeration has a single
 * fail-fast implementation: iteration failures propagate instead of silently dismantling or moving a
 * partial coordinate set.
 */
public final class MultiblockDismantler {

    private static final ItemStackHashStrategy DROP_MERGE_STRATEGY = ItemStackHashStrategy.comparingAllButCount();

    private MultiblockDismantler() {}

    /**
     * Dismantles a formed multiblock structure on the server, recovering every block and machine drop at the player.
     *
     * @return {@code true} if at least one structure block was removed
     */
    public static boolean dismantle(@NotNull MultiblockControllerBase controller, @NotNull EntityPlayer player) {
        World world = controller.getWorld();
        if (world == null || world.isRemote || !controller.isStructureFormed()) {
            return false;
        }
        if (!canPlayerEditWorld(player.isSpectator(), player.capabilities.allowEdit)) {
            GTLog.logger.warn("[Dismantle] Player {} cannot edit world for {} at {}; aborting",
                    player.getName(), controller.getMetaName(), controller.getPos());
            return false;
        }

        BlockPos controllerPos = controller.getPos().toImmutable();
        Set<BlockPos> rawPositions = collectFormedPositions(world, controller);
        List<BlockPos> removalOrder = prepareRemovalOrder(rawPositions, controllerPos);
        if (removalOrder.isEmpty()) {
            GTLog.logger.warn("[Dismantle] Could not enumerate the structure of {} at {}; refusing to remove only the controller",
                    controller.getMetaName(), controllerPos);
            return false;
        }

        // Refuse before mutating the world if any part of the structure is in an unloaded chunk.
        if (!world.isBlockLoaded(controllerPos)) {
            GTLog.logger.warn("[Dismantle] Controller position {} of {} is not loaded; aborting",
                    controllerPos, controller.getMetaName());
            return false;
        }
        for (BlockPos pos : removalOrder) {
            if (!world.isBlockLoaded(pos)) {
                GTLog.logger.warn("[Dismantle] Structure position {} of {} is not loaded; aborting",
                        pos, controller.getMetaName());
                return false;
            }
        }
        BlockPos unmodifiablePos = findUnmodifiablePosition(
                controllerPos, removalOrder, pos -> world.isBlockModifiable(player, pos));
        if (unmodifiablePos != null) {
            GTLog.logger.warn("[Dismantle] Player {} cannot modify position {} of {} at {}; aborting",
                    player.getName(), unmodifiablePos, controller.getMetaName(), controllerPos);
            return false;
        }

        // Invalidate before removing blocks so block updates never re-check a half-dismantled structure.
        controller.invalidateStructure();

        List<ItemStack> drops = new ArrayList<>();
        int removed = 0;
        for (BlockPos pos : removalOrder) {
            removed += removeBlock(world, pos, player, drops);
        }
        // Remove the controller last so world/pos remain valid while processing parts above.
        removed += removeBlock(world, controllerPos, player, drops);

        GTUtility.spawnDropsAtPlayer(mergeDrops(drops), player, world, player.getRNG());
        if (removed == 0) {
            GTLog.logger.warn("[Dismantle] {} at {} is formed but no structure block could be removed",
                    controller.getMetaName(), controllerPos);
        } else {
            GTLog.logger.debug("[Dismantle] {} at {} removed {} structure blocks",
                    controller.getMetaName(), controllerPos, removed);
        }
        return removed > 0;
    }

    /**
     * Collects every world position belonging to a formed multiblock structure.
     *
     * <p>Unions the committed graph, validated per-piece runtimes, and attached multiblock parts. Only when no
     * published state is present does it re-traverse the runtime template, failing fast on any iteration error.
     */
    @NotNull
    public static Set<BlockPos> collectFormedPositions(@NotNull World world,
                                                       @NotNull MultiblockControllerBase controller) {
        Set<BlockPos> positions = new LinkedHashSet<>();
        StructureRuntime runtime = controller.getStructureRuntime();
        if (runtime != null) {
            CommittedStructureGraph graph = runtime.getCommittedGraph();
            if (graph != null) {
                for (Long packed : graph.getPositionIndex().getAllFormedPositions()) {
                    positions.add(BlockPos.fromLong(packed));
                }
            }
            if (controller.pieceRuntimes != null) {
                for (PieceRuntime pieceRuntime : controller.pieceRuntimes.getAll()) {
                    if (!pieceRuntime.isValidated()) continue;
                    for (Long packed : pieceRuntime.getPositions()) {
                        positions.add(BlockPos.fromLong(packed));
                    }
                }
            }
        }
        for (IMultiblockPart part : controller.getMultiblockParts()) {
            if (part instanceof MetaTileEntity metaTileEntity) {
                positions.add(metaTileEntity.getPos().toImmutable());
            }
        }
        if (positions.isEmpty() && runtime != null) {
            StructureOperationRequest request = StructureOperationRequest.iterate(
                    world, controller.getPos(), StructureOrientation.fromController(controller), controller);
            StructureIterateResult result = runtime.getMultiPiecePattern() == null
                    ? runtime.iterateSingleResult(request)
                    : runtime.iterateMultiPiece(request);
            for (Long packed : result.getPositions()) {
                positions.add(BlockPos.fromLong(packed));
            }
            positions.addAll(result.getBlocks().keySet());
        }
        return positions;
    }

    /**
     * Builds the deterministic block removal list excluding the controller position itself.
     * Returns an empty list if no non-controller blocks exist.
     */
    @NotNull
    public static List<BlockPos> prepareRemovalOrder(@NotNull Set<BlockPos> rawPositions,
                                                     @NotNull BlockPos controllerPos) {
        if (rawPositions.isEmpty()) {
            return Collections.emptyList();
        }
        BlockPos immutableController = controllerPos.toImmutable();
        List<BlockPos> order = new ArrayList<>(rawPositions.size());
        for (BlockPos pos : rawPositions) {
            BlockPos immutable = pos.toImmutable();
            if (!immutable.equals(immutableController)) {
                order.add(immutable);
            }
        }
        return order;
    }

    static boolean canPlayerEditWorld(boolean spectator, boolean allowEdit) {
        return !spectator && allowEdit;
    }

    @Nullable
    static BlockPos findUnmodifiablePosition(@NotNull BlockPos controllerPos,
                                             @NotNull List<BlockPos> removalOrder,
                                             @NotNull Predicate<BlockPos> blockModifiable) {
        if (!blockModifiable.test(controllerPos)) {
            return controllerPos;
        }
        for (BlockPos pos : removalOrder) {
            if (!blockModifiable.test(pos)) {
                return pos;
            }
        }
        return null;
    }

    private static int removeBlock(@NotNull World world, @NotNull BlockPos pos,
                                   @NotNull EntityPlayer player, @NotNull List<ItemStack> drops) {
        IBlockState blockState = world.getBlockState(pos);
        if (blockState.getBlock().isAir(blockState, world, pos)) {
            return 0;
        }

        TileEntity tileEntity = world.getTileEntity(pos);
        MetaTileEntity metaTileEntity = tileEntity instanceof IGregTechTileEntity gregTechTileEntity
                ? gregTechTileEntity.getMetaTileEntity()
                : null;
        if (metaTileEntity != null) {
            if (metaTileEntity.shouldDropWhenDestroyed()) {
                drops.add(createMachineDrop(metaTileEntity));
                metaTileEntity.getDrops(drops, player);
            }
        } else {
            drops.addAll(blockState.getBlock().getDrops(world, pos, blockState, 0));
        }

        world.setBlockToAir(pos);
        return 1;
    }

    @NotNull
    private static ItemStack createMachineDrop(@NotNull MetaTileEntity metaTileEntity) {
        ItemStack drop = metaTileEntity.getStackForm();
        NBTTagCompound itemData = new NBTTagCompound();
        metaTileEntity.writeItemStackData(itemData);
        if (!itemData.isEmpty()) {
            drop.setTagCompound(itemData);
        }
        if (metaTileEntity.getHolder() instanceof MetaTileEntityHolder holder && holder.hasCustomName()) {
            drop.setStackDisplayName(holder.getName());
        }
        return drop;
    }

    @NotNull
    private static List<ItemStack> mergeDrops(@NotNull List<ItemStack> drops) {
        if (drops.isEmpty()) {
            return Collections.emptyList();
        }
        Object2IntLinkedOpenCustomHashMap<ItemStack> totals =
                new Object2IntLinkedOpenCustomHashMap<>(DROP_MERGE_STRATEGY);
        for (ItemStack drop : drops) {
            if (drop.isEmpty()) {
                continue;
            }
            totals.addTo(GTUtility.copy(1, drop), drop.getCount());
        }
        List<ItemStack> merged = new ArrayList<>(totals.size());
        for (Object2IntMap.Entry<ItemStack> entry : totals.object2IntEntrySet()) {
            ItemStack prototype = entry.getKey();
            int remaining = entry.getIntValue();
            int maxStack = Math.max(1, prototype.getMaxStackSize());
            while (remaining > 0) {
                int chunk = Math.min(maxStack, remaining);
                merged.add(GTUtility.copy(chunk, prototype));
                remaining -= chunk;
            }
        }
        return merged;
    }
}
