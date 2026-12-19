package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeIteratorEdgeTest {

    private static IModuleManager prevModules;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        map = new RecipeMap<>("s1_iter_edge_map", new SimpleRecipeBuilder(), r -> null, 2, 1, 0, 0);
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
    void nullIngredientsYieldNothingAndEmptyNextReturnsNull() {
        RecipeIterator iter = new RecipeIterator(map, null, r -> true);
        assertFalse(iter.hasNext());
        assertNull(iter.next());
    }

    @Test
    void excludeCachedNextPreventsYieldingExcludedRecipeAndResetModesWork() {
        ItemStack stick = new ItemStack(Items.STICK);
        Recipe r = map.recipeBuilder().inputs(stick).outputs(new ItemStack(Items.COAL))
                .duration(20).EUt(8).build().getResult();
        assertTrue(map.compileRecipe(r));

        RecipeIterator iter = map.findRecipeIterator(
                Collections.singletonList(stick), Collections.emptyList(), x -> true);
        assertNotNull(iter);
        assertTrue(iter.hasNext());
        assertTrue(iter.hasNext());
        iter.exclude(r);
        assertFalse(iter.hasNext());
        assertNull(iter.next());

        iter.reset(false);
        assertFalse(iter.hasNext());
        iter.reset(true);
        assertTrue(iter.hasNext());
        assertSame(r, iter.next());
        assertFalse(iter.hasNext());
    }
}
