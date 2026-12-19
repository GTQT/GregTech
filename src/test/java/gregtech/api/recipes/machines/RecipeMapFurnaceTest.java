package gregtech.api.recipes.machines;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.GTRecipeHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeIterator;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeMapFurnaceTest {

    private static IModuleManager prevModules;
    private static Map<Item, ItemStack> table;
    private static RecipeMapFurnace map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        table = new HashMap<>();
        map = new RecipeMapFurnace("s1_furnace_map", new SimpleRecipeBuilder(), r -> null,
                stack -> table.getOrDefault(stack.getItem(), ItemStack.EMPTY));
    }

    @AfterEach
    void clean() {
        table.clear();
        GTRecipeHandler.removeAllRecipes(map);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void gtRecipeTakesPrecedenceOverVanillaFallback() {
        table.put(Items.STICK, new ItemStack(Items.COAL));
        table.put(Items.APPLE, new ItemStack(Items.BREAD));
        Recipe gt = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.PAPER))
                .duration(10).EUt(8).build().getResult();
        map.compileRecipe(gt);

        assertSame(gt, map.findRecipe(16, Collections.singletonList(new ItemStack(Items.STICK)),
                Collections.emptyList(), false));
        assertNull(map.findRecipe(16, Collections.emptyList(), Collections.emptyList(), false));

        Recipe fallback = map.findRecipe(16, Arrays.asList(ItemStack.EMPTY, new ItemStack(Items.APPLE)),
                Collections.emptyList(), false);
        assertNotNull(fallback);
        assertEquals(Items.BREAD, fallback.getOutputs().get(0).getItem());
        assertEquals(RecipeMapFurnace.RECIPE_DURATION, fallback.getDuration());
        assertEquals(RecipeMapFurnace.RECIPE_EUT, fallback.getEUt());
    }

    @Test
    void findSkipsRejectedFirstSmeltableItemAndLowVoltageFallbackStillRuns() {
        table.put(Items.STICK, new ItemStack(Items.COAL));
        table.put(Items.APPLE, new ItemStack(Items.BREAD));
        Recipe second = map.find(Arrays.asList(ItemStack.EMPTY, new ItemStack(Items.STICK), new ItemStack(Items.APPLE)),
                Collections.emptyList(), r -> r.getOutputs().get(0).getItem() == Items.BREAD);
        assertNotNull(second);
        assertEquals(Items.BREAD, second.getOutputs().get(0).getItem());
        assertNull(map.find(Collections.emptyList(), Collections.emptyList(), r -> true));
        assertNull(map.find(Collections.singletonList(new ItemStack(Items.IRON_INGOT)), Collections.emptyList(), r -> true));

        Recipe lowVolt = map.findRecipe(2, Arrays.asList(ItemStack.EMPTY, new ItemStack(Items.IRON_INGOT),
                new ItemStack(Items.APPLE)), Collections.emptyList(), false);
        assertNotNull(lowVolt);
        assertEquals(Items.BREAD, lowVolt.getOutputs().get(0).getItem());
    }

    @Test
    void fallbackIteratorYieldsGtThenVanillaAndRespectsExcludeAndReset() {
        table.put(Items.APPLE, new ItemStack(Items.BREAD));
        table.put(Items.PAPER, new ItemStack(Items.SUGAR));
        Recipe gt = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8).build().getResult();
        map.compileRecipe(gt);
        RecipeIterator iter = map.findRecipeIterator(
                Arrays.asList(ItemStack.EMPTY, new ItemStack(Items.STICK), new ItemStack(Items.APPLE),
                        new ItemStack(Items.PAPER)), Collections.emptyList(), r -> true);
        assertNotNull(iter);
        assertTrue(iter.hasNext());
        assertSame(gt, iter.next());
        assertTrue(iter.hasNext() && iter.hasNext());
        Recipe v1 = iter.next();
        assertEquals(Items.BREAD, v1.getOutputs().get(0).getItem());
        assertEquals(Items.SUGAR, iter.next().getOutputs().get(0).getItem());
        assertFalse(iter.hasNext());
        assertNull(iter.next());
        iter.exclude(v1);
        iter.reset(false);
        assertSame(gt, iter.next());
        assertEquals(Items.SUGAR, iter.next().getOutputs().get(0).getItem());
        assertFalse(iter.hasNext());
        iter.reset(true);
        assertSame(gt, iter.next());
        assertEquals(Items.BREAD, iter.next().getOutputs().get(0).getItem());
    }

    @Test
    void fallbackIteratorDelegatesExcludeToBaseAndClearsCachedVanillaRecipe() {
        table.put(Items.APPLE, new ItemStack(Items.BREAD));
        table.put(Items.PAPER, new ItemStack(Items.SUGAR));
        Recipe gt = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8).build().getResult();
        map.compileRecipe(gt);
        RecipeIterator withBase = map.findRecipeIterator(
                Arrays.asList(new ItemStack(Items.STICK), new ItemStack(Items.APPLE)),
                Collections.emptyList(), r -> true);
        assertTrue(withBase.hasNext());
        withBase.exclude(gt);
        assertEquals(Items.BREAD, withBase.next().getOutputs().get(0).getItem());

        GTRecipeHandler.removeAllRecipes(map);
        RecipeIterator vanillaOnly = map.findRecipeIterator(
                Arrays.asList(new ItemStack(Items.APPLE), new ItemStack(Items.PAPER)),
                Collections.emptyList(), r -> true);
        assertTrue(vanillaOnly.hasNext());
        Recipe v1 = map.findRecipe(16, Collections.singletonList(new ItemStack(Items.APPLE)), Collections.emptyList(), false);
        vanillaOnly.exclude(v1);
        assertTrue(vanillaOnly.hasNext());
        assertEquals(Items.SUGAR, vanillaOnly.next().getOutputs().get(0).getItem());
        vanillaOnly.reset(false);
        assertEquals(Items.SUGAR, vanillaOnly.next().getOutputs().get(0).getItem());
        vanillaOnly.reset(true);
        assertEquals(Items.BREAD, vanillaOnly.next().getOutputs().get(0).getItem());
    }

    @Test
    void fallbackIteratorHasNextReturnsTrueForGtOnlyIterator() {
        Recipe gt = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8).build().getResult();
        map.compileRecipe(gt);
        RecipeIterator gtOnly = map.findRecipeIterator(
                Collections.singletonList(new ItemStack(Items.STICK)), Collections.emptyList(), r -> true);
        assertNotNull(gtOnly);
        assertTrue(gtOnly.hasNext());
        assertSame(gt, gtOnly.next());
        assertFalse(gtOnly.hasNext());
    }
}
