package gregtech.common.metatileentities.workbench;

import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainStep;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingChainRoundAtomicityTest {

    private static Item damageableSaw;

    @BeforeAll
    static void setUpClass() {
        Bootstrap.register();
        damageableSaw = new Item() {
            { setMaxStackSize(1); setMaxDamage(16); }
            @Override public boolean hasContainerItem(@NotNull ItemStack stack) { return true; }
            @Override public @NotNull ItemStack getContainerItem(@NotNull ItemStack stack) {
                int next = stack.getItemDamage() + 1;
                return next > stack.getMaxDamage() ? ItemStack.EMPTY : new ItemStack(this, 1, next);
            }
        };
    }

    @Test
    void shiftChainRoundAbortsAtomicallyWhenPlankIntermediateConsumesSoleFreeSlot() {
        ItemStack plank = new ItemStack(Blocks.PLANKS, 4);
        IRecipe sawPlanks = shapeless(plank, Ingredient.fromItem(damageableSaw),
                Ingredient.fromStacks(new ItemStack(Blocks.LOG)));
        IRecipe makeSticks = shapeless(new ItemStack(Items.STICK, 2),
                Ingredient.fromStacks(new ItemStack(Blocks.PLANKS)),
                Ingredient.fromStacks(new ItemStack(Blocks.PLANKS)));
        ItemStackHandler inv = new ItemStackHandler(3);
        inv.setStackInSlot(0, new ItemStack(damageableSaw));
        inv.setStackInSlot(1, new ItemStack(Blocks.LOG, 2));
        ItemStackHandler grid = matrixOf(new ItemStack(Blocks.PLANKS), new ItemStack(Blocks.PLANKS));
        ChainStep plankStep = stepOf(sawPlanks, plank, new ItemStack(damageableSaw), new ItemStack(Blocks.LOG));
        CraftingRecipeLogic logic = logicWithCached(inv, grid, makeSticks);

        ItemStack crafted = logic.executeShiftChainRound(
                Collections.singletonList(plankStep), ShiftTransferSlot.fromHandler(inv), null, null);
        assertTrue(crafted.isEmpty());
        assertEquals(0, inv.getStackInSlot(0).getItemDamage());
        assertEquals(2, inv.getStackInSlot(1).getCount());
        assertTrue(inv.getStackInSlot(2).isEmpty());
    }

    @Test
    void shiftChainBatchCommitsWhenLastLogVacatesSlotAndReusesSurplusPlanksNextRound() {
        ItemStack plankOut = new ItemStack(Blocks.PLANKS, 4);
        IRecipe sawPlanks = shapeless(plankOut, Ingredient.fromItem(damageableSaw),
                Ingredient.fromStacks(new ItemStack(Blocks.LOG)));
        IRecipe makeSticks = shapeless(new ItemStack(Items.STICK, 2),
                Ingredient.fromStacks(new ItemStack(Blocks.PLANKS)),
                Ingredient.fromStacks(new ItemStack(Blocks.PLANKS)));
        ItemStackHandler inv = new ItemStackHandler(3);
        inv.setStackInSlot(0, new ItemStack(damageableSaw));
        inv.setStackInSlot(1, new ItemStack(Blocks.LOG, 1));
        ItemStackHandler grid = matrixOf(new ItemStack(Blocks.PLANKS), new ItemStack(Blocks.PLANKS));
        ChainStep plankStep = stepOf(sawPlanks, plankOut, new ItemStack(damageableSaw), new ItemStack(Blocks.LOG));
        CraftingRecipeLogic logic = logicWithCached(inv, grid, makeSticks);

        int total = logic.performShiftCraftChainBatch(Collections.singletonList(plankStep),
                ShiftTransferSlot.fromHandler(inv), null,
                () -> logic.countItemInInventory(new ItemStack(Blocks.PLANKS)) >= 2 ?
                        Collections.emptyList() : null, null);
        assertEquals(4, total);
        assertEquals(1, inv.getStackInSlot(0).getItemDamage());
        assertEquals(4, logic.countItemInInventory(new ItemStack(Items.STICK)));
        assertEquals(0, logic.countItemInInventory(new ItemStack(Blocks.PLANKS)));
    }

    @Test
    void cursorChainRoundRollsBackDependenciesWhenCursorRejectsFinalOutput() {
        ItemStack plankOut = new ItemStack(Blocks.PLANKS, 4);
        IRecipe sawPlanks = shapeless(plankOut, Ingredient.fromItem(damageableSaw),
                Ingredient.fromStacks(new ItemStack(Blocks.LOG)));
        IRecipe makeSticks = shapeless(new ItemStack(Items.STICK, 2),
                Ingredient.fromStacks(new ItemStack(Blocks.PLANKS)),
                Ingredient.fromStacks(new ItemStack(Blocks.PLANKS)));
        ItemStackHandler inv = new ItemStackHandler(3);
        inv.setStackInSlot(0, new ItemStack(damageableSaw));
        inv.setStackInSlot(1, new ItemStack(Blocks.LOG, 1));
        ItemStackHandler grid = matrixOf(new ItemStack(Blocks.PLANKS), new ItemStack(Blocks.PLANKS));
        ChainStep plankStep = stepOf(sawPlanks, plankOut, new ItemStack(damageableSaw), new ItemStack(Blocks.LOG));
        CraftingRecipeLogic logic = logicWithCached(inv, grid, makeSticks);

        assertTrue(logic.executeChainCraftRound(Collections.singletonList(plankStep), null, res -> false).isEmpty());
        assertEquals(0, inv.getStackInSlot(0).getItemDamage());
        assertEquals(1, inv.getStackInSlot(1).getCount());
        assertTrue(inv.getStackInSlot(2).isEmpty());
    }

    static ItemStackHandler matrixOf(ItemStack... stacks) {
        ItemStackHandler grid = new ItemStackHandler(9);
        for (int i = 0; i < stacks.length; i++) grid.setStackInSlot(i, stacks[i].copy());
        return grid;
    }

    static ChainStep stepOf(IRecipe recipe, ItemStack out, ItemStack... inputs) {
        ItemStackHandler grid = matrixOf(inputs);
        return new ChainStep(MemorizedRecipe.createVirtual(CraftingRecipeLogic.wrapHandler(grid), out), recipe, 1);
    }

    static IRecipe shapeless(ItemStack out, Ingredient... ings) {
        return new ShapelessRecipes("", out, NonNullList.from(Ingredient.EMPTY, ings));
    }

    static CraftingRecipeLogic logicWithCached(ItemStackHandler inv, ItemStackHandler grid, IRecipe initial) {
        return new CraftingRecipeLogic(null, inv, grid) {
            @Override public IRecipe getCachedRecipe() {
                IRecipe c = super.getCachedRecipe();
                return c != null ? c : initial;
            }
            @Override public boolean isRecipeValid() {
                IRecipe c = getCachedRecipe();
                return c != null && c.matches(getCraftingMatrix(), null);
            }
        };
    }
}
