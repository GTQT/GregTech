package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.recipes.logic.RecipeSlot;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static gregtech.api.capability.impl.NoEnergyMultiblockRecipeLogic.VIRTUAL_POWER_BUDGET;
import static gregtech.api.capability.impl.NoEnergyMultiblockRecipeLogic.recipeVoltageLimit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class NoEnergyMultiblockRecipeLogicTest {

    private static Recipe recipe(Item item, long eut) {
        return RecipeUnitTestFixtures.recipe(Collections.singletonList(new GTRecipeItemInput(new ItemStack(item))),
                20, eut, new RecipePropertyStorageImpl());
    }

    @Test
    void virtualBudgetAllowsTwoParallelOperationsInOneSlot() {
        CrossRecipeParallelScheduler scheduler = new CrossRecipeParallelScheduler(2);
        scheduler.setTotalPowerBudget(VIRTUAL_POWER_BUDGET);
        Recipe recipe = recipe(Items.STICK, GTValues.V[GTValues.ULV]);
        assertTrue(scheduler.canAcceptMoreRecipes());
        assertTrue(scheduler.getRemainingPowerBudget() >= 2 * recipe.getEUt());
        RecipeSlot slot = scheduler.acquireSlot();
        assertNotNull(slot);
        slot.startRecipe(recipe, recipe.getDuration(), 2 * recipe.getEUt(),
                Collections.emptyList(), Collections.emptyList(), 2);
        scheduler.tickSlots(new ItemStackHandler(1), new FluidTankList(false), (eu, simulate) -> true, false, false);
        assertEquals(2, scheduler.getRunningParallelCount());
        assertEquals(2, slot.getProgressTime());
        assertFalse(scheduler.canAcceptMoreRecipes());
    }

    @Test
    void aggregateBudgetDoesNotRaiseTheVoltageOfIndividualRecipes() {
        RecipeMap<?> map = RecipeMaps.SAWMILL_RECIPES;
        long ulv = GTValues.V[GTValues.ULV];
        ItemStackHandler inputs = new ItemStackHandler(2);
        inputs.setStackInSlot(0, new ItemStack(Items.APPLE));
        inputs.setStackInSlot(1, new ItemStack(Items.STICK));
        FluidTankList fluids = new FluidTankList(false);
        Recipe high = recipe(Items.APPLE, ulv + 1);
        Recipe low = recipe(Items.STICK, ulv);
        try {
            assertTrue(map.compileRecipe(high));
            assertTrue(map.compileRecipe(low));
            assertSame(high, map.findRecipe(recipeVoltageLimit(VIRTUAL_POWER_BUDGET, GTValues.V[GTValues.LV]),
                    inputs, fluids));
            assertSame(low, map.findRecipe(recipeVoltageLimit(VIRTUAL_POWER_BUDGET, ulv), inputs, fluids));
            assertNull(map.findRecipe(recipeVoltageLimit(ulv - 1, ulv), inputs, fluids));
        } finally {
            map.removeRecipe(high);
            map.removeRecipe(low);
        }
    }
}
