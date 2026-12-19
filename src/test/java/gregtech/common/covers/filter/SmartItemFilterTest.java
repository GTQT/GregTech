package gregtech.common.covers.filter;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmartItemFilterTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void unmatchedItemReturnsZeroAndCachesMiss() {
        Item missing = new Item();
        SmartItemFilter filter = new SmartItemFilter(new ItemStack(Items.PAPER));
        ItemStack stack = new ItemStack(missing, 1);

        assertEquals(SmartItemFilter.SmartFilteringMode.ELECTROLYZER, filter.getFilteringMode());
        assertEquals(IFilter.FilterType.ITEM, filter.getType());
        assertTrue(filter.showGlobalTransferLimitSlider());
        assertEquals(0, filter.getTransferLimit(stack, 64));
        assertEquals(0, filter.getTransferLimit(stack, 64));
        assertFalse(filter.testItem(stack));
        assertFalse(filter.matchItem(stack).isMatched());

        filter.setBlacklistFilter(true);
        assertTrue(filter.matchItem(stack).isMatched());
        assertTrue(filter.test(stack));
    }

    @Test
    void matchedRecipeReturnsInputAmountAndCachesResult() {
        Item ingredient = new Item();
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(ingredient, 3))),
                Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.IRON_INGOT)),
                Collections.emptyList());
        assertTrue(RecipeMaps.ELECTROLYZER_RECIPES.compileRecipe(recipe));
        try {
            SmartItemFilter filter = new SmartItemFilter(new ItemStack(Items.PAPER));
            ItemStack stack = new ItemStack(ingredient, 1);

            assertEquals(3, filter.getTransferLimit(stack, 64));
            assertEquals(3, filter.getTransferLimit(stack, 64));
            assertTrue(filter.testItem(stack));
            MatchResult hit = filter.matchItem(stack);
            assertTrue(hit.isMatched());
            assertEquals(3, hit.getItemStack().getCount());
            assertEquals(SmartItemFilter.SmartFilteringMode.ELECTROLYZER.ordinal(), hit.getFilterIndex());

            filter.setBlacklistFilter(true);
            assertFalse(filter.matchItem(stack).isMatched());
        } finally {
            RecipeMaps.ELECTROLYZER_RECIPES.removeRecipe(recipe);
        }
    }

    @Test
    void extractTransferLimitHandlesNullEmptyInputsAndValidRecipe() {
        Recipe emptyInputs = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.COAL)),
                Collections.emptyList());
        Recipe withFive = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.GOLD_INGOT, 5))),
                Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.COAL)),
                Collections.emptyList());

        assertEquals(0, SmartItemFilter.extractTransferLimit(null));
        assertEquals(0, SmartItemFilter.extractTransferLimit(emptyInputs));
        assertEquals(5, SmartItemFilter.extractTransferLimit(withFive));
    }
}
