package gregtech.api.recipes.logic;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.metatileentity.IVoidable;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.api.util.OverlayedFluidHandler;
import gregtech.api.util.OverlayedItemHandler;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

class ParallelLogicMoreMutationTest {

    private static IModuleManager previous;
    private static RecipeMap<SimpleRecipeBuilder> recipeMap;
    private static Fluid extraFluid;

    @BeforeAll
    static void init() {
        previous = RecipeUnitTestFixtures.initHeadless();
        extraFluid = RecipeUnitTestFixtures.testFluid("parallel_logic_more_mut_fluid");
        recipeMap = new RecipeMap<>("parallel_logic_more_mut_test", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
    }

    @AfterAll
    static void restore() { clearRecipes(); RecipeUnitTestFixtures.restoreModuleManager(previous); }

    @BeforeEach
    void resetMap() { clearRecipes(); }

    private static void clearRecipes() {
        for (Recipe r : new ArrayList<>(recipeMap.getRecipeList())) recipeMap.removeRecipe(r);
    }

    private static IVoidable mockVoidable() {
        IVoidable v = Mockito.mock(IVoidable.class);
        when(v.getItemOutputLimit()).thenReturn(-1);
        when(v.getFluidOutputLimit()).thenReturn(-1);
        return v;
    }

    private static Recipe fluidRecipe(GTRecipeInput in, FluidStack out, long eut) {
        return new Recipe(Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.singletonList(in), Collections.singletonList(out), ChancedOutputList.empty(),
                Collections.singletonList(ItemStack.EMPTY), 20, eut, false,
                new RecipePropertyStorageImpl(), RecipeUnitTestFixtures.recipe(20, eut).getRecipeCategory());
    }

    @Test
    void appendFluidRecipesDeductsMultiTankAndLeavesPartialTank() {
        recipeMap.compileRecipe(fluidRecipe(new GTRecipeFluidInput(FluidRegistry.WATER, 10), new FluidStack(extraFluid, 10), 16));
        recipeMap.compileRecipe(fluidRecipe(
                new GTRecipeFluidInput(FluidRegistry.WATER, 10).setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.ANY),
                new FluidStack(FluidRegistry.LAVA, 10), 16));
        FluidTankList twoTanks = new FluidTankList(true,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 10), 100),
                new FluidTank(new FluidStack(FluidRegistry.WATER, 10), 100),
                new FluidTank(new FluidStack(FluidRegistry.LAVA, 10), 100));
        RecipeBuilder<?> b = ParallelLogic.appendFluidRecipes(
                recipeMap, twoTanks, new FluidTankList(false, new FluidTank(500)), 3, 64, mockVoidable());
        assertNotNull(b);
        assertEquals(32, b.getEUt());
        clearRecipes();
        recipeMap.compileRecipe(fluidRecipe(new GTRecipeFluidInput(FluidRegistry.WATER, 10), new FluidStack(extraFluid, 10), 20));
        recipeMap.compileRecipe(fluidRecipe(
                new GTRecipeFluidInput(FluidRegistry.WATER, 5).setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.ANY),
                new FluidStack(FluidRegistry.LAVA, 5), 16));
        FluidTankList partial = new FluidTankList(true, new FluidTank(new FluidStack(FluidRegistry.WATER, 15), 100));
        RecipeBuilder<?> p = ParallelLogic.appendFluidRecipes(
                recipeMap, partial, new FluidTankList(false, new FluidTank(500), new FluidTank(500)), 2, 64, mockVoidable());
        assertNotNull(p);
        assertEquals(36, p.getEUt());
    }

    @Test
    void appendFluidRecipesEnforcesVoltageDivisionAndZeroEu() {
        recipeMap.compileRecipe(fluidRecipe(new GTRecipeFluidInput(FluidRegistry.WATER, 10), new FluidStack(extraFluid, 10), 20));
        FluidTankList big = new FluidTankList(false, new FluidTank(new FluidStack(FluidRegistry.WATER, 50), 100));
        RecipeBuilder<?> capped = ParallelLogic.appendFluidRecipes(
                recipeMap, big, new FluidTankList(false, new FluidTank(500)), 5, 50, mockVoidable());
        assertNotNull(capped);
        assertEquals(40, capped.getEUt());
        clearRecipes();
        recipeMap.compileRecipe(fluidRecipe(new GTRecipeFluidInput(FluidRegistry.WATER, 10), new FluidStack(extraFluid, 10), 0));
        RecipeBuilder<?> zeroEu = ParallelLogic.appendFluidRecipes(
                recipeMap, big, new FluidTankList(false, new FluidTank(500)), 5, 16, mockVoidable());
        assertEquals(0, zeroEu.getEUt());
        assertEquals(50, zeroEu.getFluidOutputs().get(0).amount);
    }

    @Test
    void appendParallelRecipesBlocksOverflowViaAccumulatedOutputsAndStopsAtCap() {
        recipeMap.compileRecipe(RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1))), Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 25)), Collections.singletonList(new FluidStack(extraFluid, 40))));
        recipeMap.compileRecipe(RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.DIAMOND, 1))), Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 20)), Collections.singletonList(new FluidStack(extraFluid, 40))));
        ItemStackHandler in = new ItemStackHandler(2);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        in.setStackInSlot(1, new ItemStack(Items.DIAMOND, 2));
        RecipeBuilder<?> blocked = ParallelLogic.appendParallelRecipes(
                recipeMap, in, new FluidTankList(false), new ItemStackHandler(1), new FluidTankList(false, new FluidTank(500)), 5, 64, mockVoidable());
        assertEquals(32, blocked.getEUt());
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        RecipeBuilder<?> exactCap = ParallelLogic.appendParallelRecipes(
                recipeMap, in, new FluidTankList(false), new ItemStackHandler(2), new FluidTankList(false, new FluidTank(500)), 3, 128, mockVoidable());
        assertEquals(48, exactCap.getEUt());
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        in.setStackInSlot(1, new ItemStack(Items.DIAMOND, 3));
        RecipeBuilder<?> splitCap = ParallelLogic.appendParallelRecipes(
                recipeMap, in, new FluidTankList(false), new ItemStackHandler(2), new FluidTankList(false, new FluidTank(500)), 3, 128, mockVoidable());
        assertEquals(48, splitCap.getEUt());
    }

    @Test
    void chancedOnlyOutputsAndTwoUnitMaxIntClampBehaveCorrectly() {
        Recipe chanced = new Recipe(Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR, Collections.singletonList(new ChancedItemOutput(new ItemStack(Items.GOLD_INGOT, 2), 5000, 0))),
                Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR, Collections.singletonList(new ChancedFluidOutput(new FluidStack(FluidRegistry.WATER, 2), 5000, 0))),
                Collections.singletonList(ItemStack.EMPTY), 20, 16, false,
                new RecipePropertyStorageImpl(), RecipeUnitTestFixtures.recipe(20, 16).getRecipeCategory());
        ItemStackHandler fullItems = new ItemStackHandler(1);
        fullItems.setStackInSlot(0, new ItemStack(Items.DIAMOND, 64));
        FluidTankList fullTanks = new FluidTankList(false, new FluidTank(new FluidStack(FluidRegistry.LAVA, 100), 100));
        assertEquals(0, ParallelLogic.limitByOutputMerging(chanced, fullItems, fullTanks, 4, false, false));
        assertEquals(4, ParallelLogic.limitByOutputMerging(chanced, fullItems, fullTanks, 4, true, false));
        Recipe twoUnit = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 2)),
                Collections.singletonList(new FluidStack(FluidRegistry.WATER, 2)));
        assertEquals(32, ParallelLogic.limitParallelByItems(twoUnit, new OverlayedItemHandler(new ItemStackHandler(1)), Integer.MAX_VALUE));
        assertEquals(50, ParallelLogic.limitParallelByFluids(twoUnit, new OverlayedFluidHandler(new FluidTankList(false, new FluidTank(100))), Integer.MAX_VALUE));
    }

    @Test
    void nonConsumableItemBreakPreservesRemainingMatchingAlternative() {
        var stock = new Object2IntLinkedOpenCustomHashMap<ItemStack>(ItemStackHashStrategy.comparingAllButCount());
        stock.put(new ItemStack(Items.IRON_INGOT), 1);
        stock.put(new ItemStack(Items.GOLD_INGOT), 2);
        Recipe r = RecipeUnitTestFixtures.recipe(Arrays.asList(
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT)).setNonConsumable(),
                new GTRecipeItemInput(new ItemStack(Items.GOLD_INGOT, 1))), 20, 16, new RecipePropertyStorageImpl());
        assertEquals(2, ParallelLogic.getMaxRatioItem(stock, r, 5));
        GTRecipeInput waterCat = new GTRecipeFluidInput(FluidRegistry.WATER, 4).setNonConsumable();
        GTRecipeInput extraCat = new GTRecipeFluidInput(extraFluid, 6).setNonConsumable();
        GTRecipeInput either = new GTRecipeFluidInput(extraFluid, 3) {
            @Override public boolean acceptsFluid(FluidStack input) {
                return input != null && (input.getFluid() == FluidRegistry.WATER || input.getFluid() == extraFluid);
            }
        };
        Recipe fr = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(),
                Arrays.asList(waterCat, extraCat, either, new GTRecipeFluidInput(FluidRegistry.WATER, 2)),
                Collections.emptyList(), Collections.emptyList());
        FluidTankList tanks = new FluidTankList(true,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 12), 20),
                new FluidTank(new FluidStack(extraFluid, 6), 20));
        assertEquals(1, ParallelLogic.getMaxRecipeMultiplier(fr, new ItemStackHandler(0), tanks, 10));
    }
}
