package gregtech.common.metatileentities.workbench;

import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainStep;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.logicWithCached;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.matrixOf;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.shapeless;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.stepOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingChainStockFallbackTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void shiftUsesSubstituteWhenSparePlanksWouldTakeTheOnlyOutputSlot() {
        var inv = woodStock(false);
        var sticks = new ItemStack(Items.STICK, 2);
        var oak = new ItemStack(Blocks.PLANKS);
        var wood = Ingredient.fromStacks(oak, new ItemStack(Blocks.PLANKS, 1, 2));
        var logic = logicWithCached(inv, matrixOf(oak, oak), shapeless(sticks, wood, wood));

        var crafted = logic.executeShiftChainRound(Collections.singletonList(plankStep()),
                ShiftTransferSlot.fromHandler(inv), null, null);
        assertTrue(ItemStack.areItemStacksEqual(sticks, crafted));
        assertTrue(ItemStack.areItemStacksEqual(sticks, inv.getStackInSlot(1)));
        assertEquals(2, inv.getStackInSlot(0).getCount());
        assertEquals(64, inv.getStackInSlot(2).getCount());
        assertEquals(1, inv.getStackInSlot(3).getCount());
    }

    @Test
    void cursorRejectionDoesNotRetryWithAvailableSubstitutes() {
        var inv = woodStock(false);
        var oak = new ItemStack(Blocks.PLANKS);
        var wood = Ingredient.fromStacks(oak, new ItemStack(Blocks.PLANKS, 1, 2));
        var recipe = shapeless(new ItemStack(Items.STICK, 2), wood, wood);
        var logic = logicWithCached(inv, matrixOf(oak, oak), recipe);
        var calls = new AtomicInteger();

        var result = logic.executeChainCraftRound(Collections.singletonList(plankStep()), null,
                stack -> calls.incrementAndGet() > 1);

        assertTrue(result.isEmpty());
        assertEquals(1, calls.get());
        assertEquals(2, inv.getStackInSlot(0).getCount());
        assertTrue(inv.getStackInSlot(1).isEmpty());
        assertEquals(64, inv.getStackInSlot(2).getCount());
        assertEquals(3, inv.getStackInSlot(3).getCount());
    }

    @Test
    void cursorCraftUsesSubstituteToMakeSpaceForTheReturnedBucket() {
        var inv = woodStock(true);
        var oak = new ItemStack(Blocks.PLANKS);
        var wood = Ingredient.fromStacks(oak, new ItemStack(Blocks.PLANKS, 1, 2));
        var milk = new ItemStack(Items.MILK_BUCKET);
        var result = new ItemStack(Items.CAKE);
        var target = shapeless(result, wood, wood, Ingredient.fromStacks(milk));
        var logic = logicWithCached(inv, matrixOf(oak, oak, milk), target);

        var crafted = logic.executeChainCraftRound(Collections.singletonList(plankStep()), null, null);
        assertTrue(ItemStack.areItemStacksEqual(result, crafted));
        assertEquals(2, inv.getStackInSlot(0).getCount());
        assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.BUCKET), inv.getStackInSlot(1)));
        assertEquals(64, inv.getStackInSlot(2).getCount());
        assertEquals(2, inv.getStackInSlot(3).getCount());
        assertTrue(inv.getStackInSlot(4).isEmpty());
    }

    private static ItemStackHandler woodStock(boolean withMilk) {
        var inv = new ItemStackHandler(withMilk ? 5 : 4) {
            @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) { return slot != 4; }
            @Override public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                return slot == 2 ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
            }
        };
        inv.setStackInSlot(0, new ItemStack(Blocks.LOG, 2));
        inv.setStackInSlot(2, new ItemStack(Blocks.PLANKS, 64));
        inv.setStackInSlot(3, new ItemStack(Blocks.PLANKS, 3, 2));
        if (withMilk) {
            inv.setStackInSlot(1, new ItemStack(Blocks.PLANKS));
            inv.setStackInSlot(4, new ItemStack(Items.MILK_BUCKET));
        }
        return inv;
    }

    private static ChainStep plankStep() {
        ItemStack planks = new ItemStack(Blocks.PLANKS, 4);
        var boards = shapeless(planks, Ingredient.fromStacks(new ItemStack(Blocks.LOG)));
        return stepOf(boards, planks, new ItemStack(Blocks.LOG));
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void fullInventoryKeepsTheRequiredStepRegardlessOfLeafOrder(boolean woodFirst) {
        var oak = new ItemStack(Blocks.PLANKS);
        var birch = new ItemStack(Blocks.PLANKS, 1, 2);
        var iron = new ItemStack(Items.IRON_INGOT);
        var nugget = new ItemStack(Items.IRON_NUGGET);
        var inv = new ItemStackHandler(3);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_NUGGET, 9));
        inv.setStackInSlot(1, new ItemStack(Blocks.LOG, 2));
        inv.setStackInSlot(2, birch.copy());
        var target = shapeless(new ItemStack(Items.APPLE), Ingredient.fromStacks(iron), Ingredient.fromStacks(oak, birch));
        var logic = logicWithCached(inv, woodFirst ? matrixOf(oak, iron) : matrixOf(iron, oak), target);
        var metal = shapeless(iron, Collections.nCopies(9, Ingredient.fromStacks(nugget)).toArray(new Ingredient[0]));
        var ironStep = stepOf(metal, iron, Collections.nCopies(9, nugget).toArray(new ItemStack[0]));
        var steps = woodFirst ? Arrays.asList(plankStep(), ironStep) : Arrays.asList(ironStep, plankStep());

        assertEquals(Items.APPLE, logic.executeChainCraftRound(steps, null, null).getItem());
        assertTrue(inv.getStackInSlot(0).isEmpty());
        assertEquals(2, inv.getStackInSlot(1).getCount());
        assertTrue(inv.getStackInSlot(2).isEmpty());
    }
}
