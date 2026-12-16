package gregtech.common.metatileentities.storage;

import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumChestLegacyLockAndInsertionTest {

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
            IItemHandler combined = chest.getCombinedInventory();
            assertTrue(combined.insertItem(0, iron.copy(), false).isEmpty());
            assertEquals(2, combined.extractItem(0, 2, false).getCount());
            assertEquals(1, combined.insertItem(0, new ItemStack(Items.COAL), false).getCount());
            assertEquals(1, combined.insertItem(1, new ItemStack(Items.COAL), false).getCount());
            assertTrue(combined.insertItem(1, new ItemStack(Items.IRON_INGOT), false).isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void lockAndVirtualStockIndependentlyRestrictExportInsertion(boolean locked) {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            IItemHandler combined = chest.getCombinedInventory();
            var iron = new ItemStack(Items.IRON_INGOT);
            var other = iron.copy().setStackDisplayName("different");
            if (locked) chest.setLocked(iron);
            else assertTrue(combined.insertItem(1, iron, false).isEmpty());
            world.resetDirtyCounts();

            if (locked) assertFalse(combined.isItemValid(0, other));
            assertEquals(1, combined.insertItem(0, other, true).getCount());
            assertEquals(1, combined.insertItem(0, other, false).getCount());
            assertEquals(1, combined.insertItem(1, other, true).getCount());
            assertEquals(1, combined.insertItem(1, other, false).getCount());
            assertTrue(combined.getStackInSlot(0).isEmpty());
            assertEquals(0, world.dirtyCount(POS));
            assertTrue(combined.insertItem(0, iron, false).isEmpty());
            assertTrue(ItemStack.areItemStacksEqual(iron, combined.extractItem(0, 1, false)));
        }
    }

    @Test
    void physicalExportStockRestrictsHeterogeneousVirtualInsertion() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            IItemHandler combined = chest.getCombinedInventory();
            var iron = new ItemStack(Items.IRON_INGOT);
            var other = iron.copy().setStackDisplayName("different");
            assertTrue(combined.insertItem(0, iron, false).isEmpty());
            world.resetDirtyCounts();

            assertEquals(1, combined.insertItem(1, other, true).getCount());
            assertEquals(1, combined.insertItem(1, other, false).getCount());
            assertTrue(combined.getStackInSlot(1).isEmpty());
            assertEquals(0, world.dirtyCount(POS));
            assertTrue(combined.insertItem(1, iron.copy(), false).isEmpty());
            assertEquals(1, combined.getStackInSlot(1).getCount());
        }
    }

    @Test
    void poweredControllerRejectsHeterogeneousSimulatedInsertIntoEmptyExportSlot() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            var controller = QuantumStorageTestHarness.newController();
            world.place(POS, chest);
            world.place(POS.west(), controller);
            world.place(POS.west(2), QuantumStorageTestHarness.newEnergyHatch(10_000L));
            IItemHandler combined = chest.getCombinedInventory();
            var iron = new ItemStack(Items.IRON_INGOT, 64);
            assertTrue(combined.insertItem(1, iron.copy(), false).isEmpty());
            controller.onPlacement(null);
            controller.update();
            assertTrue(controller.isPowered());
            IItemHandler target = controller.getHandler().getItemDelegate();
            var coal = new ItemStack(Items.COAL);
            world.resetDirtyCounts();

            assertEquals(1, target.insertItem(0, coal, true).getCount());
            assertEquals(1, target.insertItem(0, coal, false).getCount());
            assertTrue(combined.getStackInSlot(0).isEmpty());
            assertTrue(ItemStack.areItemStacksEqual(iron, combined.getStackInSlot(1)));
            assertEquals(0, world.dirtyCount(POS));
            assertTrue(target.insertItem(0, new ItemStack(Items.IRON_INGOT), false).isEmpty());
            assertEquals(1, combined.getStackInSlot(0).getCount());
        }
    }
}
