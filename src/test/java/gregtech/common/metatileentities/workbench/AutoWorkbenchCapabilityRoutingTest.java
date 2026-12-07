package gregtech.common.metatileentities.workbench;

import gregtech.api.util.GTTransferUtils;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoWorkbenchCapabilityRoutingTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void importHandlerEnforcesModeZeroAndNonZeroInsertExtractBoundaries() {
        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        AtomicInteger mode = new AtomicInteger(0);
        IItemHandlerModifiable imp = AutoWorkbenchLogic.createImportHandler(bench, mode::get);

        assertEquals(AutoWorkbenchLogic.RESULT_SLOT, imp.getSlots());
        assertEquals(0, imp.getSlotLimit(-1));
        assertEquals(64, imp.getSlotLimit(0));
        assertEquals(0, imp.getSlotLimit(AutoWorkbenchLogic.RESULT_SLOT));
        assertTrue(imp.getStackInSlot(-1).isEmpty());
        assertTrue(imp.getStackInSlot(AutoWorkbenchLogic.RESULT_SLOT).isEmpty());

        bench.setStackInSlot(8, new ItemStack(Items.COAL, 2));
        bench.setStackInSlot(17, new ItemStack(Items.APPLE, 2));
        bench.setStackInSlot(18, new ItemStack(Items.GOLD_INGOT, 2));
        assertEquals(1, imp.insertItem(-1, new ItemStack(Items.IRON_INGOT), false).getCount());
        assertTrue(imp.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).isEmpty());
        assertTrue(imp.insertItem(8, new ItemStack(Items.COAL, 1), false).isEmpty());
        assertEquals(1, imp.insertItem(9, new ItemStack(Items.BUCKET), false).getCount());

        imp.setStackInSlot(-1, new ItemStack(Items.FLINT));
        imp.setStackInSlot(18, new ItemStack(Items.FLINT));
        imp.setStackInSlot(9, new ItemStack(Items.BUCKET, 2));
        assertEquals(2, imp.getStackInSlot(9).getCount());
        assertTrue(imp.extractItem(-1, 1, false).isEmpty());
        assertTrue(imp.extractItem(0, 1, false).isEmpty());
        assertTrue(imp.extractItem(8, 1, false).isEmpty());
        assertEquals(1, imp.extractItem(17, 1, false).getCount());
        assertTrue(imp.extractItem(18, 1, false).isEmpty());
        assertEquals(1, imp.extractItem(9, 1, false).getCount());

        mode.set(1);
        assertTrue(imp.insertItem(9, new ItemStack(Items.BUCKET), false).isEmpty());
        assertTrue(imp.insertItem(17, new ItemStack(Items.APPLE), false).isEmpty());
        assertEquals(1, imp.insertItem(18, new ItemStack(Items.BUCKET), false).getCount());
        assertTrue(imp.extractItem(9, 1, false).isEmpty());
    }

    @Test
    void resultHandlerExposesOnlyResultSlotAndRejectsExternalInsertion() {
        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        IItemHandlerModifiable exp = AutoWorkbenchLogic.createResultHandler(bench);

        assertEquals(1, exp.getSlots());
        assertEquals(64, exp.getSlotLimit(0));
        assertEquals(0, exp.getSlotLimit(1));

        exp.setStackInSlot(1, new ItemStack(Items.FLINT));
        assertTrue(bench.getStackInSlot(AutoWorkbenchLogic.RESULT_SLOT).isEmpty());
        exp.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 3));
        assertEquals(3, exp.getStackInSlot(0).getCount());
        assertTrue(exp.getStackInSlot(1).isEmpty());

        assertEquals(2, exp.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).getCount());
        assertTrue(exp.extractItem(1, 1, false).isEmpty());
        assertEquals(2, exp.extractItem(0, 2, false).getCount());
        assertEquals(1, bench.getStackInSlot(AutoWorkbenchLogic.RESULT_SLOT).getCount());
    }

    @Test
    void combinedHandlerDelegatesReturnSlotExtractionAndResultSlotOperations() {
        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(9, new ItemStack(Items.BUCKET, 3));
        bench.setStackInSlot(18, new ItemStack(Items.IRON_INGOT, 4));

        IItemHandlerModifiable imp = AutoWorkbenchLogic.createImportHandler(bench, () -> 0);
        IItemHandlerModifiable exp = AutoWorkbenchLogic.createResultHandler(bench);
        IItemHandler combined = AutoWorkbenchLogic.createCombinedItemHandler(imp, exp);

        assertEquals(19, combined.getSlots());
        assertEquals(0, combined.getSlotLimit(-1));
        assertEquals(64, combined.getSlotLimit(9));
        assertEquals(64, combined.getSlotLimit(18));
        assertTrue(combined.getStackInSlot(-1).isEmpty());
        assertEquals(Items.BUCKET, combined.getStackInSlot(9).getItem());
        assertEquals(Items.IRON_INGOT, combined.getStackInSlot(18).getItem());

        assertEquals(1, combined.insertItem(-1, new ItemStack(Items.COAL), false).getCount());
        assertTrue(combined.insertItem(0, new ItemStack(Items.COAL, 2), false).isEmpty());
        assertEquals(1, combined.insertItem(18, new ItemStack(Items.COAL), false).getCount());

        assertTrue(combined.extractItem(-1, 1, false).isEmpty());
        assertTrue(combined.extractItem(0, 1, false).isEmpty());
        assertEquals(2, combined.extractItem(9, 2, false).getCount());
        assertEquals(4, combined.extractItem(18, 4, false).getCount());

        ItemStackHandler twoImp = new ItemStackHandler(2) {
            @Override public int getSlotLimit(int slot) { return 16; }
        };
        ItemStackHandler twoExp = new ItemStackHandler(2) {
            @Override public int getSlotLimit(int slot) { return 32; }
        };
        IItemHandler pair = AutoWorkbenchLogic.createCombinedItemHandler(twoImp, twoExp);
        assertEquals(16, pair.getSlotLimit(0));
        assertEquals(16, pair.getSlotLimit(1));
        assertEquals(32, pair.getSlotLimit(2));
        assertTrue(pair.insertItem(0, new ItemStack(Items.STICK, 2), false).isEmpty());
        assertTrue(pair.insertItem(1, new ItemStack(Items.COAL, 2), false).isEmpty());
        assertTrue(pair.insertItem(2, new ItemStack(Items.APPLE, 2), false).isEmpty());
        assertTrue(pair.insertItem(3, new ItemStack(Items.EMERALD, 2), false).isEmpty());
        assertEquals(Items.STICK, pair.getStackInSlot(0).getItem());
        assertEquals(Items.COAL, pair.getStackInSlot(1).getItem());
        assertEquals(Items.APPLE, pair.getStackInSlot(2).getItem());
        assertEquals(Items.EMERALD, pair.getStackInSlot(3).getItem());
        assertEquals(Items.STICK, pair.extractItem(0, 1, false).getItem());
        assertEquals(Items.APPLE, pair.extractItem(2, 1, false).getItem());
        assertEquals(Items.EMERALD, pair.extractItem(3, 1, false).getItem());
    }

    @Test
    void resolveCapabilityAllowsSideExtractionWhileKeepingOutputAutoPushResultOnly() {
        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(9, new ItemStack(Items.BUCKET, 2));
        bench.setStackInSlot(18, new ItemStack(Items.GOLD_INGOT, 5));

        IItemHandlerModifiable imp = AutoWorkbenchLogic.createImportHandler(bench, () -> 0);
        IItemHandlerModifiable exp = AutoWorkbenchLogic.createResultHandler(bench);
        IItemHandler combined = AutoWorkbenchLogic.createCombinedItemHandler(imp, exp);

        assertSame(combined, AutoWorkbenchLogic.resolveItemCapability(
                null, EnumFacing.SOUTH, false, false, combined, exp));
        assertSame(combined, AutoWorkbenchLogic.resolveItemCapability(
                EnumFacing.UP, EnumFacing.SOUTH, false, false, combined, exp));
        assertSame(exp, AutoWorkbenchLogic.resolveItemCapability(
                EnumFacing.SOUTH, EnumFacing.SOUTH, false, false, combined, exp));
        assertSame(combined, AutoWorkbenchLogic.resolveItemCapability(
                EnumFacing.SOUTH, EnumFacing.SOUTH, true, false, combined, exp));

        ItemStackHandler neighborChest = new ItemStackHandler(4);
        IItemHandler autoPushCap = AutoWorkbenchLogic.resolveItemCapability(
                EnumFacing.SOUTH, EnumFacing.SOUTH, true, true, combined, exp);
        GTTransferUtils.moveInventoryItems(autoPushCap, neighborChest);

        assertEquals(Items.GOLD_INGOT, neighborChest.getStackInSlot(0).getItem());
        assertEquals(5, neighborChest.getStackInSlot(0).getCount());
        assertTrue(neighborChest.getStackInSlot(1).isEmpty());
        assertEquals(2, bench.getStackInSlot(9).getCount());
    }
}
