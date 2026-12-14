package gregtech.common.metatileentities.storage;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;

import static gregtech.testutil.ItemHandlerTestSupport.wrapWithFilterCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumWorkbenchCommitRouteTest {

    private static final BlockPos CTRL = new BlockPos(8, 64, 8);
    private final QuantumTestWorld world = new QuantumTestWorld();
    private final MetaTileEntityQuantumStorageController controller = QuantumStorageTestHarness.newController();
    private final MetaTileEntityEnergyHatch power = QuantumStorageTestHarness.newEnergyHatch(10_000L);
    private final MetaTileEntityQuantumProxy proxy = QuantumStorageTestHarness.newProxy();
    private final MetaTileEntityQuantumChest chest = QuantumStorageTestHarness.newChest();

    @BeforeEach
    void setUp() {
        world.place(CTRL, controller);
        world.place(CTRL.west(), power);
        world.place(CTRL.east(), proxy);
        world.place(CTRL.up(), chest);
        controller.onPlacement(null);
        controller.update();
        assertTrue(controller.isPowered());
    }

    @AfterEach
    void tearDown() {
        world.close();
    }

    @ParameterizedTest
    @CsvSource({
            "0, true,  FILTER_BOTH,    false",
            "1, true,  FILTER_BOTH,    false",
            "0, false, FILTER_INSERT,  false",
            "1, false, FILTER_EXTRACT, false",
            "0, false, FILTER_BOTH,    true"
    })
    void returnedCatalystStillNeedsBothPermissionsAtCommit(int slot, boolean powerLoss, ItemFilterMode remaining,
                                                           boolean expected) {
        var cap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        var view = QuantumWorkbenchInventory.combine(Arrays.asList(proxy.getCapability(cap, null),
                wrapWithFilterCover(controller.getCapability(cap, null), remaining, Items.COAL)));
        var storage = TransactionalItemStorage.of(view);
        var other = new ItemStackHandler(2);
        other.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var target = TransactionalItemStorage.of(other);
        var source = chest.getCombinedInventory();
        assertTrue(source.insertItem(slot, new ItemStack(Items.COAL), false).isEmpty());
        try (var tx = Transaction.openOuter()) {
            var catalyst = storage.extract(slot, 1, tx);
            assertEquals(Items.COAL, catalyst.getItem());
            assertTrue(storage.insert(slot, catalyst, tx).isEmpty());
            assertEquals(Items.IRON_INGOT, target.extract(0, 1, tx).getItem());
            assertTrue(target.insert(1, new ItemStack(Items.APPLE), tx).isEmpty());
            revokeAccess(powerLoss);
            assertEquals(powerLoss, view.getStackInSlot(slot).isEmpty());
            world.resetDirtyCounts();
            assertEquals(expected, tx.tryCommit());
        }
        assertEquals(expected, other.getStackInSlot(0).isEmpty());
        assertEquals(expected ? Items.APPLE : Items.AIR, other.getStackInSlot(1).getItem());
        assertEquals(1, source.getStackInSlot(slot).getCount());
        assertEquals(0, world.dirtyCount(CTRL.up()));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1 })
    void consumingOnlyNewIntermediateItemsNeedsNoExtractionFromTheChest(int slot) {
        var source = chest.getCombinedInventory();
        var item = new ItemStack(Items.REDSTONE);
        assertTrue(source.insertItem(slot, item.copy(), false).isEmpty());
        var filtered = wrapWithFilterCover(source, ItemFilterMode.FILTER_INSERT, Items.REDSTONE);
        var view = QuantumWorkbenchInventory.combine(Collections.singletonList(filtered));
        var storage = TransactionalItemStorage.of(view);
        world.resetDirtyCounts();
        assertTrue(view.extractItem(slot, 1, true).isEmpty());
        try (var tx = Transaction.openOuter()) {
            assertTrue(storage.insert(slot, item.copy(), tx).isEmpty());
            assertEquals(Items.REDSTONE, storage.extract(slot, 1, tx).getItem());
            assertTrue(tx.tryCommit());
        }
        assertTrue(ItemStack.areItemStacksEqual(item, source.getStackInSlot(slot)));
        assertEquals(0, world.dirtyCount(CTRL.up()));
    }

    private void revokeAccess(boolean powerLoss) {
        if (powerLoss) {
            power.getEnergyContainer().setEnergyStored(0);
            controller.update();
            assertFalse(controller.isPowered());
        } else {
            proxy.setDisconnected();
            assertFalse(proxy.isConnected());
        }
    }

    @Test
    void separateOneWayRoutesCanStillReturnToAFullSlot() {
        var cap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        var view = QuantumWorkbenchInventory.combine(Arrays.asList(
                wrapWithFilterCover(proxy.getCapability(cap, null), ItemFilterMode.FILTER_INSERT, Items.COAL),
                wrapWithFilterCover(controller.getCapability(cap, null), ItemFilterMode.FILTER_EXTRACT, Items.COAL)));
        var storage = TransactionalItemStorage.of(view);
        chest.getExportItems().setStackInSlot(0, new ItemStack(Items.COAL, 64));
        world.resetDirtyCounts();
        try (var tx = Transaction.openOuter()) {
            var catalyst = storage.extract(0, 1, tx);
            assertEquals(Items.COAL, catalyst.getItem());
            assertTrue(storage.insert(0, catalyst, tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(64, view.getStackInSlot(0).getCount());
        assertEquals(0, world.dirtyCount(CTRL.up()));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1 })
    void failedBorrowReleasesChestBeforeEarlierExtractionRollsBack(int slot) {
        var source = chest.getCombinedInventory();
        assertTrue(source.insertItem(slot, new ItemStack(Items.COAL, 2), false).isEmpty());
        var earlier = TransactionalItemStorage.of(source);
        var storage = TransactionalItemStorage.of(QuantumWorkbenchInventory.combine(Collections.singletonList(source)));
        world.resetDirtyCounts();
        try (var tx = Transaction.openOuter()) {
            assertEquals(1, earlier.extract(slot, 1, tx).getCount());
            var borrowed = storage.extract(slot, 2, tx);
            assertTrue(storage.insert(slot, borrowed, tx).isEmpty());
            tx.addCloseCallback((t, r) -> assertTrue(source.insertItem(slot, borrowed, true).isEmpty()));
            assertFalse(tx.tryCommit());
        }
        assertTrue(earlier.drainRollbackOverflow().isEmpty());
        assertEquals(2, source.getStackInSlot(slot).getCount());
        assertEquals(2, world.dirtyCount(CTRL.up())); // Only the earlier extraction and its restoration.
    }

    @ParameterizedTest
    @ValueSource(ints = { 1, 2, 3 })
    void returnNeedsTheEntireBorrowedQuantityAtCommit(int returned) {
        var view = QuantumWorkbenchInventory.combine(Collections.singletonList(chest.getCombinedInventory()));
        var storage = TransactionalItemStorage.of(view);
        chest.getExportItems().setStackInSlot(0, new ItemStack(Items.COAL, 2));
        try (var tx = Transaction.openOuter()) {
            var catalyst = storage.extract(0, 2, tx);
            assertEquals(2, catalyst.getCount());
            catalyst.setCount(returned);
            assertTrue(storage.insert(0, catalyst, tx).isEmpty());
            assertEquals(1, view.extractItem(0, 1, false).getCount());
            world.resetDirtyCounts();
            assertFalse(tx.tryCommit());
        }
        assertEquals(1, view.getStackInSlot(0).getCount());
        assertEquals(0, world.dirtyCount(CTRL.up()));
    }

    @Test
    void changedCatalystDoesNotSatisfyTheOriginalReservation() {
        var view = QuantumWorkbenchInventory.combine(Collections.singletonList(chest.getCombinedInventory()));
        var storage = TransactionalItemStorage.of(view);
        var replacement = new ItemStack(Items.COAL).setStackDisplayName("replacement");
        chest.getExportItems().setStackInSlot(0, new ItemStack(Items.COAL));
        try (var tx = Transaction.openOuter()) {
            var catalyst = storage.extract(0, 1, tx);
            assertEquals(Items.COAL, catalyst.getItem());
            assertTrue(storage.insert(0, catalyst, tx).isEmpty());
            chest.getExportItems().setStackInSlot(0, replacement.copy());
            world.resetDirtyCounts();
            assertFalse(tx.tryCommit());
        }
        assertTrue(ItemStack.areItemStacksEqual(replacement, view.getStackInSlot(0)));
        assertEquals(0, world.dirtyCount(CTRL.up()));
    }
}
