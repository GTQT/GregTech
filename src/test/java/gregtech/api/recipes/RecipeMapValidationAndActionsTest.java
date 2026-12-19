package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.category.GTRecipeCategory;
import gregtech.api.recipes.ui.RecipeMapUI;
import gregtech.api.util.EnumValidationResult;
import gregtech.api.util.ValidationResult;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeMapValidationAndActionsTest {

    private static IModuleManager prevModules;
    private static Fluid fluid;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s1_rm_val_fluid");
        map = new RecipeMap<>("s1_rm_validation_map", new SimpleRecipeBuilder(),
                m -> new RecipeMapUI<>(m, true, true, true, true), 1, 1, 1, 1);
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
    void postValidateRejectsEmptyExceedingAndNonPositiveEUtRecipes() {
        Recipe noIn = RecipeUnitTestFixtures.recipeWithStacks(
                java.util.Collections.emptyList(), java.util.Collections.emptyList(),
                java.util.Collections.singletonList(new ItemStack(Items.STICK)), java.util.Collections.emptyList());
        assertEquals(EnumValidationResult.INVALID, map.postValidateRecipe(ValidationResult.newResult(EnumValidationResult.VALID, noIn)).getType());

        Recipe noOut = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).duration(10).EUt(8).build().getResult();
        assertEquals(EnumValidationResult.INVALID, map.postValidateRecipe(ValidationResult.newResult(EnumValidationResult.VALID, noOut)).getType());

        RecipeMap<SimpleRecipeBuilder> emptyOk = new RecipeMap<>("s1_rm_empty_ok", new SimpleRecipeBuilder(), r -> null, 1, 1, 0, 0);
        emptyOk.allowEmptyOutput();
        assertEquals(EnumValidationResult.VALID, emptyOk.postValidateRecipe(ValidationResult.newResult(EnumValidationResult.VALID, noOut)).getType());

        Recipe twoIn = map.recipeBuilder().inputs(new ItemStack(Items.STICK), new ItemStack(Items.COAL))
                .outputs(new ItemStack(Items.APPLE)).duration(10).EUt(8).build().getResult();
        assertEquals(EnumValidationResult.INVALID, map.postValidateRecipe(ValidationResult.newResult(EnumValidationResult.VALID, twoIn)).getType());
        assertEquals(EnumValidationResult.INVALID, map.postValidateRecipe(ValidationResult.newResult(EnumValidationResult.SKIP, twoIn)).getType());
        Recipe valid1 = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8).build().getResult();
        assertEquals(EnumValidationResult.SKIP, map.postValidateRecipe(ValidationResult.newResult(EnumValidationResult.SKIP, valid1)).getType());
        assertFalse(map.addRecipe(ValidationResult.newResult(EnumValidationResult.SKIP, noIn)));
        assertFalse(map.addRecipe(ValidationResult.newResult(EnumValidationResult.INVALID, noIn)));
        assertTrue(RecipeMap.isFoundInvalidRecipe());
    }

    @Test
    void buildActionsRegistryEqualityAndCategoryLookupWork() {
        ResourceLocation actionId = new ResourceLocation("gt_test", "act1");
        map.onRecipeBuild(actionId, builder -> {});
        assertThrows(IllegalArgumentException.class, () -> map.onRecipeBuild(actionId, b -> {}));
        map.removeBuildAction(actionId);
        map.onRecipeBuild(actionId, b -> {});
        map.removeBuildAction(actionId);

        assertSame(map, RecipeMap.getByName("s1_rm_validation_map"));
        assertTrue(RecipeMap.getRecipeMaps().contains(map));
        assertEquals(map, map);
        assertNotEquals(map, "other");
        assertEquals(map.hashCode(), map.hashCode());

        Recipe r = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).fluidInputs(new FluidStack(fluid, 100))
                .outputs(new ItemStack(Items.COAL)).duration(10).EUt(8).build().getResult();
        assertTrue(map.addRecipe(ValidationResult.newResult(EnumValidationResult.VALID, r)));
        assertTrue(map.ownsRecipe(r));
        assertEquals(1, map.getRecipesByCategory().get(map.getPrimaryRecipeCategory()).size());
        assertEquals(1, map.getRecipeList().size());
        GTRecipeCategory otherCat = GTRecipeCategory.create("gt_test", "s1_other_cat", "t", map);
        assertEquals(otherCat, otherCat);
    }

    @Test
    void setMaxLimitsAndMismatchedUiAreHandled() {
        RecipeMap<SimpleRecipeBuilder> fixed = new RecipeMap<>("s1_rm_fixed_ui", new SimpleRecipeBuilder(),
                m -> new RecipeMapUI<>(m, false, false, false, false), 1, 1, 1, 1);
        fixed.setMaxInputs(3);
        fixed.setExtraInputs(2);
        fixed.setMaxOutputs(4);
        fixed.setMaxFluidInputs(2);
        fixed.setMaxFluidOutputs(3);
        assertEquals(3, fixed.getMaxInputs());
        assertEquals(2, fixed.getExtraInput());
        assertEquals(4, fixed.getMaxOutputs());
        assertEquals(2, fixed.getMaxFluidInputs());
        assertEquals(3, fixed.getMaxFluidOutputs());
        RecipeMap<SimpleRecipeBuilder> other = new RecipeMap<>("s1_rm_other_ui", new SimpleRecipeBuilder(),
                m -> new RecipeMapUI<>(m, true, true, true, true), 1, 1, 1, 1);
        other.setMaxInputs(2);
        other.setExtraInputs(1);
        other.setMaxOutputs(2);
        other.setMaxFluidInputs(2);
        other.setMaxFluidOutputs(2);
        assertEquals(2, other.getMaxInputs());
        assertThrows(IllegalArgumentException.class, () -> fixed.setRecipeMapUI(other.getRecipeMapUI()));
    }
}
