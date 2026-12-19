package gregtech.api.recipes;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeMatchingAndConsumeTest {

    private static IModuleManager prevModules;
    private static Fluid fluid;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s1_recipe_match_fluid");
        map = new RecipeMap<>("s1_recipe_match_map", new SimpleRecipeBuilder(), r -> null, 3, 2, 2, 2);
    }

    @AfterEach
    void clean() {
        GTRecipeHandler.removeAllRecipes(map);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void matchesHandlersConsumesItemsAndFluidsAndHandlesNonConsumables() {
        Recipe recipe = map.recipeBuilder()
                .inputs(new ItemStack(Items.STICK, 2))
                .notConsumable(new ItemStack(Items.PAPER, 1))
                .fluidInputs(new FluidStack(fluid, 100))
                .outputs(new ItemStack(Items.COAL))
                .duration(20).EUt(8).build().getResult();

        ItemStackHandler items = new ItemStackHandler(2);
        items.setStackInSlot(0, new ItemStack(Items.STICK, 3));
        items.setStackInSlot(1, new ItemStack(Items.PAPER, 1));
        IMultipleTankHandler tanks = new FluidTankList(false, new FluidTank(new FluidStack(fluid, 150), 1000));

        assertTrue(recipe.matches(false, items, tanks));
        assertEquals(3, items.getStackInSlot(0).getCount());
        assertEquals(150, tanks.getTankAt(0).getFluidAmount());
        assertTrue(recipe.matches(true, items, tanks));
        assertEquals(1, items.getStackInSlot(0).getCount());
        assertEquals(1, items.getStackInSlot(1).getCount());
        assertEquals(50, tanks.getTankAt(0).getFluidAmount());
        assertFalse(recipe.matches(true, items, tanks));
    }

    @Test
    void matchesListConsumesAndRemovesZeroedFluidAndHandlesNulls() {
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.STICK, 2))),
                Collections.singletonList(new GTRecipeFluidInput(fluid, 100)),
                Collections.singletonList(new ItemStack(Items.COAL)),
                Collections.emptyList());

        List<ItemStack> itemList = Arrays.asList(ItemStack.EMPTY, new ItemStack(Items.STICK, 2));
        List<FluidStack> fluidList = Arrays.asList(null, new FluidStack(fluid, 100));
        assertTrue(recipe.matches(false, itemList, fluidList));
        assertTrue(recipe.matches(true, itemList, fluidList));
        assertEquals(0, itemList.get(1).getCount());
        assertNull(fluidList.get(1));
        assertFalse(recipe.matches(false, Collections.emptyList(), Collections.emptyList()));
        assertTrue(recipe.hasInputFluid(new FluidStack(fluid, 1)));
        assertFalse(recipe.hasInputFluid(null));
    }

    @Test
    void hasValidInputsForDisplayHandlesEmptyAndPopulatedRecipes() {
        Recipe empty = RecipeUnitTestFixtures.recipe(10, 4);
        assertFalse(empty.hasValidInputsForDisplay());

        Recipe withItems = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.APPLE))),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        assertTrue(withItems.hasValidInputsForDisplay());

        Recipe withFluids = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(),
                Collections.singletonList(new GTRecipeFluidInput(fluid, 10)),
                Collections.emptyList(), Collections.emptyList());
        assertTrue(withFluids.hasValidInputsForDisplay());
    }
}
