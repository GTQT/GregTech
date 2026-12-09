package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTUtility;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorageController;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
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

    static ItemHandlerList scanConnectedInventory(World world, BlockPos origin) {
        return WorkbenchInventoryScanner.scan(world, origin);
    }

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

    /**
     * @return the translation key used as the GUI title
     */
    String getWorkbenchTitleKey();
}

final class WorkbenchInventoryScanner {

    private static final int MAX_SCAN_RANGE = 24;

    private WorkbenchInventoryScanner() {}

    static ItemHandlerList scan(World world, BlockPos origin) {
        List<IItemHandler> handlers = new ArrayList<>();
        IdentityHashMap<Object, Integer> seenIndexByKey = new IdentityHashMap<>();
        IdentityHashMap<IItemHandler, Object> inventoryAliases = new IdentityHashMap<>();
        Queue<BlockPos> toCheck = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        toCheck.add(origin);
        visited.add(origin);

        while (!toCheck.isEmpty() && visited.size() <= MAX_SCAN_RANGE) {
            BlockPos current = toCheck.remove();
            for (EnumFacing facing : EnumFacing.VALUES) {
                BlockPos neighbor = current.offset(facing);
                if (visited.contains(neighbor)) continue;
                if (visited.size() > MAX_SCAN_RANGE) break;
                visited.add(neighbor);

                TileEntity tile = GTUtility.getOnlineTileEntity(world, neighbor);
                if (tile == null) continue;
                EnumFacing side = facing.getOpposite();
                IItemHandler handler = tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side);
                if (handler == null) continue;
                toCheck.add(neighbor);

                Object key = handler;
                boolean direct = false;
                if (handler instanceof IQuantumController.InventoryView view) {
                    key = view.getInventoryIdentity();
                    if (key == null) continue;
                    direct = view.isDirectControllerView();
                } else {
                    Object alias = CoverItemFilter.getFilteredInventoryIdentity(handler);
                    if (alias == null) alias = getPhysicalChestIdentity(world, tile, handler);
                    if (alias != null) inventoryAliases.put(handler, alias);
                }
                Integer previous = seenIndexByKey.putIfAbsent(key, handlers.size());
                if (previous == null) {
                    handlers.add(handler);
                } else if (direct) {
                    handlers.set(previous, handler);
                }
            }
        }
        if (!inventoryAliases.isEmpty()) {
            for (int index = 0; index < handlers.size(); index++) {
                Object identity = inventoryAliases.get(handlers.get(index));
                if (identity == null) continue;
                Integer networkIndex = seenIndexByKey.get(identity);
                if (networkIndex == null || !(handlers.get(networkIndex) instanceof IQuantumController.InventoryView)) {
                    continue;
                }
                if (index < networkIndex) {
                    handlers.set(index, handlers.get(networkIndex));
                    seenIndexByKey.put(identity, index);
                }
                handlers.set(Math.max(index, networkIndex), null);
            }
            handlers.removeIf(Objects::isNull);
        }
        return new ItemHandlerList(handlers);
    }

    private static @Nullable Object getPhysicalChestIdentity(World world, TileEntity tile, IItemHandler handler) {
        if (!(tile instanceof IGregTechTileEntity holder) ||
                !(holder.getMetaTileEntity() instanceof MetaTileEntityQuantumChest chest) ||
                chest.getClass() != MetaTileEntityQuantumChest.class || !chest.isQuantumOnline() ||
                (handler != chest.getCombinedInventory() && handler != chest.getOutputItemInventory())) {
            return null;
        }
        BlockPos ownerPos = chest.getControllerPos();
        if (ownerPos == null) return null;
        MetaTileEntity owner = GTUtility.getOnlineMetaTileEntity(world, ownerPos);
        if (owner instanceof MetaTileEntityQuantumStorageController controller &&
                controller.getClass() == MetaTileEntityQuantumStorageController.class &&
                controller.isPowered() && controller.isActiveStorage(chest.getPos())) {
            return controller.getInventoryIdentity();
        }
        return null;
    }
}
