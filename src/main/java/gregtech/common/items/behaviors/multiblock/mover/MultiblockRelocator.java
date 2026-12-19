package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IElectricItem;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.StructureFailureTrace;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.util.GTLog;
import gregtech.api.worldgen.generator.WorldHeightCompat;
import gregtech.common.ConfigHolder;
import gregtech.common.items.behaviors.ItemBehaviorMath;
import gregtech.common.items.behaviors.MultiblockToolBehavior;
import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager.MoverFailure;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;
import gregtech.common.items.behaviors.multiblock.mover.MultiblockSnapshot.BlockEntry;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Validates destinations, executes atomic multiblock relocation with in-memory rollback, settles EU cost,
 * synchronizes restored GT tile entities, and emits server-authoritative feedback effects.
 */
public final class MultiblockRelocator {

    public static final long ENERGY_CAPACITY = 64_000_000L;
    public static final int ENERGY_TIER = GTValues.IV;

    private MultiblockRelocator() {}

    public static boolean canEdit(@NotNull EntityPlayerMP player, @NotNull WorldServer world, @NotNull BlockPos pos) {
        ItemStack editingStack = player.getHeldItemMainhand();
        ItemStack offhand = player.getHeldItemOffhand();
        if (MultiblockToolBehavior.isMultiblockTool(offhand)) {
            editingStack = offhand;
        }
        return world.isBlockModifiable(player, pos) && player.canPlayerEdit(pos, EnumFacing.UP, editingStack);
    }

    public static int relocate(@NotNull EntityPlayerMP player, @NotNull UUID sessionId,
                               @NotNull MultiblockSnapshot selected, @NotNull RotationStep rotation,
                               @NotNull BlockPos targetControllerPos, @NotNull ItemStack mover,
                               long energyCost) throws MoverFailure {
        WorldServer world = player.getServerWorld();
        if (selected.getDimension() != world.provider.getDimension()) {
            throw new MoverFailure("gregtech.multiblock_mover.error.wrong_dimension");
        }
        if (selected.getControllerPos().equals(targetControllerPos)) {
            throw new MoverFailure("gregtech.multiblock_mover.error.same_position");
        }
        if (rotation != RotationStep.NONE && !ConfigHolder.multiblockMover.enableRotation) {
            throw new MoverFailure("gregtech.multiblock_mover.error.rotation_disabled");
        }
        double maxDistance = ConfigHolder.multiblockMover.maxDistance;
        if (player.getDistanceSqToCenter(targetControllerPos) > maxDistance * maxDistance) {
            throw new MoverFailure("gregtech.multiblock_mover.error.too_far");
        }

        MultiblockSnapshot current = MultiblockSnapshot.capture(player, selected.getControllerPos());
        if (!selected.contentEquals(current)) {
            throw new MoverFailure("gregtech.multiblock_mover.error.source_changed");
        }

        List<BlockEntry> transformed = current.rotate(rotation);
        Map<BlockPos, BlockEntry> destinations = buildDestinations(transformed, targetControllerPos);
        validateDestinations(player, world, current.getSourcePositions(), destinations);

        Set<BlockPos> affected = new HashSet<>(current.getSourcePositions());
        affected.addAll(destinations.keySet());
        Map<BlockPos, OriginalBlock> originals = captureOriginals(world, affected);

        MultiblockControllerBase oldController = requireController(world, current.getControllerPos());
        boolean energyConsumed = false;
        try {
            oldController.invalidateStructure();
            clearPositions(world, current.getSourcePositions());
            placeStates(world, destinations);
            placeTiles(world, destinations, current.getControllerPos());
            notifyPositions(world, affected, collectFluidPositions(destinations));

            MultiblockControllerBase restoredController = requireController(world, targetControllerPos);
            restoredController.checkStructurePattern();
            if (!restoredController.isStructureFormed()) {
                StructureRuntime runtime = restoredController.getStructureRuntime();
                StructureFailureTrace trace = runtime == null ? null : runtime.getLastFailure();
                throw new IllegalStateException("Restored GTCEu controller did not form at "
                        + targetControllerPos + "; front=" + restoredController.getFrontFacing()
                        + ", structureFront=" + restoredController.getFrontFacingForStructure()
                        + ", up=" + restoredController.getUpwardsFacing()
                        + ", failure=" + (trace == null ? "unavailable" : trace));
            }
            if (!consumeEnergy(player, mover, energyCost)) {
                throw new IllegalStateException("Mover energy changed during relocation");
            }
            energyConsumed = true;
            return current.getBlockCount();
        } catch (RuntimeException failure) {
            if (energyConsumed && !refundEnergy(player, mover, energyCost)) {
                GTLog.logger.error("Multiblock mover relocation {} could not refund {} EU", sessionId, energyCost);
            }
            GTLog.logger.error("Multiblock mover relocation {} failed; rolling back in memory", sessionId, failure);
            try {
                restoreOriginals(world, affected, originals);
                requireController(world, current.getControllerPos()).checkStructurePattern();
            } catch (RuntimeException rollbackFailure) {
                GTLog.logger.error("Multiblock mover rollback {} failed", sessionId, rollbackFailure);
                failure.addSuppressed(rollbackFailure);
                throw new MoverFailure("gregtech.multiblock_mover.error.rollback_failed", failure);
            }
            throw new MoverFailure("gregtech.multiblock_mover.error.move_failed", failure);
        }
    }

