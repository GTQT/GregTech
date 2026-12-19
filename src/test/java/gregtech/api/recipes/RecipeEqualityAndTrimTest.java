package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.category.GTRecipeCategory;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeEqualityAndTrimTest {

    private static IModuleManager prevModules;
    private static Fluid fA;
    private static Fluid fB;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fA = RecipeUnitTestFixtures.testFluid("s1_eq_fa");
        fB = RecipeUnitTestFixtures.testFluid("s1_eq_fb");
        map = new RecipeMap<>("s1_eq_trim_map", new SimpleRecipeBuilder(), r -> null, 2, 4, 2, 4);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void equalsHashCodeAndFluidMultisetMatchOrderIndependently() {
        Recipe r1 = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(),
                Arrays.asList(new GTRecipeFluidInput(fA, 100), new GTRecipeFluidInput(fB, 50)),
                Collections.singletonList(new ItemStack(Items.STICK)), Collections.emptyList());
        Recipe r2 = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(),
                Arrays.asList(new GTRecipeFluidInput(fB, 50), new GTRecipeFluidInput(fA, 100)),
                Collections.singletonList(new ItemStack(Items.STICK)), Collections.emptyList());
        Recipe diffSize = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(), Collections.singletonList(new GTRecipeFluidInput(fA, 100)),
                Collections.singletonList(new ItemStack(Items.STICK)), Collections.emptyList());
        Recipe diffFluid = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(),
                Arrays.asList(new GTRecipeFluidInput(fA, 100), new GTRecipeFluidInput(fA, 50)),
                Collections.singletonList(new ItemStack(Items.STICK)), Collections.emptyList());

        assertEquals(r1, r1);
        assertEquals(r1, r2);
        assertNotEquals(r1, diffSize);
        assertNotEquals(r1, diffFluid);
        assertNotEquals(r1, "other");
        assertEquals(r1.hashCode(), r1.hashCode());
    }

    @Test
    void copyPreservesUnsetSpecialMufflerDustFlagAndExposesDustName() {
        GTRecipeCategory cat = map.getPrimaryRecipeCategory();
        Recipe plain = new Recipe(Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), 20, 8, false, new RecipePropertyStorageImpl(), cat);
        assertFalse(plain.isHasSpecialMufflerDust());
        assertFalse(plain.copy().isHasSpecialMufflerDust());

        Recipe custom = new Recipe(Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.singletonList(new ItemStack(Items.COAL)), 20, 8, false,
                new RecipePropertyStorageImpl(), cat);
        assertTrue(custom.isHasSpecialMufflerDust());
        assertTrue(custom.copy().isHasSpecialMufflerDust());
        assertEquals(new ItemStack(Items.COAL).getDisplayName(), custom.getMufflerDustName());
    }

    @Test
    void trimRecipeOutputsHandlesNegativeAndPositiveItemAndFluidLimits() {
        Recipe r = map.recipeBuilder()
                .inputs(new ItemStack(Items.STICK))
                .outputs(new ItemStack(Items.COAL), new ItemStack(Items.APPLE))
                .chancedOutput(new ItemStack(Items.PAPER), 5000, 0)
                .chancedOutput(new ItemStack(Items.BREAD), 5000, 0)
                .fluidOutputs(new FluidStack(fA, 100), new FluidStack(fB, 100))
                .chancedFluidOutput(new FluidStack(fA, 50), 5000, 0)
                .duration(20).EUt(8).build().getResult();

        assertEquals(3, r.getAllFluidOutputs().size());
        assertEquals(4, r.getItemAndChanceOutputs(-1).getLeft().size() + r.getItemAndChanceOutputs(-1).getRight().size());
        assertEquals(1, r.getItemAndChanceOutputs(1).getLeft().size());
        assertEquals(0, r.getItemAndChanceOutputs(1).getRight().size());
        assertEquals(1, r.getItemAndChanceOutputs(3).getRight().size());
        assertEquals(2, r.getFluidAndChanceOutputs(-1).getLeft().size());
        assertEquals(1, r.getFluidAndChanceOutputs(1).getLeft().size());
        assertEquals(0, r.getFluidAndChanceOutputs(1).getRight().size());
        assertEquals(1, r.getFluidAndChanceOutputs(3).getRight().size());

        Recipe trimmed = Recipe.trimRecipeOutputs(r, map, 3, 2);
        assertEquals(2, trimmed.getOutputs().size());
        assertEquals(1, trimmed.getChancedOutputs().getChancedEntries().size());
        assertEquals(2, trimmed.getFluidOutputs().size());
        assertEquals(0, trimmed.getChancedFluidOutputs().getChancedEntries().size());
    }
}
