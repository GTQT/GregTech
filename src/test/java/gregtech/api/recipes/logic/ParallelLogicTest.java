package gregtech.api.recipes.logic;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParallelLogicTest {

    @Test
    void rejectsAReusableInputWhenMultipleAcceptedStacksStillFallShort() {
        IModuleManager previous = RecipeUnitTestFixtures.initHeadless();
        try {
            ItemStack iron = new ItemStack(Items.IRON_INGOT, 3);
            ItemStack gold = new ItemStack(Items.GOLD_INGOT, 3);
            Recipe recipe = RecipeUnitTestFixtures.recipe(Collections.singletonList(
                    new GTRecipeItemInput(iron, gold).setNonConsumable()), 20, 16, new RecipePropertyStorageImpl());
            var stock = new Object2IntOpenCustomHashMap<ItemStack>(ItemStackHashStrategy.comparingAllButCount());
            stock.put(iron, 1);
            stock.put(gold, 1);

            assertEquals(0, ParallelLogic.getMaxRatioItem(stock, recipe, 20));
        } finally {
            RecipeUnitTestFixtures.restoreModuleManager(previous);
        }
    }

    @Test
    void sumsMatchingAlternativesUsingLongBeforeApplyingParallelCap() {
        IModuleManager previous = RecipeUnitTestFixtures.initHeadless();
        try {
            ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
            ItemStack gold = new ItemStack(Items.GOLD_INGOT, 2);
            Recipe recipe = RecipeUnitTestFixtures.recipe(Arrays.asList(new GTRecipeItemInput(iron, gold)),
                    20, 16, new RecipePropertyStorageImpl());
            var stock = new Object2IntOpenCustomHashMap<ItemStack>(ItemStackHashStrategy.comparingAllButCount());
            stock.put(iron, Integer.MAX_VALUE);
            stock.put(gold, Integer.MAX_VALUE);

            assertEquals(100, ParallelLogic.getMaxRatioItem(stock, recipe, 100));
        } finally {
            RecipeUnitTestFixtures.restoreModuleManager(previous);
        }
    }

    @Test
    void midpointStaysInBoundsAtMaximumInt() {
        int min = Integer.MAX_VALUE - 8;
        int max = Integer.MAX_VALUE;

        assertArrayEquals(new int[] { 6, 9, 11 }, ParallelLogic.adjustMultiplier(true, 2, 6, 11));
        assertArrayEquals(new int[] { 6, 8, 10 }, ParallelLogic.adjustMultiplier(true, 2, 6, 10));
        assertArrayEquals(new int[] { min, Integer.MAX_VALUE - 4, max },
                ParallelLogic.adjustMultiplier(false, min, max, max));
        assertArrayEquals(new int[] { min, min, min },
                ParallelLogic.adjustMultiplier(false, min, min + 1, max));
    }

    @Test
    void reusableItemsAndFluidCompeteWithConsumableInputsForTheSameStock() {
        IModuleManager previous = RecipeUnitTestFixtures.initHeadless();
        try {
            GTRecipeItemInput iron = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT));
            GTRecipeItemInput catalyst = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 2));
            GTRecipeFluidInput water = new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 4));
            GTRecipeFluidInput reusableWater = new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 3));
            Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(Arrays.asList(catalyst.setNonConsumable(), iron),
                    Arrays.asList(reusableWater.setNonConsumable(), water), Collections.emptyList(),
                    Collections.emptyList());
            ItemStackHandler items = new ItemStackHandler(2);
            items.setStackInSlot(0, new ItemStack(Items.DIAMOND, 16));
            items.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 8));
            FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 20), 80);
            FluidTankList fluid = new FluidTankList(false, tank);

            assertEquals(4, ParallelLogic.getMaxRecipeMultiplier(recipe, items, fluid, 40));
            assertEquals(3, ParallelLogic.getMaxRecipeMultiplier(recipe, items, fluid, 3));
            assertEquals(8, items.getStackInSlot(1).getCount());
            assertEquals(20, tank.getFluidAmount());
        } finally {
            RecipeUnitTestFixtures.restoreModuleManager(previous);
        }
    }

    @Test
    void maximumIntIngredientCountIsAValidParallelCap() {
        IModuleManager previous = RecipeUnitTestFixtures.initHeadless();
        try {
            ItemStack iron = new ItemStack(Items.IRON_INGOT, Integer.MAX_VALUE);
            Recipe recipe = RecipeUnitTestFixtures.recipe(Collections.singletonList(new GTRecipeItemInput(iron, 1)),
                    20, 16, new RecipePropertyStorageImpl());
            ItemStackHandler items = new ItemStackHandler(1);
            items.setStackInSlot(0, iron);

            assertEquals(Integer.MAX_VALUE,
                    ParallelLogic.getMaxRecipeMultiplier(recipe, items, new FluidTankList(false), Integer.MAX_VALUE));
        } finally {
            RecipeUnitTestFixtures.restoreModuleManager(previous);
        }
    }

    @Test
    void fluidOnlyAndNoOutputRecipesCannotIncreaseInputParallelLimit() {
        IModuleManager previous = RecipeUnitTestFixtures.initHeadless();
        try {
            Recipe fluidOnly = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.emptyList(),
                    Collections.emptyList(), Collections.singletonList(new FluidStack(FluidRegistry.WATER, 2)));
            Recipe noOutputs = RecipeUnitTestFixtures.recipe(20, 16);
            ItemStackHandler items = new ItemStackHandler(1);
            FluidTank tank = new FluidTank(100);
            FluidTankList fluids = new FluidTankList(false, tank);

            assertEquals(4, ParallelLogic.limitByOutputMerging(fluidOnly, items, fluids, 4, false, false));
            assertEquals(4, ParallelLogic.limitByOutputMerging(noOutputs, items, fluids, 4, false, false));
            assertEquals(0, tank.getFluidAmount());
        } finally {
            RecipeUnitTestFixtures.restoreModuleManager(previous);
        }
    }

    @Test
    void outputSpaceIsSimulatedWithIndependentItemAndFluidVoiding() {
        IModuleManager previous = RecipeUnitTestFixtures.initHeadless();
        try {
            Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.emptyList(),
                    Collections.singletonList(new ItemStack(Items.IRON_INGOT, 4)),
                    Collections.singletonList(new FluidStack(FluidRegistry.WATER, 2)));
            ItemStackHandler items = new ItemStackHandler(1);
            items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 56));
            FluidTank tank = new FluidTank(10);
            FluidTankList fluids = new FluidTankList(false, tank);

            assertEquals(2, ParallelLogic.limitByOutputMerging(recipe, items, fluids, 10, false, false));
            assertEquals(5, ParallelLogic.limitByOutputMerging(recipe, items, fluids, 10, true, false));
            assertEquals(2, ParallelLogic.limitByOutputMerging(recipe, items, fluids, 10, false, true));
            assertEquals(10, ParallelLogic.limitByOutputMerging(recipe, items, fluids, 10, true, true));
            assertEquals(56, items.getStackInSlot(0).getCount());
            assertEquals(0, tank.getFluidAmount());
        } finally {
            RecipeUnitTestFixtures.restoreModuleManager(previous);
        }
    }

    @Property
    void parallelSearchFindsAnyMonotonicFeasibilityCutoff(
            @ForAll @IntRange(min = 0) int cutoff) {
        int min = 0;
        int max = Integer.MAX_VALUE;
        int current = max;
        int probes = 0;
        while (min != max && probes++ < 34) {
            int[] next = ParallelLogic.adjustMultiplier(current <= cutoff, min, current, max);
            min = next[0];
            current = next[1];
            max = next[2];
            assertTrue(min <= current && current <= max);
        }
        assertEquals(cutoff, current);
    }
}
