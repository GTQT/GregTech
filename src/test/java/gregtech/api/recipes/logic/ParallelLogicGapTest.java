package gregtech.api.recipes.logic;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.metatileentity.IVoidable;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.GTRecipeHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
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
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

class ParallelLogicGapTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluidA;
    private static RecipeMap<SimpleRecipeBuilder> recipeMap;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluidA = RecipeUnitTestFixtures.testFluid("s2_parallel_gap_fluid_a");
        recipeMap = new RecipeMap<>("s2_parallel_gap_map", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
    }

    @AfterEach void cleanRecipes() { GTRecipeHandler.removeAllRecipes(recipeMap); }
    @AfterAll static void restore() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    private static Recipe zeroEUt(Recipe base) {
        return new Recipe(base.getInputs(), base.getOutputs(), base.getChancedOutputs(),
                base.getFluidInputs(), base.getFluidOutputs(), base.getChancedFluidOutputs(),
                base.getMufflerDustList(), 10, 0L, false, base.propertyStorage(), base.getRecipeCategory());
    }

    private static IVoidable voidable(boolean voidItems, boolean voidFluids) {
        IVoidable v = Mockito.mock(IVoidable.class);
        when(v.canVoidRecipeItemOutputs()).thenReturn(voidItems);
        when(v.canVoidRecipeFluidOutputs()).thenReturn(voidFluids);
        when(v.getItemOutputLimit()).thenReturn(Integer.MAX_VALUE);
        when(v.getFluidOutputLimit()).thenReturn(Integer.MAX_VALUE);
        return v;
    }

    @Test
    void emptyRecipeReturnsZeroMaxMultiplierAndInsufficientFluidReturnsZero() {
        Recipe empty = RecipeUnitTestFixtures.recipe(20, 16);
        assertEquals(0, ParallelLogic.getMaxRecipeMultiplier(
                empty, new ItemStackHandler(1), new FluidTankList(true), 8));

        Recipe needsFluid = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(),
                Collections.singletonList(new GTRecipeFluidInput(fluidA, 100)),
                Collections.emptyList(),
                Collections.emptyList());
        FluidTank tank = new FluidTank(new FluidStack(fluidA, 50), 1000);
        assertEquals(0, ParallelLogic.getMaxRecipeMultiplier(
                needsFluid, new ItemStackHandler(1), new FluidTankList(true, tank), 8));
    }

    @Test
    void limitByOutputMergingHandlesVoidCombinationsAndFullOutputs() {
        Recipe both = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.IRON_INGOT, 32)),
                Collections.singletonList(new FluidStack(fluidA, 500)));
        ItemStackHandler fullItems = new ItemStackHandler(1);
        fullItems.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 64));
        FluidTank fullTank = new FluidTank(new FluidStack(fluidA, 1000), 1000);

        assertEquals(4, ParallelLogic.limitByOutputMerging(
                both, fullItems, new FluidTankList(true, fullTank), 4, true, true));
        assertEquals(0, ParallelLogic.limitByOutputMerging(
                both, fullItems, new FluidTankList(true, fullTank), 4, false, true));
        assertEquals(0, ParallelLogic.limitByOutputMerging(
                both, fullItems, new FluidTankList(true, fullTank), 4, true, false));
        FluidTank spaceTank = new FluidTank(1500);
        assertEquals(3, ParallelLogic.limitByOutputMerging(
                both, fullItems, new FluidTankList(true, spaceTank), 4, true, false));
    }

    @Test
    void appendFluidRecipesHandlesZeroLimitEmptyTanksAndNullIterator() {
        FluidTankList emptyTanks = new FluidTankList(true, new FluidTank(1000));
        IVoidable v = voidable(false, false);
        assertNull(ParallelLogic.appendFluidRecipes(recipeMap, emptyTanks, emptyTanks, 0, 128, v));
        assertNull(ParallelLogic.appendFluidRecipes(recipeMap, emptyTanks, emptyTanks, 4, 128, v));

        RecipeMap<?> mockMap = Mockito.mock(RecipeMap.class);
        FluidTankList filled = new FluidTankList(true, new FluidTank(new FluidStack(fluidA, 500), 1000));
        when(mockMap.findRecipeIterator(Mockito.anyList(), Mockito.anyList(), Mockito.any())).thenReturn(null);
        assertNull(ParallelLogic.appendFluidRecipes(mockMap, filled, emptyTanks, 4, 128, v));
    }

    @Test
    void appendFluidRecipesFiltersItemRecipesAndHandlesZeroEUt() {
        recipeMap.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT))
                .fluidInputs(new FluidStack(fluidA, 100))
                .fluidOutputs(new FluidStack(fluidA, 100)).duration(10).EUt(8).buildAndRegister();
        recipeMap.compileRecipe(zeroEUt(RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(), Collections.singletonList(new GTRecipeFluidInput(fluidA, 100)),
                Collections.emptyList(), Collections.singletonList(new FluidStack(fluidA, 100)))));

        FluidTankList in = new FluidTankList(true, new FluidTank(new FluidStack(fluidA, 350), 1000));
        FluidTankList out = new FluidTankList(true, new FluidTank(1000));
        SimpleRecipeBuilder built = (SimpleRecipeBuilder) ParallelLogic.appendFluidRecipes(
                recipeMap, in, out, 4, 128, voidable(false, false));

        assertNotNull(built);
        assertEquals(3, built.getParallel());
    }

    @Test
    void appendItemRecipesSkipsEmptyAndUnmatchedSlotsAndHonorsVoidItems() {
        recipeMap.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT, 1))
                .outputs(new ItemStack(Items.GOLD_INGOT, 32)).duration(10).EUt(8).buildAndRegister();

        ItemStackHandler in = new ItemStackHandler(3);
        in.setStackInSlot(0, ItemStack.EMPTY);
        in.setStackInSlot(1, new ItemStack(Items.STICK, 4));
        in.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 5));
        ItemStackHandler fullOut = new ItemStackHandler(1);
        fullOut.setStackInSlot(0, new ItemStack(Items.DIAMOND, 64));
        SimpleRecipeBuilder built = (SimpleRecipeBuilder) ParallelLogic.appendItemRecipes(
                recipeMap, in, fullOut, 4, 128, voidable(true, false));
        assertNotNull(built);
        assertEquals(4, built.getParallel());
    }

    @Test
    void appendParallelRecipesHandlesMixedInputsZeroEUtAndVoidFlags() {
        recipeMap.compileRecipe(zeroEUt(RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT), 1)),
                Collections.emptyList(), Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 32)),
                Collections.emptyList())));
        recipeMap.recipeBuilder().inputs(new ItemStack(Items.COAL, 1))
                .fluidInputs(new FluidStack(fluidA, 100))
                .outputs(new ItemStack(Items.DIAMOND, 1)).duration(10).EUt(16).buildAndRegister();

        ItemStackHandler in = new ItemStackHandler(4);
        in.setStackInSlot(0, ItemStack.EMPTY);
        in.setStackInSlot(1, new ItemStack(Items.STICK, 2));
        in.setStackInSlot(2, new ItemStack(Items.COAL, 2));
        in.setStackInSlot(3, new ItemStack(Items.IRON_INGOT, 5));
        FluidTankList emptyFluids = new FluidTankList(true, new FluidTank(1000));
        ItemStackHandler fullOut = new ItemStackHandler(1);
        fullOut.setStackInSlot(0, new ItemStack(Items.EMERALD, 64));

        SimpleRecipeBuilder built = (SimpleRecipeBuilder) ParallelLogic.appendParallelRecipes(
                recipeMap, in, emptyFluids, fullOut, emptyFluids, 3, 64, voidable(true, true));
        assertNotNull(built);
        assertEquals(3, built.getParallel());
        assertEquals(0L, built.getEUt());
    }

    @Test
    void doParallelRecipesHandlesZeroEUtAndOutputLimit() {
        Recipe realZero = zeroEUt(RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT), 1)),
                Collections.emptyList(), Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 1)),
                Collections.emptyList()));
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        ItemStackHandler fullOut = new ItemStackHandler(1);
        fullOut.setStackInSlot(0, new ItemStack(Items.DIAMOND, 64));
        FluidTankList emptyFluids = new FluidTankList(true);
        SimpleRecipeBuilder none = (SimpleRecipeBuilder) ParallelLogic.doParallelRecipes(
                realZero, recipeMap, in, emptyFluids, fullOut, emptyFluids, 5, 128, voidable(false, false));
        assertNotNull(none);
        assertEquals(0, none.getParallel());
        SimpleRecipeBuilder voided = (SimpleRecipeBuilder) ParallelLogic.doParallelRecipes(
                realZero, recipeMap, in, emptyFluids, fullOut, emptyFluids, 5, 128, voidable(true, false));
        assertNotNull(voided);
        assertEquals(5, voided.getParallel());
    }
}
