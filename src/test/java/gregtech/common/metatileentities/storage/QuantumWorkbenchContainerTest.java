package gregtech.common.metatileentities.storage;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumWorkbenchContainerTest {

    private static final BlockPos POS = new BlockPos(6, 64, 6);

    @ParameterizedTest
    @CsvSource({
            "true,  false, false, false", // Locked to milk even after the last bucket leaves.
            "false, false, false, true",  // Unlocked and empty.
            "false, true,  false, false", // Export still holds milk.
            "false, true,  true,  true"   // Both slots were emptied within this transaction.
    })
    void virtualReturnUsesThePostExtractionState(boolean locked, boolean hasExport, boolean takeExport,
                                                 boolean acceptsBucket) {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            var source = chest.getCombinedInventory();
            assertTrue(source.insertItem(1, new ItemStack(Items.MILK_BUCKET), false).isEmpty());
            if (hasExport) chest.getExportItems().setStackInSlot(0, new ItemStack(Items.MILK_BUCKET));
            if (locked) chest.setLocked(true);
            var view = QuantumWorkbenchInventory.combine(Collections.singletonList(source));
            var storage = TransactionalItemStorage.of(view);
            try (var tx = Transaction.openOuter()) {
                if (takeExport) assertEquals(Items.MILK_BUCKET, storage.extract(0, 1, tx).getItem());
                assertEquals(Items.MILK_BUCKET, storage.extract(1, 1, tx).getItem());
                assertEquals(acceptsBucket, storage.insert(1, new ItemStack(Items.BUCKET), tx).isEmpty());
                assertTrue(tx.tryCommit());
            }
            assertEquals(acceptsBucket ? Items.BUCKET : Items.AIR, source.getStackInSlot(1).getItem());
            assertEquals(hasExport && !takeExport, !source.getStackInSlot(0).isEmpty());
            assertTrue(storage.drainRollbackOverflow().isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1 })
    void unstackableReturnsCanOverflowIntoTheOriginallyEmptySlot(int sourceSlot) {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            var source = chest.getCombinedInventory();
            assertTrue(source.insertItem(sourceSlot, new ItemStack(Items.MILK_BUCKET), false).isEmpty());
            var view = QuantumWorkbenchInventory.combine(Collections.singletonList(source));
            var storage = TransactionalItemStorage.of(view);
            world.resetDirtyCounts();
            try (var tx = Transaction.openOuter()) {
                assertEquals(Items.MILK_BUCKET, storage.extract(sourceSlot, 1, tx).getItem());
                for (int slot = 0; slot < 2; slot++) {
                    assertTrue(storage.insert(slot, new ItemStack(Items.WATER_BUCKET), tx).isEmpty());
                }
                assertEquals(Items.MILK_BUCKET, source.getStackInSlot(sourceSlot).getItem());
                assertEquals(0, world.dirtyCount(POS));
                assertTrue(tx.tryCommit());
            }
            for (int slot = 0; slot < 2; slot++) {
                assertEquals(Items.WATER_BUCKET, source.getStackInSlot(slot).getItem());
                assertEquals(1, source.getStackInSlot(slot).getCount());
            }
            assertTrue(storage.drainRollbackOverflow().isEmpty());
        }
    }

    @Test
    void changedLockRejectsStagedReturnWithoutLosingTheOriginalExport() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            var view = QuantumWorkbenchInventory.combine(Collections.singletonList(chest.getCombinedInventory()));
            view.setStackInSlot(0, new ItemStack(Items.MILK_BUCKET));
            var storage = TransactionalItemStorage.of(view);
            try (var tx = Transaction.openOuter()) {
                assertEquals(Items.MILK_BUCKET, storage.extract(0, 1, tx).getItem());
                assertTrue(storage.insert(1, new ItemStack(Items.BUCKET), tx).isEmpty());
                chest.setLocked(true);
                world.resetDirtyCounts();
                assertFalse(tx.tryCommit());
            }
            assertEquals(0, world.dirtyCount(POS));
            assertEquals(Items.MILK_BUCKET, view.getStackInSlot(0).getItem());
            assertTrue(view.getStackInSlot(1).isEmpty());
            assertTrue(storage.drainRollbackOverflow().isEmpty());
        }
    }

    @Test
    void emptyVirtualSlotsCanEachReceiveABucketWithVoidingEnabled() {
        try (var world = new QuantumTestWorld()) {
            var first = QuantumStorageTestHarness.newChest();
            var second = QuantumStorageTestHarness.newChest();
            world.place(POS, first);
            world.place(POS.east(), second);
            for (var chest : Arrays.asList(first, second)) {
                chest.setVoiding(true);
                assertTrue(chest.getTypeValue().insertItem(1, new ItemStack(Items.MILK_BUCKET), false).isEmpty());
            }
            var view = QuantumWorkbenchInventory.combine(Arrays.asList(first.getTypeValue(), second.getTypeValue()));
            var storage = TransactionalItemStorage.of(view);
            try (var tx = Transaction.openOuter()) {
                for (int slot = 1; slot < 4; slot += 2) {
                    assertEquals(Items.MILK_BUCKET, storage.extract(slot, 1, tx).getItem());
                    assertTrue(storage.insert(slot, new ItemStack(Items.BUCKET), tx).isEmpty());
                }
                assertTrue(tx.tryCommit());
            }
            assertEquals(Items.BUCKET, view.getStackInSlot(1).getItem());
            assertEquals(Items.BUCKET, view.getStackInSlot(3).getItem());
        }
    }

    @Test
    void voidingCannotConsumeAPendingReturnWhenAnotherWriterFillsTheLastSpace() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            chest.setVoiding(true);
            var source = chest.getTypeValue();
            int capacity = source.getSlotLimit(1);
            assertTrue(source.insertItem(1, new ItemStack(Items.BUCKET, capacity - 1), false).isEmpty());
            var view = QuantumWorkbenchInventory.combine(Collections.singletonList(source));
            var storage = TransactionalItemStorage.of(view);
            try (var tx = Transaction.openOuter()) {
                assertTrue(storage.insert(1, new ItemStack(Items.BUCKET), tx).isEmpty());
                assertTrue(source.insertItem(1, new ItemStack(Items.BUCKET), false).isEmpty());
                world.resetDirtyCounts();
                assertFalse(tx.tryCommit());
            }
            assertEquals(0, world.dirtyCount(POS));
            assertEquals(capacity, source.getStackInSlot(1).getCount());
            assertTrue(storage.drainRollbackOverflow().isEmpty());
            assertTrue(source.insertItem(1, new ItemStack(Items.BUCKET), false).isEmpty());
            assertEquals(capacity, source.getStackInSlot(1).getCount());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void multipleContainerReturnsStillRequireAValidInsertRoute(boolean allowInsert) {
        try (var world = new QuantumTestWorld()) {
            var controller = QuantumStorageTestHarness.newController();
            world.place(POS, controller);
            world.place(POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
            for (int i = 1; i <= 2; i++) {
                var chest = QuantumStorageTestHarness.newChest();
                world.place(POS.east(i), chest);
                chest.getExportItems().setStackInSlot(0, new ItemStack(Items.MILK_BUCKET));
            }
            controller.onPlacement(null);
            controller.update();
            var access = controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            var mode = allowInsert ? ManualImportExportMode.UNFILTERED : ManualImportExportMode.DISABLED;
            var cover = ItemHandlerTestSupport.wrapWithConveyorCover(access, ConveyorMode.EXPORT, mode, null);
            var view = QuantumWorkbenchInventory.combine(Collections.singletonList(cover));
            var storage = TransactionalItemStorage.of(view);
            try (var tx = Transaction.openOuter()) {
                for (int i = 0; i <= 2; i += 2) {
                    assertEquals(Items.MILK_BUCKET, storage.extract(i, 1, tx).getItem());
                    assertEquals(allowInsert, storage.insert(i, new ItemStack(Items.BUCKET), tx).isEmpty());
                    assertEquals(allowInsert, storage.insert(i + 1, new ItemStack(Items.BUCKET), tx).isEmpty());
                }
                if (allowInsert) assertTrue(tx.tryCommit());
            }
            assertEquals(allowInsert ? Items.BUCKET : Items.MILK_BUCKET, view.getStackInSlot(0).getItem());
            assertEquals(allowInsert ? Items.BUCKET : Items.MILK_BUCKET, view.getStackInSlot(2).getItem());
            assertTrue(storage.drainRollbackOverflow().isEmpty());
        }
    }
}
