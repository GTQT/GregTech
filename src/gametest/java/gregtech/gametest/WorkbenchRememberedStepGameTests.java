package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.DummyContainer;
import gregtech.common.covers.ItemFilterMode;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.util.EnumFacing;

import static gregtech.gametest.QuantumWorkbenchGameTests.filter;
import static gregtech.gametest.QuantumWorkbenchGameTests.withNetwork;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.birch;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.click;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;

public final class WorkbenchRememberedStepGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void substituteInRememberedStep(GTGameTestHelper test) {
        torches(test, false, 2, true, Memory.STICKS);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftSubstituteInRememberedStep(GTGameTestHelper test) {
        torches(test, true, 2, true, Memory.STICKS);
    }

    @GTGameTest(batch = "world.workbench")
    public static void rememberedStepWithoutExactStock(GTGameTestHelper test) {
        torches(test, false, 0, true, Memory.STICKS);
    }

    @GTGameTest(batch = "world.workbench")
    public static void blockedPlanksCannotSupplyRememberedStep(GTGameTestHelper test) {
        torches(test, false, 2, false, Memory.STICKS);
    }

    @GTGameTest(batch = "world.workbench")
    public static void unavailablePlankRecipeDoesNotBlockStockedSubstitutes(GTGameTestHelper test) {
        torches(test, false, 2, true, Memory.PLANKS_AND_STICKS);
    }

    @GTGameTest(batch = "world.workbench")
    public static void useStockWhenPlanksCannotFitBeforeMakingSticks(GTGameTestHelper test) {
        torches(test, false, 2, true, Memory.FULL);
    }

    @GTGameTest(batch = "world.workbench")
    public static void alternativeAfterAnotherDependency(GTGameTestHelper test) {
        torches(test, false, 2, true, Memory.BOTH_BRANCHES);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftAlternativeAfterAnotherDependency(GTGameTestHelper test) {
        torches(test, true, 2, true, Memory.BOTH_BRANCHES);
    }

    @GTGameTest(batch = "world.workbench")
    public static void useMixedStockWhenSticksCannotFitAfterMakingPlanks(GTGameTestHelper test) {
        torches(test, false, 2, true, Memory.MIXED);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftUseMixedStockWhenTorchesCannotFitAfterMakingPlanks(GTGameTestHelper test) {
        torches(test, true, 2, true, Memory.MIXED);
    }

    private enum Memory { STICKS, PLANKS_AND_STICKS, BOTH_BRANCHES, FULL, MIXED }

    private static void torches(GTGameTestHelper test, boolean shift, int blockedOak, boolean allowBirch,
                                Memory memory) {
        withNetwork(test, shift, (controller, proxy, first, second) -> {
            ItemStack allowed = allowBirch ? birch(1) : new ItemStack(Items.APPLE);
            filter(controller, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, allowed);
            if (proxy != null) filter(proxy, EnumFacing.WEST, ItemFilterMode.FILTER_EXTRACT, allowed.copy());
            boolean packed = memory == Memory.FULL || memory == Memory.MIXED;
            if (!packed) first.getExportItems().setStackInSlot(0, birch(2));
            if (blockedOak > 0) second.getExportItems().setStackInSlot(0, oak(blockedOak));
            var bench = bench(test);
            var grid = new InventoryCrafting(new DummyContainer(), 3, 3);
            if (memory != Memory.STICKS) {
                grid.setInventorySlotContents(0, new ItemStack(Blocks.LOG));
                var planks = CraftingManager.findMatchingRecipe(grid, test.world());
                test.assertTrue(planks != null, "Missing plank recipe");
                bench.getRecipeMemory().notifyRecipePerformed(grid, planks.getCraftingResult(grid));
            }
            grid.setInventorySlotContents(0, oak(1));
            grid.setInventorySlotContents(3, oak(1));
            var recipe = CraftingManager.findMatchingRecipe(grid, test.world());
            test.assertTrue(recipe != null, "Missing stick recipe");
            bench.getRecipeMemory().notifyRecipePerformed(grid, recipe.getCraftingResult(grid));
            var dust = OreDictUnifier.get(OrePrefix.dust, Materials.Coal);
            var internal = bench.getInternalInventory();
            var small = OreDictUnifier.get(OrePrefix.dustSmall, Materials.Coal);
            if (memory == Memory.BOTH_BRANCHES) {
                for (int slot : new int[] { 0, 1, 3, 4 }) grid.setInventorySlotContents(slot, small.copy());
                var assemble = CraftingManager.findMatchingRecipe(grid, test.world());
                test.assertTrue(assemble != null, "Missing small coal dust recipe");
                test.assertTrue(ItemStack.areItemStacksEqual(dust, assemble.getCraftingResult(grid)), "Coal dust");
                bench.getRecipeMemory().notifyRecipePerformed(grid, dust.copy());
                internal.setStackInSlot(0, OreDictUnifier.get(OrePrefix.dustSmall, Materials.Coal, 4));
            } else {
                internal.setStackInSlot(0, dust.copy());
            }
            if (packed) {
                internal.setStackInSlot(1, new ItemStack(Blocks.LOG, 2));
                internal.setStackInSlot(2, birch(memory == Memory.MIXED ? 1 : 2));
                int free = 3;
                if (memory == Memory.MIXED) internal.setStackInSlot(free++, oak(1));
                if (shift) {
                    internal.setStackInSlot(0, OreDictUnifier.get(OrePrefix.dust, Materials.Coal, 2));
                    free++; // Only the intermediate fits if new planks are stacked on the oak.
                }
                for (int i = free; i < internal.getSlots(); i++) {
                    internal.setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
                }
            }
            bench.getCraftingGrid().setStackInSlot(0, dust.copy());
            bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Items.STICK));
            if (packed && shift) {
                WorkbenchGameTests.withWorkbench(test, QuantumWorkbenchGameTests.BENCH, (player, output, id, channel) -> {
                    for (int i = 0; i < 36; i++) {
                        player.inventory.setInventorySlotContents(i, new ItemStack(Blocks.STONE, 64));
                    }
                    player.openContainer.detectAndSendChanges();
                    WorkbenchGameTests.clickOutput(output, id, player.connection, true);
                    test.assertEquals(8, count(internal, new ItemStack(Blocks.TORCH)), "Shift torches");
                    test.assertTrue(player.inventory.getItemStack().isEmpty(), "Cursor changed");
                });
            } else {
                click(test, bench, new ItemStack(Blocks.TORCH, 4), shift, allowBirch);
            }
            test.assertEquals(blockedOak, count(second.getExportItems(), oak(1)), "Blocked oak");
            test.assertEquals(allowBirch ? 0 : 2, count(first.getExportItems(), birch(1)), "Birch");
            test.assertEquals(allowBirch ? 0 : 1, count(internal, dust), "Coal dust");
            test.assertEquals(0, count(internal, small), "Unconsumed small dust");
            if (packed) {
                test.assertEquals(2, count(internal, new ItemStack(Blocks.LOG)), "Logs");
                test.assertEquals(0, count(internal, oak(1)), "Internal oak");
            }
            test.assertEquals(0, count(internal, birch(1)), "Consumed substitute");
            test.assertEquals(allowBirch && !(packed && shift) ? 1 : 0,
                    count(internal, new ItemStack(Items.STICK)), "Spare stick");
        });
    }
}
