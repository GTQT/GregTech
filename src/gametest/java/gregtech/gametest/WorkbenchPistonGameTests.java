package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.common.items.ToolItems;
import gregtech.api.unification.ore.OrePrefix;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import java.io.IOException;

import static gregtech.gametest.WorkbenchSharedResourceGameTests.filteredBuffer;
import static gregtech.gametest.WorkbenchSharedResourceGameTests.remember;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.birch;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.click;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.total;

public final class WorkbenchPistonGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void reserveOnlyFreeSlotForRedstone(GTGameTestHelper test) throws IOException {
        piston(test, 1, false, Piston.NORMAL);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftReservesOnlyFreeSlotForRedstone(GTGameTestHelper test) throws IOException {
        piston(test, 1, true, Piston.NORMAL);
    }

    @GTGameTest(batch = "world.workbench")
    public static void twoFreeSlotsFitPlanksAndRedstone(GTGameTestHelper test) throws IOException {
        piston(test, 2, false, Piston.NORMAL);
    }

    @GTGameTest(batch = "world.workbench")
    public static void mossyPistonCanReserveTheLastSlotForRedstone(GTGameTestHelper test) throws IOException {
        piston(test, 1, false, Piston.MOSSY);
    }

    @GTGameTest(batch = "world.workbench")
    public static void missingStoneDoesNotDiscardFeasiblePlankMemory(GTGameTestHelper test) throws IOException {
        piston(test, 2, false, Piston.READY_REDSTONE);
    }

    @GTGameTest(batch = "world.workbench")
    public static void stickyPistonKeepsRequiredNestedRedstone(GTGameTestHelper test) throws IOException {
        piston(test, 1, false, Piston.STICKY);
    }

    @GTGameTest(batch = "world.workbench")
    public static void stickyPistonWithTwoSubstitutions(GTGameTestHelper test) throws IOException {
        piston(test, 1, true, Piston.STICKY_MOSSY);
    }

    @GTGameTest(batch = "world.workbench")
    public static void hammerAndPlanksAlternative(GTGameTestHelper test) throws IOException {
        piston(test, 1, false, Piston.HAMMER);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftSkipsBothOptionalSteps(GTGameTestHelper test) throws IOException {
        piston(test, 1, true, Piston.HAMMER);
    }

    @GTGameTest(batch = "world.workbench")
    public static void stickyPistonNeedsOneBatch(GTGameTestHelper test) throws IOException {
        piston(test, 1, false, Piston.PARTIAL);
    }

    private enum Piston { NORMAL, MOSSY, READY_REDSTONE, STICKY, STICKY_MOSSY, HAMMER, PARTIAL }

    private static void piston(GTGameTestHelper test, int free, boolean shift, Piston example) throws IOException {
        boolean partial = example == Piston.PARTIAL;
        boolean grind = example == Piston.HAMMER;
        boolean ready = example == Piston.READY_REDSTONE;
        boolean sticky = partial || example == Piston.STICKY || example == Piston.STICKY_MOSSY;
        boolean mossy = grind || ready || example == Piston.MOSSY || example == Piston.STICKY_MOSSY;
        var blocked = ready ? ItemStack.EMPTY : oak(partial ? 1 : 3);
        var source = filteredBuffer(test, blocked);
        if (mossy) source.setStackInSlot(1, new ItemStack(Blocks.COBBLESTONE, 4));
        var bench = bench(test);
        var small = OreDictUnifier.get(OrePrefix.dustSmall, Materials.Redstone);
        var bronze = OreDictUnifier.get(OrePrefix.ingot, Materials.Bronze);
        var log = new ItemStack(Blocks.LOG);
        var redstone = new ItemStack(Items.REDSTONE);
        remember(test, bench, oak(2), log);
        remember(test, bench, redstone, small, small, ItemStack.EMPTY, small, small);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, new ItemStack(Blocks.LOG, 3));
        internal.setStackInSlot(1, ready || partial ? new ItemStack(Items.REDSTONE, partial ? 2 : 1) :
                OreDictUnifier.get(OrePrefix.dustSmall, Materials.Redstone, 5));
        var stone = mossy ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE;
        internal.setStackInSlot(2, new ItemStack(stone, partial ? 5 : 4));
        internal.setStackInSlot(3, OreDictUnifier.get(OrePrefix.ingot, Materials.Bronze, partial ? 2 : 1));
        internal.setStackInSlot(4, birch(partial ? 2 : 3));
        for (int i = 5 + free; i < internal.getSlots(); i++) {
            internal.setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
        var grid = bench.getCraftingGrid();
        var cobble = new ItemStack(Blocks.COBBLESTONE);
        var hammer = grind ? ToolItems.HARD_HAMMER.get(Materials.Steel) : ItemStack.EMPTY;
        if (grind) {
            remember(test, bench, cobble, hammer, ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Blocks.STONE));
            internal.setStackInSlot(6, hammer.copy());
        }
        ItemStack[] inputs = { oak(1), oak(1), oak(1), cobble, bronze, cobble, cobble, redstone, cobble };
        if (sticky) {
            remember(test, bench, new ItemStack(Blocks.PISTON), inputs);
            internal.setStackInSlot(5 + free, new ItemStack(Items.SLIME_BALL));
            grid.setStackInSlot(0, new ItemStack(Items.SLIME_BALL));
            grid.setStackInSlot(3, new ItemStack(Blocks.PISTON));
        } else {
            for (int i = 0; i < inputs.length; i++) grid.setStackInSlot(i, inputs[i].copy());
        }
        click(test, bench, new ItemStack(sticky ? Blocks.STICKY_PISTON : Blocks.PISTON), shift, true);
        test.assertEquals(blocked.getCount(), count(source, oak(1)), "Blocked oak");
        if (partial) {
            test.assertEquals(2, count(internal, log), "Logs");
            test.assertEquals(1, count(internal, birch(1)), "Birch");
            test.assertEquals(1, count(internal, redstone), "Redstone");
            test.assertEquals(1, count(internal, bronze), "Bronze");
            test.assertEquals(1, count(internal, cobble), "Cobble");
            test.assertEquals((internal.getSlots() - 7) * 64 + 6, total(internal), "Remaining items");
            test.succeedWhen(() -> true);
            return;
        }
        if (grind) test.assertTrue(ItemStack.areItemStacksEqual(hammer, internal.getStackInSlot(6)), "Hammer");
        test.assertEquals(free == 1 ? 3 : 1, count(internal, log), "Logs");
        test.assertEquals(free == 1 ? 0 : 1, count(internal, oak(1)), "Spare oak");
        test.assertEquals(free == 1 ? 0 : 3, count(internal, birch(1)), "Birch");
        test.assertEquals(ready ? 0 : 1, count(internal, small), "Small redstone dust");
        int filler = (internal.getSlots() - 5 - free - (sticky || grind ? 1 : 0)) * 64;
        test.assertEquals(filler, count(internal, new ItemStack(Blocks.STONE)), "Filler");
        int remaining = filler + (free == 1 ? 4 : 6) - (ready ? 1 : 0) + (shift ? 1 : 0) + (grind ? 1 : 0);
        test.assertEquals(remaining, total(internal), "Piston inputs");
        test.assertEquals(mossy ? 4 : 0, count(source, new ItemStack(Blocks.COBBLESTONE)), "Blocked cobblestone");
        test.succeedWhen(() -> true);
    }
}