    @NotNull
    static Map<BlockPos, BlockEntry> buildDestinations(@NotNull List<BlockEntry> entries,
                                                       @NotNull BlockPos targetControllerPos) {
        Map<BlockPos, BlockEntry> result = new LinkedHashMap<>(entries.size());
        for (BlockEntry entry : entries) {
            result.put(targetControllerPos.add(entry.getRelativePos()), entry);
        }
        return result;
    }

    private static void validateDestinations(@NotNull EntityPlayerMP player, @NotNull WorldServer world,
                                             @NotNull Set<BlockPos> sourcePositions,
                                             @NotNull Map<BlockPos, BlockEntry> destinations) throws MoverFailure {
        int minY = WorldHeightCompat.minY(world);
        int maxYExclusive = minY == WorldHeightCompat.VANILLA_MIN_Y
                ? world.getActualHeight() : WorldHeightCompat.maxYExclusive(world);
        for (BlockPos pos : destinations.keySet()) {
            if (!MoverTransform.isWithinWorldHeight(pos.getY(), minY, maxYExclusive)) {
                throw new MoverFailure("gregtech.multiblock_mover.error.out_of_world");
            }
            if (!world.isBlockLoaded(pos, false)) {
                throw new MoverFailure("gregtech.multiblock_mover.error.chunk_unloaded");
            }
            if (!canEdit(player, world, pos)) {
                throw new MoverFailure("gregtech.multiblock_mover.error.no_permission");
            }
            if (sourcePositions.contains(pos)) {
                continue;
            }
            IBlockState existing = world.getBlockState(pos);
            if (!world.isAirBlock(pos) && !existing.getBlock().isReplaceable(world, pos)) {
                throw new MoverFailure("gregtech.multiblock_mover.error.blocked");
            }
            if (world.getTileEntity(pos) != null) {
                throw new MoverFailure("gregtech.multiblock_mover.error.blocked");
            }
        }
    }

    @NotNull
    private static Map<BlockPos, OriginalBlock> captureOriginals(@NotNull WorldServer world,
                                                                 @NotNull Set<BlockPos> positions) {
        Map<BlockPos, OriginalBlock> records = new HashMap<>(positions.size());
        for (BlockPos pos : positions) {
            TileEntity tile = world.getTileEntity(pos);
            records.put(pos.toImmutable(), new OriginalBlock(
                    world.getBlockState(pos),
                    tile == null ? null : tile.writeToNBT(new NBTTagCompound())));
        }
        return records;
    }

