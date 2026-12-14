package gregtech.gametest;

import gregtech.api.unification.material.Materials;
import gregtech.api.util.DummyContainer;
import gregtech.api.util.Mods;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.GameType;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import java.io.IOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.CONTROLLER;
import static gregtech.gametest.QuantumWorkbenchGameTests.filter;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.birch;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.click;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.total;
import static net.minecraft.item.ItemStack.EMPTY;

public final class WorkbenchSharedResourceGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void saveLastSawUseForSticks(GTGameTestHelper test) throws IOException {
        sticks(test, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftSavesLastSawUseForSticks(GTGameTestHelper test) throws IOException {
        sticks(test, false, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void freshSawMakesPlanksBeforeSticks(GTGameTestHelper test) throws IOException {
        sticks(test, true, false);
    }

    private static void sticks(GTGameTestHelper test, boolean fresh, boolean shift) throws IOException {
        // Forestry replaces the vanilla saw recipes. Use larch whenever its module is present.
        boolean forestry = Mods.ForestryArboriculture.isModLoaded();
        var log = forestry ? Mods.Forestry.getItem("logs.0") : new ItemStack(Blocks.LOG);
        var boards = forestry ? Mods.Forestry.getItem("planks.0") : oak(1);
        var blocked = boards.copy();
        blocked.setCount(2);
        var source = filteredBuffer(test, blocked);
        var bench = bench(test);
        var saw = ToolItems.SAW.get(Materials.Steel);
        if (!fresh) saw.setItemDamage(saw.getMaxDamage() - 1);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, saw.copy());
        internal.setStackInSlot(1, birch(2));
        internal.setStackInSlot(2, log.copy());
        var batch = boards.copy();
        batch.setCount(4);
        remember(test, bench, batch, saw, EMPTY, EMPTY, log);
        bench.getCraftingGrid().setStackInSlot(0, saw.copy());
        bench.getCraftingGrid().setStackInSlot(3, boards.copy());
        bench.getCraftingGrid().setStackInSlot(6, boards.copy());
        click(test, bench, new ItemStack(Items.STICK, 4), shift, true);
        test.assertEquals(fresh ? 0 : 1, count(internal, log), "Log");
        test.assertEquals(fresh ? 2 : 0, count(internal, boards), "Spare planks");
        test.assertEquals(fresh ? 2 : 0, count(internal, birch(1)), "Birch");
        if (fresh) {
            test.assertEquals(saw.getItem(), internal.getStackInSlot(0).getItem(), "Returned saw");
            test.assertEquals(4, internal.getStackInSlot(0).getItemDamage(), "Two saw uses");
        }
        test.assertEquals((fresh ? 5 : 1) + (shift ? 4 : 0), total(internal), "Saw or materials duplicated");
        checkFilter(test, source, blocked);
    }

    @GTGameTest(batch = "world.workbench")
    public static void creativeCanReuseLastSawForBothStickBatches(GTGameTestHelper test) throws IOException {
        ladder(test, GameType.CREATIVE, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftCreativeCanReuseLastSawForBothStickBatches(GTGameTestHelper test) throws IOException {
        ladder(test, GameType.CREATIVE, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void survivalCannotReuseBrokenSawForSecondStickBatch(GTGameTestHelper test) throws IOException {
        ladder(test, GameType.SURVIVAL, false);
    }

    private static void ladder(GTGameTestHelper test, GameType mode, boolean shift) throws IOException {
        var source = filteredBuffer(test, oak(4));
        var saw = ToolItems.SAW.get(Materials.Steel);
        saw.setItemDamage(saw.getMaxDamage() - 1);
        var bench = ladderBench(test, saw);
        var internal = bench.getInternalInventory();
        boolean creative = mode == GameType.CREATIVE;
        click(test, bench, new ItemStack(Blocks.LADDER, 3), shift, creative, mode);
        test.assertTrue(ItemStack.areItemStacksEqual(saw, internal.getStackInSlot(0)), "Saw changed");
        if (!creative) {
            test.assertTrue(ItemStack.areItemStacksEqual(birch(4), internal.getStackInSlot(1)), "Birch moved");
        }
        test.assertEquals(creative ? 0 : 4, count(internal, birch(1)), "Birch");
        test.assertEquals(creative ? 1 : 0, count(internal, new ItemStack(Items.STICK)), "Spare sticks");
        test.assertEquals(creative ? (shift ? 5 : 2) : 5, total(internal), "Ladder inputs");
        checkFilter(test, source, oak(4));
    }

    static MetaTileEntityWorkbench ladderBench(GTGameTestHelper test, ItemStack saw) {
        var bench = bench(test);
        bench.getInternalInventory().setStackInSlot(0, saw.copy());
        bench.getInternalInventory().setStackInSlot(1, birch(4));
        remember(test, bench, new ItemStack(Items.STICK, 4), saw, EMPTY, EMPTY, oak(1), EMPTY, EMPTY, oak(1));
        for (int i : new int[] { 0, 2, 3, 4, 5, 6, 8 }) {
            bench.getCraftingGrid().setStackInSlot(i, new ItemStack(Items.STICK));
        }
        return bench;
    }

    static IItemHandlerModifiable filteredBuffer(GTGameTestHelper test, ItemStack blocked) {
        var buffer = test.placeMTE(CONTROLLER, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        filter(buffer, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, birch(1));
        buffer.getExportItems().setStackInSlot(0, blocked.copy());
        return buffer.getExportItems();
    }

    private static void checkFilter(GTGameTestHelper test, IItemHandler source, ItemStack blocked) {
        test.assertTrue(ItemStack.areItemStacksEqual(blocked, source.getStackInSlot(0)), "Bypassed extract filter");
        test.assertEquals(blocked.getCount(), total(source), "Unexpected buffer contents");
        test.succeedWhen(() -> true);
    }

    static void remember(GTGameTestHelper test, MetaTileEntityWorkbench bench, ItemStack expected,
                         ItemStack... inputs) {
        var grid = new InventoryCrafting(new DummyContainer(), 3, 3);
        for (int i = 0; i < inputs.length; i++) grid.setInventorySlotContents(i, inputs[i].copy());
        var recipe = CraftingManager.findMatchingRecipe(grid, test.world());
        test.assertTrue(recipe != null && ItemStack.areItemStacksEqual(expected, recipe.getCraftingResult(grid)),
                "Missing intermediate recipe for " + expected);
        bench.getRecipeMemory().notifyRecipePerformed(grid, expected);
    }
}
