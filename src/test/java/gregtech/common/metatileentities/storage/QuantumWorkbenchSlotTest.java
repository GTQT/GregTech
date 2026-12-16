package gregtech.common.metatileentities.storage;

import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumWorkbenchSlotTest {

    private static final BlockPos POS = new BlockPos(6, 64, 6);

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void lockingWithStockOnlyInExportStillAllowsRefills(boolean legacySave) {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            var iron = new ItemStack(Items.IRON_INGOT);
            chest.getExportItems().setStackInSlot(0, iron);
            chest.setLocked(true);
            if (legacySave) {
                NBTTagCompound data = chest.writeToNBT(new NBTTagCompound());
                data.removeTag("LockedStack");
                chest = QuantumStorageTestHarness.newChest();
                world.place(POS.east(), chest);
                chest.readFromNBT(data);
            }
            var view = QuantumWorkbenchInventory.combine(Collections.singletonList(chest.getCombinedInventory()));
            assertTrue(view.insertItem(0, iron.copy(), false).isEmpty());
            assertEquals(2, view.extractItem(0, 2, false).getCount());
            assertEquals(1, view.insertItem(0, new ItemStack(Items.COAL), false).getCount());
            assertTrue(view.insertItem(1, new ItemStack(Items.IRON_INGOT), false).isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void lockAndVirtualStockIndependentlyRestrictTheExportSlot(boolean locked) {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            var view = QuantumWorkbenchInventory.combine(Collections.singletonList(chest.getCombinedInventory()));
            var iron = new ItemStack(Items.IRON_INGOT);
            var other = iron.copy().setStackDisplayName("different");
            if (locked) chest.setLocked(iron);
            else assertTrue(view.insertItem(1, iron, false).isEmpty());
            world.resetDirtyCounts();

            assertFalse(view.isItemValid(0, other));
            assertEquals(0, view.checkEmptiedSlotValidity(0, other));
            assertEquals(1, view.insertItem(0, other, true).getCount());
            assertEquals(1, view.insertItem(0, other, false).getCount());
            view.setStackInSlot(0, other);
            assertTrue(view.getStackInSlot(0).isEmpty());
            assertEquals(0, world.dirtyCount(POS));
            assertTrue(view.insertItem(0, iron, false).isEmpty());
            view.setStackInSlot(0, other);
            assertTrue(ItemStack.areItemStacksEqual(iron, view.extractItem(0, 1, false)));
        }
    }

    @Test
    void checkingFullExportIsReadOnlyAndPendingChangesBlockSwaps() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            var view = QuantumWorkbenchInventory.combine(Collections.singletonList(chest.getCombinedInventory()));
            var iron = new ItemStack(Items.IRON_INGOT, 64);
            var coal = new ItemStack(Items.COAL);
            view.setStackInSlot(0, iron);
            world.resetDirtyCounts();
            assertTrue(view.hasReadOnlyItemValidity(0));
            assertFalse(view.hasReadOnlyItemValidity(1));
            assertEquals(1, view.checkEmptiedSlotValidity(0, iron));
            assertEquals(1, view.checkEmptiedSlotValidity(0, coal));
            var change = chest.beginChange();
            try {
                assertFalse(view.isSlotModifiable(0));
                assertEquals(0, view.checkEmptiedSlotValidity(0, coal));
                view.setStackInSlot(0, coal);
                assertTrue(ItemStack.areItemStacksEqual(iron, view.getStackInSlot(0)));
            } finally {
                change.finish(false);
            }
            assertEquals(0, world.dirtyCount(POS));
            view.setStackInSlot(0, coal);
            assertEquals(Items.COAL, view.getStackInSlot(0).getItem());
        }
    }
}
