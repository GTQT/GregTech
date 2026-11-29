package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.map.AbstractMapIngredient;
import gregtech.testutil.RecipeUnitTestFixtures;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

class RecipeIteratorIdentityTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void excludeUsesReferenceIdentityNotValueEquality() {
        Recipe r1 = RecipeUnitTestFixtures.recipe(20, 30);
        Recipe r2 = RecipeUnitTestFixtures.recipe(20, 30);
        assertEquals(r1, r2);

        RecipeMap<?> map = Mockito.mock(RecipeMap.class);
        List<List<AbstractMapIngredient>> dummyIngs = Collections.singletonList(Collections.emptyList());
        when(map.recurseIngredientTreeFindRecipe(any(), any(), any(), anyInt(), anyInt(), anyLong()))
                .thenAnswer(inv -> {
                    @SuppressWarnings("unchecked")
                    Predicate<Recipe> pred = inv.getArgument(2);
                    if (pred.test(r1)) return r1;
                    if (pred.test(r2)) return r2;
                    return null;
                });

        RecipeIterator iter = new RecipeIterator(map, dummyIngs, r -> true);
        iter.exclude(r1);
        assertTrue(iter.hasNext());
        assertSame(r2, iter.next());
        assertFalse(iter.hasNext());

        iter.reset(false);
        assertSame(r2, iter.next());

        iter.reset(true);
        assertSame(r1, iter.next());
    }
}
