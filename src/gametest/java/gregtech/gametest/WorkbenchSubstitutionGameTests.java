package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.DummyContainer;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.stats.StatList;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.GameType;
import net.minecraftforge.items.IItemHandler;

import java.io.IOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.QuantumWorkbenchGameTests.CONTROLLER;
import static gregtech.gametest.QuantumWorkbenchGameTests.filter;
import static gregtech.gametest.QuantumWorkbenchGameTests.withNetwork;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

public final class WorkbenchSubstitutionGameTests {

    static ItemStack oak(int count) {
        return new ItemStack(Blocks.PLANKS, count);
    }

    static ItemStack birch(int count) {
        return new ItemStack(Blocks.PLANKS, count, 2);
    }

    static int count(IItemHandler inventory, ItemStack type) {
        int total = 0;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (ItemStack.areItemsEqual(stack, type)) total += stack.getCount();
        }
        return total;
    }

    static MetaTileEntityWorkbench bench(GTGameTestHelper test) {
        return test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
    }

    @GTGameTest(batch = "world.workbench")
    public static void mixedPlanksFromDifferentSources(GTGameTestHelper test) {
        mixedPlanks(test, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftMixedPlanksFromDifferentSources(GTGameTestHelper test) {
        mixedPlanks(test, false, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void swappedPlankSources(GTGameTestHelper test) {
        mixedPlanks(test, true, false);
    }

    private static void mixedPlanks(GTGameTestHelper test, boolean reverse, boolean shift) {
        withNetwork(test, true, (controller, proxy, source, unused) -> {
            filter(controller, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, oak(1));
            filter(proxy, EnumFacing.WEST, ItemFilterMode.FILTER_EXTRACT, birch(1));
            source.getExportItems().setStackInSlot(0, reverse ? birch(1) : oak(1));
            var bench = bench(test);
            var internal = bench.getInternalInventory();
            internal.setStackInSlot(0, reverse ? oak(1) : birch(1));
            bench.getCraftingGrid().setStackInSlot(0, oak(1));
            bench.getCraftingGrid().setStackInSlot(3, oak(1));
            click(test, bench, new ItemStack(Items.STICK, 2), shift, true);
            test.assertTrue(source.getExportItems().getStackInSlot(0).isEmpty(), "Network plank not consumed");
            test.assertEquals(0, count(internal, oak(1)) + count(internal, birch(1)), "Internal plank not consumed");
        });
    }

    @GTGameTest(batch = "world.workbench")
    public static void filteredBufferSuppliesBothSubstitutes(GTGameTestHelper test) throws IOException {
        var buffer = test.placeMTE(CONTROLLER, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        filter(buffer, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, birch(1));
        buffer.getExportItems().setStackInSlot(0, birch(2));
        WorkbenchGameTests.checkStickCraft(test, BENCH, bench(test), () -> buffer.getExportItems().getStackInSlot(0));
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void singleBareRouteAllowsSubstitutes(GTGameTestHelper test) {
        withNetwork(test, false, (controller, proxy, source, unused) -> {
            source.getExportItems().setStackInSlot(0, birch(2));
            WorkbenchGameTests.checkStickCraft(test, BENCH, bench(test), () -> source.getExportItems().getStackInSlot(0));
        });
    }

    @GTGameTest(batch = "world.workbench")
    public static void fullShiftOutputKeepsTheLastSawUse(GTGameTestHelper test) throws IOException {
        checkSawOutput(test, oak(2), false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void fullShiftOutputWithSubstitutesKeepsTheLastSawUse(GTGameTestHelper test) throws IOException {
        checkSawOutput(test, birch(2), false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void failedTorchOutputKeepsTheLastSawUseFromTheIntermediate(GTGameTestHelper test) throws IOException {
        checkSawOutput(test, birch(2), true);
    }

    private static void checkSawOutput(GTGameTestHelper test, ItemStack wood, boolean torches) throws IOException {
        var tools = test.placeMTE(CONTROLLER, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        var planks = test.placeMTE(BENCH.east(), MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        var saw = ToolItems.SAW.get(Materials.Steel);
        saw.setItemDamage(saw.getMaxDamage() - 1);
        filter(tools, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, saw.copy());
        filter(planks, EnumFacing.WEST, ItemFilterMode.FILTER_EXTRACT, wood.copy());
        tools.getExportItems().setStackInSlot(0, saw.copy());
        planks.getExportItems().setStackInSlot(0, wood.copy());
        var bench = bench(test);
        var internal = bench.getInternalInventory();
        for (int i = 0; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        if (torches) {
            var grid = new InventoryCrafting(new DummyContainer(), 3, 3);
            grid.setInventorySlotContents(0, saw.copy());
            grid.setInventorySlotContents(3, oak(1));
            grid.setInventorySlotContents(6, oak(1));
            var sticks = CraftingManager.findMatchingRecipe(grid, test.world());
            test.assertTrue(sticks != null, "Missing saw recipe");
            bench.getRecipeMemory().notifyRecipePerformed(grid, sticks.getCraftingResult(grid));
            internal.setStackInSlot(1, ItemStack.EMPTY); // Only the spare sticks fit.
            internal.setStackInSlot(2, OreDictUnifier.get(OrePrefix.dust, Materials.Coal, 2));
            bench.getCraftingGrid().setStackInSlot(0, OreDictUnifier.get(OrePrefix.dust, Materials.Coal));
            bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Items.STICK));
        } else {
            bench.getCraftingGrid().setStackInSlot(0, saw.copy());
            bench.getCraftingGrid().setStackInSlot(3, oak(1));
            bench.getCraftingGrid().setStackInSlot(6, oak(1));
        }
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            for (int i = 0; i < 36; i++) player.inventory.setInventorySlotContents(i, new ItemStack(Blocks.STONE, 64));
            player.openContainer.detectAndSendChanges();
            var breaks = StatList.getObjectBreakStats(saw.getItem());
            test.assertTrue(breaks != null, "Missing saw statistic");
            int before = player.getStatFile().readStat(breaks);
            clickOutput(output, id, player.connection, true);
            test.assertEquals(0, bench.getItemsCrafted(), "No output room");
            test.assertTrue(ItemStack.areItemStacksEqual(saw, tools.getExportItems().getStackInSlot(0)), "Saw");
            test.assertTrue(ItemStack.areItemStacksEqual(wood, planks.getExportItems().getStackInSlot(0)), "Planks");
            test.assertEquals(before, player.getStatFile().readStat(breaks), "Blocked output broke a saw");

            internal.setStackInSlot(0, ItemStack.EMPTY);
            clickOutput(output, id, player.connection, true);
            ItemStack result = torches ? new ItemStack(Blocks.TORCH) : new ItemStack(Items.STICK);
            test.assertEquals(torches ? 8 : 4, count(internal, result), "Output with room");
            if (torches) {
                test.assertEquals(2, count(internal, new ItemStack(Items.STICK)), "Spare sticks");
                test.assertEquals(0, count(internal, OreDictUnifier.get(OrePrefix.dust, Materials.Coal)), "Coal");
            }
            test.assertEquals(before + 1, player.getStatFile().readStat(breaks), "One real break");
            test.assertTrue(tools.getExportItems().getStackInSlot(0).isEmpty(), "Saw not consumed");
            test.assertTrue(planks.getExportItems().getStackInSlot(0).isEmpty(), "Wood not consumed");
        });
        test.succeedWhen(() -> true);
    }

    static void click(GTGameTestHelper test, MetaTileEntityWorkbench bench, ItemStack expected,
                      boolean shift, boolean allowed) throws IOException {
        click(test, bench, expected, shift, allowed, GameType.SURVIVAL);
    }

    static void click(GTGameTestHelper test, MetaTileEntityWorkbench bench, ItemStack expected,
                      boolean shift, boolean allowed, GameType mode) throws IOException {
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            if (mode == GameType.CREATIVE) player.setGameType(mode);
            player.openContainer.detectAndSendChanges();
            test.assertTrue(ItemStack.areItemStacksEqual(expected, output.getIngredient()), "Output template");
            clickOutput(output, id, player.connection, shift);
            int made = allowed ? expected.getCount() : 0;
            test.assertEquals(made, bench.getItemsCrafted(), "Craft count");
            test.assertTrue(ItemStack.areItemStacksEqual(shift || !allowed ? ItemStack.EMPTY : expected,
                    player.inventory.getItemStack()), "Wrong cursor");
            test.assertEquals(shift ? made : 0, count(bench.getInternalInventory(), expected), "Shift output");
            test.assertTrue(player.inventory.isEmpty(), "Unexpected player inventory changes");
            test.assertEquals(0, total(bench.getToolInventory()), "Unexpected tool slot contents");
        });
    }

    static int total(IItemHandler inventory) {
        int count = 0;
        for (int i = 0; i < inventory.getSlots(); i++) count += inventory.getStackInSlot(i).getCount();
        return count;
    }
}
