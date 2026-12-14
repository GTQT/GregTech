package gregtech.common.metatileentities.storage;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.testutil.ItemHandlerTestSupport.filterCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumWorkbenchRoutingTest {

    private static final BlockPos CTRL = new BlockPos(8, 64, 8);
    private QuantumTestWorld world;
    private MetaTileEntityQuantumStorageController controller;
    private MetaTileEntityQuantumChest near;
    private MetaTileEntityQuantumChest far;
    private MetaTileEntityEnergyHatch power;

    @BeforeEach
    void setUp() {
        world = new QuantumTestWorld();
        controller = QuantumStorageTestHarness.newController();
        near = QuantumStorageTestHarness.newChest();
        far = QuantumStorageTestHarness.newChest();
        power = QuantumStorageTestHarness.newEnergyHatch(10_000L);
        world.place(CTRL, controller);
        world.place(CTRL.west(), power);
        world.place(CTRL.east(), near);
        world.place(CTRL.up(), QuantumStorageTestHarness.newExtender());
        world.place(CTRL.up(2), far);
        controller.onPlacement(null);
        controller.update();
        assertTrue(controller.isPowered());
        near.getCombinedInventory().insertItem(1, new ItemStack(Items.IRON_INGOT, 3), false);
        far.getCombinedInventory().insertItem(1, new ItemStack(Items.COAL, 2), false);
    }

    @AfterEach
    void tearDown() {
        world.close();
    }

    @Test
    void bareControllerAndFilteredOutputShareOnlyTheOverlappingChest() {
        near.setOutputFacing(EnumFacing.WEST);
        near.addCover(EnumFacing.WEST, filterCover(ItemFilterMode.FILTER_EXTRACT, Items.COAL));
        var inventory = IWorkbenchHolder.scanConnectedInventories(world, CTRL.south(), 24);
        assertEquals(4, inventory.getSlots());
        int iron = find(inventory, Items.IRON_INGOT);
        int coal = find(inventory, Items.COAL);
        assertEquals(1, inventory.extractItem(iron, 1, false).getCount());
        assertEquals(1, inventory.extractItem(coal, 1, false).getCount());
        assertEquals(2, near.getCombinedInventory().getStackInSlot(1).getCount());
        assertEquals(1, far.getCombinedInventory().getStackInSlot(1).getCount());
        assertFalse(inventory.isSlotModifiable(iron - 1));
    }

    @Test
    void powerLossRetainsOnlyTheScannedChestCover() {
        near.addCover(EnumFacing.WEST, filterCover(ItemFilterMode.FILTER_EXTRACT, Items.IRON_INGOT));
        var inventory = IWorkbenchHolder.scanConnectedInventories(world, CTRL.south(), 24);
        int iron = find(inventory, Items.IRON_INGOT);
        int coal = find(inventory, Items.COAL);
        power.getEnergyContainer().setEnergyStored(0);
        controller.update();
        assertFalse(controller.isPowered());
        assertTrue(inventory.getStackInSlot(coal).isEmpty());
        assertTrue(inventory.extractItem(coal, 1, false).isEmpty());
        assertEquals(1, inventory.insertItem(iron, new ItemStack(Items.IRON_INGOT), false).getCount());
        assertEquals(1, inventory.extractItem(iron, 1, false).getCount());
        assertEquals(2, far.getCombinedInventory().getStackInSlot(1).getCount());
    }

    @Test
    void cachedNetworkSlotsCannotRetargetAReplacementChest() {
        var inventory = IWorkbenchHolder.scanConnectedInventories(world, CTRL.south(), 24);
        int coal = find(inventory, Items.COAL);
        var replacement = QuantumStorageTestHarness.newChest();
        world.place(CTRL.up(2), replacement);
        replacement.getCombinedInventory().insertItem(1, new ItemStack(Items.COAL, 4), false);
        controller.markTopologyDirty();
        controller.update();
        assertTrue(inventory.extractItem(coal, 1, false).isEmpty());
        var fresh = IWorkbenchHolder.scanConnectedInventories(world, CTRL.south(), 24);
        assertEquals(4, fresh.getStackInSlot(find(fresh, Items.COAL)).getCount());
    }

    @Test
    void insertionFailureRestoresBothChestsAndReleasesThemForRetry() {
        controller.addCover(EnumFacing.SOUTH, filterCover(ItemFilterMode.FILTER_EXTRACT, Items.COAL));
        var inventory = IWorkbenchHolder.scanConnectedInventories(world, CTRL.south(), 24);
        int coal = find(inventory, Items.COAL);
        int iron = find(inventory, Items.IRON_INGOT);
        var target = rejectingTarget();
        var storage = TransactionalItemStorage.of(new ItemHandlerList(inventory, target));
        world.resetDirtyCounts();
        try (var tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(coal, 2, tx).getCount());
            assertEquals(1, storage.extract(iron, 1, tx).getCount());
            assertTrue(storage.insert(4, new ItemStack(Items.GOLD_INGOT), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(storage.drainRollbackOverflow().isEmpty());
        assertEquals(2, inventory.getStackInSlot(coal).getCount());
        assertEquals(3, inventory.getStackInSlot(iron).getCount());
        assertEquals(0, world.dirtyCount(CTRL.east()) + world.dirtyCount(CTRL.up(2)));
        try (var tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(coal, 2, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(1, world.dirtyCount(CTRL.up(2)));
    }

    @Test
    void internalInventorySavesSuccessfulCraftAndSubsequentManualChanges() {
        var bench = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "inventory_test"));
        world.place(CTRL.south(), bench);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, new ItemStack(Items.STICK, 2));
        world.resetDirtyCounts();
        try (var tx = Transaction.openOuter()) {
            assertEquals(1, TransactionalItemStorage.of(internal).extract(0, 1, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(1, world.dirtyCount(CTRL.south()));
        internal.extractItem(0, 1, false);
        assertEquals(2, world.dirtyCount(CTRL.south()));
    }

    @Test
    void generatedItemsDoNotBecomeRollbackOverflow() {
        var creative = new MetaTileEntityCreativeChest(new ResourceLocation("gregtech", "test_creative"));
        world.place(CTRL.east(), creative);
        var tag = new NBTTagCompound();
        tag.setBoolean("Active", true);
        tag.setInteger("ItemsPerCycle", 1);
        tag.setInteger("TicksPerCycle", 1);
        creative.readFromNBT(tag);
        ((IItemHandlerModifiable) creative.getTypeValue()).setStackInSlot(0, new ItemStack(Items.PAPER));
        controller.markTopologyDirty();
        controller.update();
        var inventory = IWorkbenchHolder.scanConnectedInventories(world, CTRL.south(), 24);
        assertEquals(3, inventory.getSlots());
        assertFalse(inventory.hasReturnStorage(find(inventory, Items.PAPER)));
        var storage = TransactionalItemStorage.of(inventory);
        var failing = TransactionalItemStorage.of(rejectingTarget());
        try (var tx = Transaction.openOuter()) {
            assertEquals(1, storage.extract(find(inventory, Items.PAPER), 1, tx).getCount());
            assertTrue(failing.insert(0, new ItemStack(Items.COAL), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }

    private static ItemStackHandler rejectingTarget() {
        return new ItemStackHandler(1) {
            @Override public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return simulate ? ItemStack.EMPTY : stack;
            }
        };
    }

    private static int find(ItemHandlerList inventory, Item item) {
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            if (inventory.getStackInSlot(slot).getItem() == item) return slot;
        }
        throw new AssertionError("Missing ingredient " + item);
    }
}
