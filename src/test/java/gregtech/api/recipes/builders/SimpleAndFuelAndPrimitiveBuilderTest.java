package gregtech.api.recipes.builders;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.properties.impl.PrimitiveProperty;
import gregtech.api.util.EnumValidationResult;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpleAndFuelAndPrimitiveBuilderTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void simpleRecipeBuilderSupportsAllConstructorsAndCopiesIndependently() {
        RecipeMap<SimpleRecipeBuilder> map = new RecipeMap<>(
                "s3_bld_simple", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        SimpleRecipeBuilder b = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).duration(15).EUt(8);
        SimpleRecipeBuilder copy = b.copy();
        copy.duration(30);
        assertNotSame(b, copy);
        assertEquals(15, b.getDuration());
        assertEquals(30, copy.getDuration());

        Recipe r = b.build().getResult();
        SimpleRecipeBuilder fromRecipe = new SimpleRecipeBuilder(r, map);
        assertEquals(15, fromRecipe.getDuration());
        assertEquals(8L, fromRecipe.getEUt());
        assertEquals(1, fromRecipe.getInputs().size());
    }

    @Test
    void fuelRecipeBuilderSupportsAllConstructorsAndCopiesIndependently() {
        RecipeMap<FuelRecipeBuilder> map = new RecipeMap<>(
                "s3_bld_fuel", new FuelRecipeBuilder(), r -> null, 2, 2, 2, 2);
        FuelRecipeBuilder b = map.recipeBuilder().inputs(new ItemStack(Items.COAL)).duration(40).EUt(32);
        FuelRecipeBuilder copy = b.copy();
        copy.EUt(64);
        assertNotSame(b, copy);
        assertEquals(32L, b.getEUt());
        assertEquals(64L, copy.getEUt());

        FuelRecipeBuilder fromRecipe = new FuelRecipeBuilder(b.build().getResult(), map);
        assertEquals(40, fromRecipe.getDuration());
        assertEquals(32L, fromRecipe.getEUt());
    }

    @Test
    void primitiveRecipeBuilderForcesEUtOneAndSetsPrimitiveProperty() {
        RecipeMap<PrimitiveRecipeBuilder> map = new RecipeMap<>(
                "s3_bld_prim", new PrimitiveRecipeBuilder(), r -> null, 2, 2, 2, 2);
        PrimitiveRecipeBuilder b = map.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT)).duration(100).EUt(500);
        PrimitiveRecipeBuilder copy = b.copy();
        assertNotSame(b, copy);
        assertEquals(500L, copy.getEUt());

        var result = b.build();
        assertEquals(EnumValidationResult.VALID, result.getType());
        assertEquals(1L, result.getResult().getEUt());
        assertTrue(result.getResult().getProperty(PrimitiveProperty.getInstance(), false));

        PrimitiveRecipeBuilder fromRecipe = new PrimitiveRecipeBuilder(result.getResult(), map);
        assertEquals(1L, fromRecipe.getEUt());
        assertEquals(100, fromRecipe.getDuration());
    }
}
