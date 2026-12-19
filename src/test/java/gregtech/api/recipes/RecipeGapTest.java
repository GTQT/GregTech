package gregtech.api.recipes;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.ingredients.GTRecipeOreInput;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeGapTest {

    private static IModuleManager prevModules;
    private static Fluid fA;
    private static Fluid fB;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fA = RecipeUnitTestFixtures.testFluid("s1_rgap_fa");
        fB = RecipeUnitTestFixtures.testFluid("s1_rgap_fb");
        map = new RecipeMap<>("s1_recipe_gap_map", new SimpleRecipeBuilder(), r -> null, 2, 3, 2, 3);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @SuppressWarnings("deprecation")
    @Test
    void matchesNullEmptyAndResultItemStackingBranchesWork() {
        assertEquals(10000, Recipe.getMaxChancedValue());
        Recipe both = map.recipeBuilder().inputs(new ItemStack(Items.STICK, 2))
                .fluidInputs(new FluidStack(fA, 100)).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8).build().getResult();
        assertFalse(both.matches(false, new ItemStackHandler(1), new FluidTankList(false)));
        assertFalse(both.matches(false, (ItemStackHandler) null, new FluidTankList(false, new FluidTank(new FluidStack(fA, 100), 1000))));
        assertFalse(both.matches(false, new ItemStackHandler(0), new FluidTankList(false, new FluidTank(new FluidStack(fA, 100), 1000))));
        assertFalse(both.matches(false, new ItemStackHandler(1), new FluidTankList(false, new FluidTank(new FluidStack(fB, 100), 1000))));

        List<ChancedItemOutput> items = Arrays.asList(
                new ChancedItemOutput(new ItemStack(Items.STICK, 2), 10000, 0),
                new ChancedItemOutput(new ItemStack(Items.COAL, 1), 10000, 0),
                new ChancedItemOutput(new ItemStack(Items.STICK, 3), 10000, 0));
        Recipe merged = new Recipe(Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR, items),
                Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.singletonList(ItemStack.EMPTY), 10, 8, false,
                new RecipePropertyStorageImpl(), map.getPrimaryRecipeCategory());
        List<ItemStack> out = merged.getResultItemOutputs(0, 0, map);
        assertEquals(2, out.size());
        assertEquals(5, out.get(0).getCount());
        assertEquals(1, out.get(1).getCount());
    }

    @Test
    void equalityRejectsMismatchedInputsAndNull() {
        Recipe r1 = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.STICK))),
                Collections.singletonList(new GTRecipeFluidInput(fA, 100)),
                Collections.emptyList(), Collections.emptyList());
        Recipe rDiffIn = RecipeUnitTestFixtures.recipeWithStacks(
                Arrays.asList(new GTRecipeItemInput(new ItemStack(Items.STICK)),
                        new GTRecipeItemInput(new ItemStack(Items.COAL))),
                Collections.singletonList(new GTRecipeFluidInput(fA, 100)),
                Collections.emptyList(), Collections.emptyList());
        assertNotEquals(r1, rDiffIn);
        assertNotEquals(r1, null);
    }

    @Test
    void hasValidInputsForDisplayHandlesOreEmptyAndZeroAmountFluids() {
        OreDictionary.registerOre("s1RecipeGapOre", new ItemStack(Items.APPLE));
        Recipe oreValid = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeOreInput("s1RecipeGapOre")),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        assertTrue(oreValid.hasValidInputsForDisplay());

        Recipe oreEmpty = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeOreInput("s1RecipeGapMissingOre")),
                Collections.singletonList(new GTRecipeFluidInput(fA, 0)),
                Collections.emptyList(), Collections.emptyList());
        assertFalse(oreEmpty.hasValidInputsForDisplay());

        Recipe zeroItem = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(ItemStack.EMPTY)),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        assertFalse(zeroItem.hasValidInputsForDisplay());
    }
}
