package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.storage.QuantumWorkbenchInventory;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.VanillaDoubleChestItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Queue;
import java.util.Set;

/**
 * Contract shared by everything that hosts the crafting station (workbench) GUI.
 * <p>
 * It is implemented by {@link MetaTileEntityWorkbench} and by
 * {@code gregtech.common.covers.CoverCraftingTable}, so that both open the exact same GUI
 * built by {@code gregtech.common.mui.widget.workbench.WorkbenchUI}.
 */
public interface IWorkbenchHolder {

    /**
     * @return the crafting logic driving the 3x3 grid and the crafting output
     */
    CraftingRecipeLogic getCraftingRecipeLogic();

    /**
     * @return the temporary/locked recipe memory
     */
    CraftingRecipeMemory getRecipeMemory();

    /**
     * @return the 3x3 crafting grid, one item per slot
     */
    ItemStackHandler getCraftingGrid();

    /**
     * @return the 2x9 inventory used as extra ingredient storage
     */
    ItemStackHandler getInternalInventory();

    /**
     * @return the 9 single item slots holding the tools used by the recipes
     */
    ItemStackHandler getToolInventory();

    /**
     * @return the inventories found around the workbench
     */
    ItemHandlerList getConnectedInventory();

    /**
     * @return every inventory the workbench may pull crafting ingredients from: the internal inventory,
     *         the tool inventory and all connected inventories
     */
    ItemHandlerList getAvailableHandlers();

    /**
     * Marks the connected inventory cache as dirty and rebuilds it.
     */
    void refreshInventoryCache();

    /**
     * Validates that the holder is still live and rebuilds the server-side connected inventory before a click.
     */
    default boolean refreshConnectedInventoryForClick() {
        return true;
    }

    default int getConnectedInventorySizeEpoch() {
        return 0;
    }

    default void beginClientViewportSync() {}

    default void endClientViewportSync() {}

    int getItemsCrafted();

    void setItemsCrafted(int itemsCrafted);

    /**
     * @return the item used as the "workbench" page tab icon
     */
    ItemStack getWorkbenchIcon();

    /**
     * @return the name of the main ModularUI panel
     */
    String getWorkbenchPanelName();

    /**
     * Computes a deterministic non-negative tick offset in {@code [0, interval)} for staggered periodic scans.
     */
    static int scanTickOffset(int posHash, int interval) {
        return Math.floorMod(posHash, interval);
    }

    static ItemHandlerList scanConnectedInventories(@NotNull World world, @NotNull BlockPos origin, int maxScanRange) {
        ArrayList<IItemHandler> handlers = new ArrayList<>();
        Set<IItemHandler> seenHandlers = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<TileEntityChest> seenChests = Collections.newSetFromMap(new IdentityHashMap<>());

        Queue<BlockPos> toCheck = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        toCheck.add(origin);
        visited.add(origin);

        while (!toCheck.isEmpty() && visited.size() <= maxScanRange) {
            BlockPos current = toCheck.poll();
            for (EnumFacing facing : EnumFacing.VALUES) {
                BlockPos neighbor = current.offset(facing);
                if (visited.contains(neighbor) || !world.isBlockLoaded(neighbor, false)) continue;
                if (visited.size() > maxScanRange) break;
                visited.add(neighbor);

                TileEntity te = world.getTileEntity(neighbor);
                if (te == null || te.isInvalid()) continue;
                if (te instanceof TileEntityChest chest) {
                    IItemHandler handler = resolveChestHandler(world, neighbor, chest, facing.getOpposite(),
                            seenChests);
                    if (handler != null && seenHandlers.add(handler)) {
                        handlers.add(handler);
                    }
                    toCheck.add(neighbor);
                    continue;
                }
                EnumFacing accessSide = facing.getOpposite();
                IItemHandler handler = te.getCapability(
                        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY,
                        accessSide);
                if (handler == null) continue;

                if (seenHandlers.add(handler)) {
                    handlers.add(wrapIfValidatedSided(te, handler, accessSide));
                }
                toCheck.add(neighbor);
            }
        }

        return QuantumWorkbenchInventory.combine(handlers);
    }

    @NotNull
    static IItemHandler wrapIfValidatedSided(@NotNull TileEntity te,
                                             @NotNull IItemHandler handler,
                                             @NotNull EnumFacing accessSide) {
        if (handler.getClass() != SidedInvWrapper.class || !(te instanceof ISidedInventory sided)) {
            return handler;
        }
        if (handler.equals(new SidedInvWrapper(sided, accessSide))) {
            return new ReadOnlyValidatedSidedInvHandler(sided, (SidedInvWrapper) handler, accessSide);
        }
        for (EnumFacing candidate : EnumFacing.VALUES) {
            if (candidate != accessSide && handler.equals(new SidedInvWrapper(sided, candidate))) {
                return new ReadOnlyValidatedSidedInvHandler(sided, (SidedInvWrapper) handler, candidate);
            }
        }
        if (handler.equals(new SidedInvWrapper(sided, null))) {
            return new ReadOnlyValidatedSidedInvHandler(sided, (SidedInvWrapper) handler, null);
        }
        return handler;
    }