    private static void clearPositions(@NotNull WorldServer world, @NotNull Set<BlockPos> positions) {
        List<BlockPos> ordered = new ArrayList<>(positions);
        ordered.sort((left, right) -> Integer.compare(right.getY(), left.getY()));
        for (BlockPos pos : ordered) {
            if (world.getTileEntity(pos) != null) {
                world.removeTileEntity(pos);
            }
            if (!world.isAirBlock(pos)) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
            }
        }
    }

    private static void placeStates(@NotNull WorldServer world, @NotNull Map<BlockPos, BlockEntry> destinations) {
        // Place solid non-controller blocks before fluids, and controller last.
        for (Map.Entry<BlockPos, BlockEntry> entry : destinations.entrySet()) {
            BlockEntry block = entry.getValue();
            if (!block.isController() && !isFluid(block.getState())) {
                world.setBlockState(entry.getKey(), block.getState(), 2);
            }
        }
        for (Map.Entry<BlockPos, BlockEntry> entry : destinations.entrySet()) {
            BlockEntry block = entry.getValue();
            if (!block.isController() && isFluid(block.getState())) {
                world.setBlockState(entry.getKey(), block.getState(), 2);
            }
        }
        for (Map.Entry<BlockPos, BlockEntry> entry : destinations.entrySet()) {
            if (entry.getValue().isController()) {
                world.setBlockState(entry.getKey(), entry.getValue().getState(), 2);
            }
        }
    }

    private static void placeTiles(@NotNull WorldServer world, @NotNull Map<BlockPos, BlockEntry> destinations,
                                   @NotNull BlockPos sourceController) {
        for (Map.Entry<BlockPos, BlockEntry> entry : destinations.entrySet()) {
            BlockEntry block = entry.getValue();
            NBTTagCompound tileNbt = block.getTileNbtCopy();
            if (tileNbt == null) continue;
            BlockPos sourcePos = sourceController.add(block.getSourceRelativePos());
            MoverTransform.relocateMteNbt(tileNbt, sourcePos, entry.getKey());
            restoreTile(world, entry.getKey(), tileNbt);
        }
    }

    private static void restoreOriginals(@NotNull WorldServer world, @NotNull Set<BlockPos> affected,
                                         @NotNull Map<BlockPos, OriginalBlock> originals) {
        clearPositions(world, affected);
        for (Map.Entry<BlockPos, OriginalBlock> entry : originals.entrySet()) {
            if (entry.getValue().state.getBlock() != Blocks.AIR) {
                world.setBlockState(entry.getKey(), entry.getValue().state, 2);
            }
        }
        for (Map.Entry<BlockPos, OriginalBlock> entry : originals.entrySet()) {
            if (entry.getValue().tileNbt != null) {
                NBTTagCompound nbt = entry.getValue().tileNbt.copy();
                nbt.setInteger("x", entry.getKey().getX());
                nbt.setInteger("y", entry.getKey().getY());
                nbt.setInteger("z", entry.getKey().getZ());
                restoreTile(world, entry.getKey(), nbt);
            }
        }
        Set<BlockPos> fluids = new HashSet<>();
        for (Map.Entry<BlockPos, OriginalBlock> entry : originals.entrySet()) {
            if (isFluid(entry.getValue().state)) {
                fluids.add(entry.getKey());
            }
        }
        notifyPositions(world, affected, fluids);
    }

    private static void restoreTile(@NotNull WorldServer world, @NotNull BlockPos pos,
                                    @NotNull NBTTagCompound relocatedNbt) {
        TileEntity restored = TileEntity.create(world, relocatedNbt);
        if (restored == null) {
            throw new IllegalStateException("Could not create tile entity at " + pos);
        }
        if (world.getTileEntity(pos) != null) {
            world.removeTileEntity(pos);
        }
        world.setTileEntity(pos, restored);
        restored.validate();
        restored.markDirty();
        queueInitialMteSync(restored);
    }

    private static void queueInitialMteSync(@NotNull TileEntity tileEntity) {
        if (!(tileEntity instanceof MetaTileEntityHolder holder)) return;
        MetaTileEntity mte = holder.getMetaTileEntity();
        if (mte == null) {
            throw new IllegalStateException("Restored GT holder has no MetaTileEntity at " + holder.getPos());
        }
        holder.writeCustomData(GregtechDataCodes.INITIALIZE_MTE, buffer -> {
            buffer.writeVarInt(mte.getRegistry().getNetworkId());
            buffer.writeVarInt(mte.getRegistry().getIdByObjectName(mte.metaTileEntityId));
            mte.writeInitialSyncData(buffer);
        });
    }

    private static void notifyPositions(@NotNull WorldServer world, @NotNull Set<BlockPos> positions,
                                        @NotNull Set<BlockPos> protectedFluids) {
        for (BlockPos pos : positions) {
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
            world.markBlockRangeForRenderUpdate(pos, pos);
        }
        for (BlockPos pos : positions) {
            if (!MoverTransform.isFluidSensitivePosition(pos, protectedFluids)) {
                IBlockState state = world.getBlockState(pos);
                world.notifyNeighborsOfStateChange(pos, state.getBlock(), true);
            }
        }
    }

    @NotNull
    private static Set<BlockPos> collectFluidPositions(@NotNull Map<BlockPos, BlockEntry> destinations) {
        Set<BlockPos> fluids = new HashSet<>();
        for (Map.Entry<BlockPos, BlockEntry> entry : destinations.entrySet()) {
            if (isFluid(entry.getValue().getState())) {
                fluids.add(entry.getKey());
            }
        }
        return fluids;
    }

    private static boolean isFluid(@NotNull IBlockState state) {
        return state.getMaterial().isLiquid();
    }

    @NotNull
    private static MultiblockControllerBase requireController(@NotNull WorldServer world, @NotNull BlockPos pos) {
        TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof IGregTechTileEntity gregTechTile)
                || !(gregTechTile.getMetaTileEntity() instanceof MultiblockControllerBase controller)) {
            throw new IllegalStateException("GT multiblock controller missing at " + pos);
        }
        return controller;
    }

    public static boolean canConsumeEnergy(@NotNull EntityPlayerMP player, @NotNull ItemStack mover, long amount) {
        if (player.capabilities.isCreativeMode || amount <= 0) return true;
        IElectricItem electricItem = mover.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        return electricItem != null && electricItem.canUse(amount);
    }

    public static boolean consumeEnergy(@NotNull EntityPlayerMP player, @NotNull ItemStack mover, long amount) {
        if (player.capabilities.isCreativeMode || amount <= 0) return true;
        IElectricItem electricItem = mover.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        return consumeElectricItem(electricItem, amount);
    }

    static boolean consumeElectricItem(@Nullable IElectricItem electricItem, long amount) {
        if (amount <= 0) return true;
        if (electricItem == null || !electricItem.canUse(amount)) return false;
        long discharged = electricItem.discharge(amount, Integer.MAX_VALUE, true, false, false);
        if (discharged == amount) return true;
        if (discharged > 0) {
            electricItem.charge(discharged, Integer.MAX_VALUE, true, false);
        }
        return false;
    }

    public static boolean refundEnergy(@NotNull EntityPlayerMP player, @NotNull ItemStack mover, long amount) {
        if (player.capabilities.isCreativeMode || amount <= 0) return true;
        IElectricItem electricItem = mover.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        return electricItem != null && electricItem.charge(amount, Integer.MAX_VALUE, true, false) == amount;
    }

    public static void playSelectionEffect(@NotNull EntityPlayerMP player, @NotNull BlockPos controllerPos) {
        if (!ConfigHolder.multiblockMover.enableEffects) return;
        WorldServer world = player.getServerWorld();
        world.playSound(null, controllerPos, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP,
                SoundCategory.BLOCKS, 0.55F, 1.35F);
        spawnParticles(world, EnumParticleTypes.SPELL_WITCH, controllerPos, 12, 0.45D, 0.02D);
    }

    public static void playSuccessEffect(@NotNull EntityPlayerMP player, @NotNull BlockPos sourceController,
                                         @NotNull BlockPos targetController, int blockCount) {
        if (!ConfigHolder.multiblockMover.enableEffects) return;
        WorldServer world = player.getServerWorld();
        int count = ItemBehaviorMath.relocatorParticleCount(blockCount);
        world.playSound(null, sourceController, SoundEvents.ENTITY_ENDERMEN_TELEPORT,
                SoundCategory.BLOCKS, 0.65F, 0.85F);
        spawnParticles(world, EnumParticleTypes.PORTAL, sourceController, count, 0.6D, 0.08D);
        if (!sourceController.equals(targetController)) {
            world.playSound(null, targetController, SoundEvents.ENTITY_ENDERMEN_TELEPORT,
                    SoundCategory.BLOCKS, 0.8F, 1.15F);
            spawnParticles(world, EnumParticleTypes.PORTAL, targetController, count, 0.6D, 0.08D);
        }
    }

    public static void playCancelEffect(@NotNull EntityPlayerMP player, @NotNull BlockPos controllerPos) {
        if (!ConfigHolder.multiblockMover.enableEffects) return;
        WorldServer world = player.getServerWorld();
        world.playSound(null, controllerPos, SoundEvents.BLOCK_NOTE_HAT, SoundCategory.BLOCKS, 0.45F, 0.7F);
        spawnParticles(world, EnumParticleTypes.SMOKE_NORMAL, controllerPos, 8, 0.35D, 0.01D);
    }

    private static void spawnParticles(@NotNull WorldServer world, @NotNull EnumParticleTypes type,
                                       @NotNull BlockPos pos, int count, double spread, double speed) {
        world.spawnParticle(type, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                count, spread, spread, spread, speed);
    }

    private static final class OriginalBlock {

        private final IBlockState state;
        @Nullable
        private final NBTTagCompound tileNbt;

        private OriginalBlock(@NotNull IBlockState state, @Nullable NBTTagCompound tileNbt) {
            this.state = state;
            this.tileNbt = tileNbt == null ? null : tileNbt.copy();
        }
    }
}
