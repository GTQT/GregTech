package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.io.IOException;

import static gregtech.gametest.WorkbenchSharedResourceGameTests.filteredBuffer;
import static gregtech.gametest.WorkbenchSharedResourceGameTests.remember;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.click;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.total;
import static net.minecraft.item.ItemStack.EMPTY;

public final class WorkbenchToolChainGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void useMossyWhenHammerCannotBeMade(GTGameTestHelper test) throws IOException {
        hammer(test, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void useOneStoneAndThreeMossy(GTGameTestHelper test) throws IOException {
        hammer(test, true, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void pistonFromTwoLogsNeedsOnlyOneStoneAndThreeMossy(GTGameTestHelper test) throws IOException {
        hammer(test, true, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void unavailableToolSubtreeKeepsPlankBatch(GTGameTestHelper test) throws IOException {
        hammer(test, false, true);
    }

    private static void hammer(GTGameTestHelper test, boolean crushOne, boolean logs) throws IOException {
        int blocked = crushOne ? 3 : 4;
        var cobble = new ItemStack(Blocks.COBBLESTONE);
        var source = filteredBuffer(test, new ItemStack(Blocks.COBBLESTONE, blocked));
        var bench = bench(test);
        var steel = OreDictUnifier.get(OrePrefix.ingot, Materials.Steel);
        var bronze = OreDictUnifier.get(OrePrefix.ingot, Materials.Bronze);
        var small = OreDictUnifier.get(OrePrefix.dustSmall, Materials.Redstone);
        var hammer = ToolItems.HARD_HAMMER.get(Materials.Steel);
        var stick = new ItemStack(Items.STICK);
        var red = new ItemStack(Items.REDSTONE);
        var stone = new ItemStack(Blocks.STONE);
        if (logs || crushOne) remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        if (logs && !crushOne) {
            var birch = new ItemStack(Blocks.PLANKS, 1, 2);
            remember(test, bench, new ItemStack(Items.STICK, 2), birch, EMPTY, EMPTY, birch);
        }
        remember(test, bench, hammer, steel, steel, EMPTY, steel, steel, stick, steel, steel);
        remember(test, bench, cobble, hammer, EMPTY, EMPTY, stone);
        if (!crushOne) remember(test, bench, red, small, small, EMPTY, small, small);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, logs ? new ItemStack(Blocks.LOG, 2) : oak(3));
        internal.setStackInSlot(1, new ItemStack(Blocks.MOSSY_COBBLESTONE, blocked));
        internal.setStackInSlot(2, bronze.copy());
        internal.setStackInSlot(3, crushOne || logs ? red.copy() :
                OreDictUnifier.get(OrePrefix.dustSmall, Materials.Redstone, 4));
        internal.setStackInSlot(4, new ItemStack(Blocks.STONE, crushOne ? 1 : 4));
        if (crushOne) {
            internal.setStackInSlot(5, OreDictUnifier.get(OrePrefix.ingot, Materials.Steel, 6));
            internal.setStackInSlot(6, stick.copy());
        }
        ItemStack[] grid = { oak(1), oak(1), oak(1), cobble, bronze, cobble, cobble, red, cobble };
        for (int i = 0; i < grid.length; i++) bench.getCraftingGrid().setStackInSlot(i, grid[i].copy());
        click(test, bench, new ItemStack(Blocks.PISTON), false, true);
        test.assertEquals(blocked, count(source, cobble), "Filtered cobblestone");
        test.assertEquals(blocked, total(source), "Unexpected items in filtered buffer");
        test.assertEquals(crushOne ? 0 : 4, count(internal, stone), "Stone");
        test.assertEquals(0, count(internal, new ItemStack(Blocks.MOSSY_COBBLESTONE)), "Mossy");
        test.assertEquals(0, count(internal, steel), "Steel");
        test.assertEquals(0, count(internal, stick), "Stick");
        test.assertEquals(logs ? 1 : 0, count(internal, oak(1)), "Spare planks");
        test.assertEquals(0, count(internal, new ItemStack(Blocks.LOG)), "Logs");
        if (crushOne) checkHammerUsedOnce(test, internal, hammer);
        test.assertEquals((crushOne ? 1 : 4) + (logs ? 1 : 0), total(internal), "Unexpected intermediate");
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void stickyPistonKeepsHammerWhenCrushingIsSkipped(GTGameTestHelper test) throws IOException {
        stickyPiston(test, true, 6);
    }

    @GTGameTest(batch = "world.workbench")
    public static void stickyPistonWithoutCrushingRecipeUsesOneHammer(GTGameTestHelper test) throws IOException {
        stickyPiston(test, false, 6);
    }

    @GTGameTest(batch = "world.workbench")
    public static void missingSteelLeavesStickyPistonInputsIntact(GTGameTestHelper test) throws IOException {
        stickyPiston(test, true, 5);
    }

    private static void stickyPiston(GTGameTestHelper test, boolean rememberCrushing, int ingots) throws IOException {
        var cobble = new ItemStack(Blocks.COBBLESTONE);
        var source = filteredBuffer(test, new ItemStack(Blocks.COBBLESTONE, 4));
        var bench = bench(test);
        var steel = OreDictUnifier.get(OrePrefix.ingot, Materials.Steel);
        var bronze = OreDictUnifier.get(OrePrefix.ingot, Materials.Bronze);
        var hammer = ToolItems.HARD_HAMMER.get(Materials.Steel);
        var stick = new ItemStack(Items.STICK);
        var red = new ItemStack(Items.REDSTONE);
        remember(test, bench, hammer, steel, steel, EMPTY, steel, steel, stick, steel, steel);
        if (rememberCrushing) remember(test, bench, cobble, hammer, EMPTY, EMPTY, new ItemStack(Blocks.STONE));
        var piston = new ItemStack(Blocks.PISTON);
        remember(test, bench, piston, oak(1), oak(1), oak(1), cobble, bronze, cobble, cobble, red, cobble);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, oak(3));
        internal.setStackInSlot(1, new ItemStack(Blocks.MOSSY_COBBLESTONE, 4));
        internal.setStackInSlot(2, bronze.copy());
        internal.setStackInSlot(3, red.copy());
        internal.setStackInSlot(4, MetaItems.STICKY_RESIN.getStackForm());
        internal.setStackInSlot(5, OreDictUnifier.get(OrePrefix.ingot, Materials.Steel, ingots));
        internal.setStackInSlot(6, stick.copy());
        bench.getCraftingGrid().setStackInSlot(0, hammer.copy());
        bench.getCraftingGrid().setStackInSlot(3, MetaItems.STICKY_RESIN.getStackForm());
        bench.getCraftingGrid().setStackInSlot(6, piston.copy());
        var initial = new ItemStack[internal.getSlots()];
        for (int i = 0; i < initial.length; i++) initial[i] = internal.getStackInSlot(i).copy();
        click(test, bench, new ItemStack(Blocks.STICKY_PISTON), false, ingots == 6);
        test.assertEquals(4, count(source, cobble), "Filtered cobblestone");
        test.assertEquals(4, total(source), "Unexpected items in filtered buffer");
        if (ingots == 6) {
            checkHammerUsedOnce(test, internal, hammer);
            test.assertEquals(1, total(internal), "Only the shared hammer should remain");
        } else {
            for (int i = 0; i < initial.length; i++) {
                test.assertTrue(ItemStack.areItemStacksEqual(initial[i], internal.getStackInSlot(i)),
                        "Missing hammer changed slot " + i);
            }
        }
        test.succeedWhen(() -> true);
    }

    private static void checkHammerUsedOnce(GTGameTestHelper test, IItemHandler inventory, ItemStack hammer) {
        for (int i = 0; i < inventory.getSlots(); i++) {
            var stack = inventory.getStackInSlot(i);
            if (stack.getItem() != hammer.getItem()) continue;
            test.assertEquals(Materials.Steel, ToolItems.HARD_HAMMER.getToolMaterial(stack), "Hammer material");
            test.assertEquals(2, stack.getItemDamage(), "Hammer wear");
            return;
        }
        test.fail("Missing returned hammer");
    }

    @GTGameTest(batch = "world.workbench")
    public static void lastSawInToolbelt(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        var saw = ToolItems.SAW.get(Materials.Steel);
        saw.setItemDamage(saw.getMaxDamage() - 1);
        var belt = ToolItems.TOOLBELT.get(Materials.Steel);
        var tools = belt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        test.assertTrue(tools.insertItem(0, saw.copy(), false).isEmpty(), "Belt");
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, belt);
        internal.setStackInSlot(1, oak(4));
        bench.getCraftingGrid().setStackInSlot(0, saw.copy());
        bench.getCraftingGrid().setStackInSlot(3, oak(1));
        bench.getCraftingGrid().setStackInSlot(6, oak(1));
        click(test, bench, new ItemStack(Items.STICK, 4), false, true);
        var returned = internal.getStackInSlot(0);
        test.assertEquals(belt.getItem(), returned.getItem(), "Returned belt");
        test.assertTrue(ToolItems.TOOLBELT.getToolInSlot(returned, 0).isEmpty(), "Broken saw");
        test.assertEquals(2, count(internal, oak(1)), "Boards");
        test.succeedWhen(() -> true);
    }
}