    @Nullable
    static IItemHandler resolveChestHandler(@NotNull World world, @NotNull BlockPos pos,
                                            @NotNull TileEntityChest chest, @NotNull EnumFacing accessSide,
                                            @NotNull Set<TileEntityChest> seenChests) {
        if (chest.isInvalid() || !seenChests.add(chest)) {
            return null;
        }
        if (!areHorizontalNeighborsLoaded(world, pos) && GuardedChestItemHandler.usesVanillaChestCapability(chest)) {
            return resolveBorderChestHandler(world, pos, chest, seenChests);
        }
        IItemHandler handler = chest.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, accessSide);
        if (handler instanceof VanillaDoubleChestItemHandler doubleChest) {
            TileEntityChest upper = doubleChest.getChest(true);
            TileEntityChest lower = doubleChest.getChest(false);
            TileEntityChest partner = upper == chest ? lower : (lower == chest ? upper : null);
            if (partner != null && !seenChests.add(partner)) {
                return null;
            }
            if (upper != null) seenChests.add(upper);
            if (lower != null) seenChests.add(lower);
            return resolveDoubleChestHalves(world, pos, chest, upper, lower);
        }
        if (handler != null && handler == chest.getSingleChestHandler()) {
            return guardSingleChest(world, pos, chest);
        }
        return handler;
    }

    @Nullable
    static IItemHandler resolveDoubleChestHalves(@NotNull World world, @NotNull BlockPos pos,
                                                 @NotNull TileEntityChest scannedChest,
                                                 @Nullable TileEntityChest upper,
                                                 @Nullable TileEntityChest lower) {
        BlockPos upperPos = upper == scannedChest ? pos : (upper != null ? upper.getPos() : null);
        BlockPos lowerPos = lower == scannedChest ? pos : (lower != null ? lower.getPos() : null);
        boolean upperLive = GuardedChestItemHandler.isLiveChest(world, upperPos, upper);
        boolean lowerLive = GuardedChestItemHandler.isLiveChest(world, lowerPos, lower);
        if (upperLive && lowerLive) {
            return combineChestHandlers(world, upperPos, upper, lowerPos, lower);
        }
        if (upperLive) {
            return guardSingleChest(world, upperPos, upper);
        }
        if (lowerLive) {
            return guardSingleChest(world, lowerPos, lower);
        }
        return null;
    }

    @Nullable
    static IItemHandler resolveBorderChestHandler(@NotNull World world, @NotNull BlockPos pos,
                                                  @NotNull TileEntityChest chest,
                                                  @NotNull Set<TileEntityChest> seenChests) {
        Block blockType = world.getBlockState(pos).getBlock();
        if (blockType != Blocks.AIR) {
            EnumFacing[] horizontals = EnumFacing.HORIZONTALS;
            for (int i = horizontals.length - 1; i >= 0; i--) {
                EnumFacing side = horizontals[i];
                BlockPos neighborPos = pos.offset(side);
                if (!world.isBlockLoaded(neighborPos, false)
                        || world.getBlockState(neighborPos).getBlock() != blockType) {
                    continue;
                }
                TileEntity te = world.getTileEntity(neighborPos);
                if (te instanceof TileEntityChest other && !other.isInvalid()
                        && GuardedChestItemHandler.usesVanillaChestCapability(other)
                        && other.getChestType() == chest.getChestType()) {
                    if (!seenChests.add(other)) {
                        return null;
                    }
                    boolean chestIsUpper = side != EnumFacing.WEST && side != EnumFacing.NORTH;
                    TileEntityChest upper = chestIsUpper ? chest : other;
                    TileEntityChest lower = chestIsUpper ? other : chest;
                    return combineChestHandlers(world, chestIsUpper ? pos : neighborPos, upper,
                            chestIsUpper ? neighborPos : pos, lower);
                }
            }
        }
        return guardSingleChest(world, pos, chest);
    }

    @Nullable
    static IItemHandler guardSingleChest(@NotNull World world, @NotNull BlockPos pos,
                                         @NotNull TileEntityChest chest) {
        if (!GuardedChestItemHandler.isLiveChest(world, pos, chest) || chest.getSingleChestHandler() == null) {
            return null;
        }
        return GuardedChestItemHandler.single(world, pos, chest);
    }

    @Nullable
    static IItemHandler combineChestHandlers(@NotNull TileEntityChest upper, @NotNull TileEntityChest lower) {
        World world = upper.getWorld() != null ? upper.getWorld() : lower.getWorld();
        if (world == null) {
            return null;
        }
        return combineChestHandlers(world, upper.getPos(), upper, lower.getPos(), lower);
    }

    @Nullable
    static IItemHandler combineChestHandlers(@NotNull World world, @NotNull BlockPos upperPos,
                                             @NotNull TileEntityChest upper, @NotNull BlockPos lowerPos,
                                             @NotNull TileEntityChest lower) {
        IItemHandler upperHandler = upper.getSingleChestHandler();
        IItemHandler lowerHandler = lower.getSingleChestHandler();
        if (upperHandler == null && lowerHandler == null) {
            return null;
        }
        if (upperHandler == null) {
            return guardSingleChest(world, lowerPos, lower);
        }
        if (lowerHandler == null) {
            return guardSingleChest(world, upperPos, upper);
        }
        return GuardedChestItemHandler.doubleChest(world, upperPos, upper, lowerPos, lower);
    }

    static boolean areHorizontalNeighborsLoaded(@NotNull World world, @NotNull BlockPos pos) {
        for (EnumFacing side : EnumFacing.HORIZONTALS) {
            if (!world.isBlockLoaded(pos.offset(side), false)) {
                return false;
            }
        }
        return true;
    }

    /**
     * @return the translation key used as the GUI title
     */
    String getWorkbenchTitleKey();

    default void resizeClientConnectedInventory(int slotCount) {}
}
