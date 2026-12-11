package gregtech.api.recipes.logic;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ParallelFluidAllocationBoundaryTest {

    private static IModuleManager previous;

    @BeforeAll
    static void init() {
        previous = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previous);
    }

    @Test
    void mergedDemandsAndMultipleStocksBoundTheExactParallelRatio() {
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Arrays.asList(
                new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 3)),
                new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 5)),
                new GTRecipeFluidInput(new FluidStack(FluidRegistry.LAVA, 2))),
                Collections.emptyList(), Collections.emptyList());
        FluidTank first = new FluidTank(new FluidStack(FluidRegistry.WATER, 7), 10);
        FluidTank second = new FluidTank(new FluidStack(FluidRegistry.WATER, 9), 10);
        FluidTank lava = new FluidTank(new FluidStack(FluidRegistry.LAVA, 100), 100);
        FluidTankList tanks = new FluidTankList(true, first, second, lava);

        assertEquals(2, ParallelLogic.getMaxRecipeMultiplier(recipe, new ItemStackHandler(0), tanks, 10));
        assertEquals(1, ParallelLogic.getMaxRecipeMultiplier(recipe, new ItemStackHandler(0), tanks, 1));
        assertEquals(7, first.getFluidAmount());
        assertEquals(9, second.getFluidAmount());
    }

    @Test
    void catalystOnlyRecipesRequireTheExactStockButDoNotSpendIt() {
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.singletonList(
                new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 10)).setNonConsumable()),
                Collections.emptyList(), Collections.emptyList());
        FluidTank water = new FluidTank(new FluidStack(FluidRegistry.WATER, 9), 20);
        FluidTankList tanks = new FluidTankList(false, water);
        ItemStackHandler items = new ItemStackHandler(0);

        assertEquals(0, ParallelLogic.getMaxRecipeMultiplier(recipe, items, tanks, 9));
        water.fill(new FluidStack(FluidRegistry.WATER, 1), true);
        assertEquals(9, ParallelLogic.getMaxRecipeMultiplier(recipe, items, tanks, 9));
        assertEquals(10, water.getFluidAmount());
    }
}
