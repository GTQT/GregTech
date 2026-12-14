package gregtech.gametest;

import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

public final class QuantumChestImportGameTests {

    @GTGameTest(batch = "world")
    public static void pendingInputSurvivesLockWithVoiding(GTGameTestHelper test) {
        checkImport(test, true, ItemStack.EMPTY);
    }

    @GTGameTest(batch = "world")
    public static void pendingInputMovesAfterLock(GTGameTestHelper test) {
        checkImport(test, false, ItemStack.EMPTY);
    }

    @GTGameTest(batch = "world")
    public static void rejectedInputIsNotOverflow(GTGameTestHelper test) {
        checkImport(test, true, new ItemStack(Items.GOLD_INGOT));
    }

    private static void checkImport(GTGameTestHelper test, boolean voiding, ItemStack existing) {
        var chest = placeChest(test);
        chest.getExportItems().setStackInSlot(0, existing.copy());
        var input = pendingIron(chest, voiding);
        test.runAtTick(2, () -> {
            var pending = chest.getImportItems().getStackInSlot(0);
            var actual = chest.getExportItems().getStackInSlot(0);
            test.assertTrue(ItemStack.areItemStacksEqual(existing.isEmpty() ? ItemStack.EMPTY : input, pending),
                    "Only incompatible items should remain pending");
            test.assertTrue(ItemStack.areItemStacksEqual(existing.isEmpty() ? input : existing, actual), "Wrong export");
            test.assertTrue(chest.getTypeValue().getStackInSlot(1).isEmpty(), "Unexpected virtual stock");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void fullChestVoidsMatchingExcess(GTGameTestHelper test) {
        checkCapacity(test, 64, 0);
    }

    @GTGameTest(batch = "world")
    public static void emptyExportStillHasRoomWhenVirtualSlotIsFull(GTGameTestHelper test) {
        checkCapacity(test, 0, 0);
    }

    @GTGameTest(batch = "world")
    public static void countFreeSpaceInBothSlotsBeforeVoiding(GTGameTestHelper test) {
        checkCapacity(test, 60, 1);
    }

    private static void checkCapacity(GTGameTestHelper test, int output, int virtualSpace) {
        var chest = placeChest(test);
        int capacity = (int) chest.getMaxStoredItems();
        int virtual = capacity - virtualSpace;
        chest.getTypeValue().insertItem(1, new ItemStack(Items.IRON_INGOT, virtual), false);
        chest.getExportItems().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, output));
        var input = pendingIron(chest, true);
        test.runAtTick(2, () -> {
            int stored = chest.getTypeValue().getStackInSlot(1).getCount();
            int exported = chest.getExportItems().getStackInSlot(0).getCount();
            test.assertEquals(Math.min(capacity + 64, virtual + output + input.getCount()), stored + exported,
                    "Void only stock exceeding both slots");
            test.assertTrue(chest.getImportItems().getStackInSlot(0).isEmpty(), "Input did not move");
        });
        test.succeedWhen(() -> true);
    }

    private static MetaTileEntityQuantumChest placeChest(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        return test.placeMTE(new BlockPos(8, 0, 8), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
    }

    private static ItemStack pendingIron(MetaTileEntityQuantumChest chest, boolean voiding) {
        var input = new ItemStack(Items.IRON_INGOT, 8);
        chest.getImportItems().setStackInSlot(0, input.copy());
        NBTTagCompound state = chest.writeToNBT(new NBTTagCompound());
        state.setBoolean("IsLocked", true);
        state.setBoolean("IsVoiding", voiding);
        chest.readFromNBT(state);
        return input;
    }
}
