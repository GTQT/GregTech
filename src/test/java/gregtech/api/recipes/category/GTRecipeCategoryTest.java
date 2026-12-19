package gregtech.api.recipes.category;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTRecipeCategoryTest {

    private static IModuleManager previousModuleManager;
    private static RecipeMap<SimpleRecipeBuilder> mapA;
    private static RecipeMap<SimpleRecipeBuilder> mapB;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        mapA = new RecipeMap<>("s2_cat_map_a", new SimpleRecipeBuilder(), r -> null, 1, 1, 1, 1);
        mapB = new RecipeMap<>("s2_cat_map_b", new SimpleRecipeBuilder(), r -> null, 1, 1, 1, 1);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void createDeduplicatesByNameAndExposesUnmodifiableRegistry() {
        GTRecipeCategory first = GTRecipeCategory.create("mod_a", "s2_cat_unique_1", "key.one", mapA);
        GTRecipeCategory duplicate = GTRecipeCategory.create("mod_b", "s2_cat_unique_1", "key.two", mapB);

        assertSame(first, duplicate);
        assertSame(first, GTRecipeCategory.getByName("s2_cat_unique_1"));
        assertNull(GTRecipeCategory.getByName("s2_cat_missing_never_created"));
        assertTrue(GTRecipeCategory.getCategories().contains(first));
        assertThrows(UnsupportedOperationException.class,
                () -> GTRecipeCategory.getCategories().add(first));
    }

    @Test
    void gettersJeiSettingsEqualsHashCodeAndToString() {
        GTRecipeCategory catA = GTRecipeCategory.create("mod_a", "s2_cat_props_a", "key.a", mapA);
        GTRecipeCategory catB = GTRecipeCategory.create("mod_a", "s2_cat_props_b", "key.b", mapB);

        assertEquals("mod_a", catA.getModid());
        assertEquals("s2_cat_props_a", catA.getName());
        assertEquals("mod_a.s2_cat_props_a", catA.getUniqueID());
        assertEquals("key.a", catA.getTranslationKey());
        assertSame(mapA, catA.getRecipeMap());

        Object icon = new Object();
        assertNull(catA.getJEIIcon());
        assertSame(catA, catA.jeiIcon(icon));
        assertSame(icon, catA.getJEIIcon());
        assertFalse(catA.shouldSortToBackJEI());
        assertSame(catA, catA.jeiSortToBack(true));
        assertTrue(catA.shouldSortToBackJEI());

        assertEquals(catA, catA);
        assertEquals(catA.hashCode(), "mod_a.s2_cat_props_a".hashCode());
        assertNotEquals(catA, null);
        assertNotEquals(catA, "not_a_category");
        assertNotEquals(catA, catB);
        assertEquals("GTRecipeCategory{mod_a.s2_cat_props_a}", catA.toString());
    }

    @Test
    void categoryOverrideDefaults() {
        ICategoryOverride override = new ICategoryOverride() {};
        assertTrue(override.shouldOverride());
        assertTrue(override.shouldReplace());
        assertEquals(0, override.getJEIRecipeMapCategoryOverrides().length);
        assertEquals(0, override.getJEICategoryOverrides().length);
    }
}
