package gregtech.api.recipes.logic;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.metatileentity.IVoidable;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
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

import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

class ParallelLogicEdgeTest {

    private static IModuleManager previous;
    private static RecipeMap<SimpleRecipeBuilder> recipeMap;
    private static Fluid extraFluid;

    @BeforeAll
    static void init() {
        previous = RecipeUnitTestFixtures.initHeadless();
        extraFluid = RecipeUnitTestFixtures.testFluid("parallel_logic_edge_fluid");
        recipeMap = new RecipeMap<>("parallel_logic_edge_test", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
    }

    @AfterAll
    static void restore() { clearRecipes(); RecipeUnitTestFixtures.restoreModuleManager(previous); }

    @BeforeEach
    void clearMap() { clearRecipes(); }

    private static void clearRecipes() {
        for (Recipe r : new ArrayList<>(recipeMap.getRecipeList())) recipeMap.removeRecipe(r);
    }

    private static GTRecipeInput waterOrExtra(int amount) {
        return new GTRecipeFluidInput(new FluidStack(extraFluid, amount)) {
            @Override
            public boolean acceptsFluid(FluidStack input) {
                return input != null && (input.getFluid() == FluidRegistry.WATER || input.getFluid() == extraFluid);
            }
        };
    }

    @Test
    void nonPositiveLimitsEmptyFluidsAndDuplicateItemInputsBehaveSafely() {
        var stock = new Object2IntOpenCustomHashMap<ItemStack>(ItemStackHashStrategy.comparingAllButCount());
        stock.put(new ItemStack(Items.IRON_INGOT), 5);
        Recipe dupItems = RecipeUnitTestFixtures.recipe(Arrays.asList(
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 2)),
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 2)),
                new GTRecipeItemInput(new ItemStack(Items.DIAMOND, 0))), 20, 16, new RecipePropertyStorageImpl());
        assertEquals(0, ParallelLogic.getMaxRatioItem(stock, dupItems, 0));
        assertEquals(1, ParallelLogic.getMaxRatioItem(stock, dupItems, 10));
        Recipe fluidRecipe = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(),
                Collections.singletonList(new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 10))),
                Collections.emptyList(), Collections.emptyList());
        assertEquals(0, ParallelLogic.getMaxRecipeMultiplier(fluidRecipe, new ItemStackHandler(0), new FluidTankList(false), 5));
        assertEquals(0, ParallelLogic.getMaxRecipeMultiplier(fluidRecipe, new ItemStackHandler(0), new FluidTankList(false, new FluidTank(100)), 0));
    }

    @Test
    void overlappingNonConsumableFluidsUseBipartiteMatch() {
        GTRecipeInput waterOnly = new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 10)).setNonConsumable();
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(),
                Arrays.asList(waterOrExtra(10).setNonConsumable(), waterOnly), Collections.emptyList(), Collections.emptyList());
        FluidTankList singleTank = new FluidTankList(true, new FluidTank(new FluidStack(FluidRegistry.WATER, 15), 20));
        assertEquals(0, ParallelLogic.getMaxRecipeMultiplier(recipe, new ItemStackHandler(0), singleTank, 4));
        FluidTankList twoTanks = new FluidTankList(true,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 10), 10),
                new FluidTank(new FluidStack(extraFluid, 10), 10));
        assertEquals(4, ParallelLogic.getMaxRecipeMultiplier(recipe, new ItemStackHandler(0), twoTanks, 4));
    }

    @Test
    void overlappingConsumableAndCatalystFluidsBinarySearchToExactCap() {
        GTRecipeInput catalyst = new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 4)).setNonConsumable();
        GTRecipeInput waterOnly = new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 2));
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(),
                Arrays.asList(catalyst, waterOnly, waterOrExtra(3)), Collections.emptyList(), Collections.emptyList());
        FluidTankList tooLittle = new FluidTankList(true, new FluidTank(new FluidStack(FluidRegistry.WATER, 6), 10));
        assertEquals(0, ParallelLogic.getMaxRecipeMultiplier(recipe, new ItemStackHandler(0), tooLittle, 8));
        FluidTankList split = new FluidTankList(true,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 7), 10),
                new FluidTank(new FluidStack(extraFluid, 11), 20));
        assertEquals(1, ParallelLogic.getMaxRecipeMultiplier(recipe, new ItemStackHandler(0), split, 10));
    }

    @Test
    void outputMergingShortCircuitsAndBreaksOnFirstOverflow() {
        Recipe itemOnly = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.emptyList(),
                Arrays.asList(new ItemStack(Items.GOLD_INGOT, 5), new ItemStack(Items.DIAMOND, 1)), Collections.emptyList());
        Recipe fluidOnly = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Arrays.asList(new FluidStack(FluidRegistry.WATER, 50), new FluidStack(FluidRegistry.LAVA, 10)));
        ItemStackHandler nearFullItems = new ItemStackHandler(2);
        nearFullItems.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 60));
        FluidTankList nearFullTanks = new FluidTankList(false,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 80), 100), new FluidTank(100));
        assertEquals(0, ParallelLogic.limitByOutputMerging(itemOnly, nearFullItems, nearFullTanks, 5, false, false));
        assertEquals(0, ParallelLogic.limitByOutputMerging(fluidOnly, nearFullItems, nearFullTanks, 5, false, false));
        assertEquals(0, ParallelLogic.limitParallelByItemsIncremental(Collections.emptyList(),
                itemOnly.getOutputs(), new OverlayedItemHandler(nearFullItems), 2));
        assertEquals(0, ParallelLogic.limitParallelByFluids(fluidOnly, new OverlayedFluidHandler(nearFullTanks), 2));
        assertEquals(12, ParallelLogic.limitParallelByItems(itemOnly, new OverlayedItemHandler(new ItemStackHandler(2)), Integer.MAX_VALUE));
        assertEquals(2, ParallelLogic.limitParallelByFluids(fluidOnly, new OverlayedFluidHandler(new FluidTankList(false, new FluidTank(100), new FluidTank(100))), Integer.MAX_VALUE));
    }

    @Test
    void incrementalItemLimitingSubtractsDiffOnBacktrack() {
        ItemStackHandler out = new ItemStackHandler(1);
        out.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 20));
        int fit = ParallelLogic.limitParallelByItemsIncremental(
                Collections.singletonList(new ItemStack(Items.IRON_INGOT, 10)),
                Collections.singletonList(new ItemStack(Items.IRON_INGOT, 8)), new OverlayedItemHandler(out), 6);
        assertEquals(4, fit);
    }

    @Test
    void doParallelRecipesHandlesEmptyZeroEuAndVoltageCap() {
        IVoidable voidNone = Mockito.mock(IVoidable.class);
        when(voidNone.getItemOutputLimit()).thenReturn(-1);
        when(voidNone.getFluidOutputLimit()).thenReturn(-1);
        ItemStackHandler in = new ItemStackHandler(1);
        Recipe r32 = RecipeUnitTestFixtures.recipe(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1))),
                20, 32, new RecipePropertyStorageImpl());
        assertNull(ParallelLogic.doParallelRecipes(
                r32, recipeMap, in, new FluidTankList(false), new ItemStackHandler(1), new FluidTankList(false), 4, 128, voidNone));
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        assertEquals(64, ParallelLogic.doParallelRecipes(
                r32, recipeMap, in, new FluidTankList(false), new ItemStackHandler(1), new FluidTankList(false), 10, 64, voidNone).getEUt());
        Recipe zeroEu = new Recipe(r32.getInputs(), Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 1)),
                r32.getChancedOutputs(), Collections.emptyList(), Collections.emptyList(), r32.getChancedFluidOutputs(),
                Collections.singletonList(ItemStack.EMPTY), 20, 0, false, new RecipePropertyStorageImpl(), r32.getRecipeCategory());
        RecipeBuilder<?> zeroOut = ParallelLogic.doParallelRecipes(
                zeroEu, recipeMap, in, new FluidTankList(false), new ItemStackHandler(1), new FluidTankList(false), 5, 32, voidNone);
        assertEquals(0, zeroOut.getEUt());
        assertEquals(5, zeroOut.getOutputs().get(0).getCount());
    }

    @Test
    void appendItemFluidAndParallelRecipesRespectBudgetAndVoiding() {
        IVoidable voidable = Mockito.mock(IVoidable.class);
        when(voidable.getItemOutputLimit()).thenReturn(-1);
        when(voidable.getFluidOutputLimit()).thenReturn(-1);
        when(voidable.canVoidRecipeFluidOutputs()).thenReturn(true);
        recipeMap.compileRecipe(RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1))),
                Collections.emptyList(), Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 1)), Collections.emptyList()));
        recipeMap.compileRecipe(RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(), Collections.singletonList(new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 10))),
                Collections.emptyList(), Collections.singletonList(new FluidStack(extraFluid, 5))));
        ItemStackHandler inItems = new ItemStackHandler(2);
        inItems.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 6));
        FluidTankList inFluids = new FluidTankList(false, new FluidTank(new FluidStack(FluidRegistry.WATER, 50), 100));
        assertNull(ParallelLogic.appendFluidRecipes(recipeMap, inFluids, new FluidTankList(false), 0, 64, voidable));
        RecipeBuilder<?> itemsOnly = ParallelLogic.appendItemRecipes(recipeMap, inItems, new ItemStackHandler(1), 3, 64, voidable);
        RecipeBuilder<?> fluidsOnly = ParallelLogic.appendFluidRecipes(recipeMap, inFluids, new FluidTankList(false), 3, 64, voidable);
        RecipeBuilder<?> combined = ParallelLogic.appendParallelRecipes(
                recipeMap, inItems, inFluids, new ItemStackHandler(1), new FluidTankList(false), 3, 64, voidable);
        assertNotNull(itemsOnly);
        assertEquals(16, itemsOnly.getEUt());
        assertEquals(3, itemsOnly.getOutputs().get(0).getCount());
        assertEquals(61, itemsOnly.getDuration());
        assertNotNull(fluidsOnly);
        assertEquals(48, fluidsOnly.getEUt());
        assertNotNull(combined);
        assertEquals(48, combined.getEUt());
    }
}
