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
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.api.util.OverlayedFluidHandler;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class ParallelLogicMutationTest {

    private static IModuleManager previous;
    private static RecipeMap<SimpleRecipeBuilder> recipeMap;
    private static Fluid extraFluid;

    @BeforeAll
    static void init() {
        previous = RecipeUnitTestFixtures.initHeadless();
        extraFluid = RecipeUnitTestFixtures.testFluid("parallel_logic_mut_fluid");
        recipeMap = new RecipeMap<>("parallel_logic_mut_test", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
    }

    @AfterAll
    static void restore() {
        clearRecipes();
        RecipeUnitTestFixtures.restoreModuleManager(previous);
    }

    @BeforeEach
    void resetMap() { clearRecipes(); }

    private static void clearRecipes() {
        for (Recipe r : new ArrayList<>(recipeMap.getRecipeList())) recipeMap.removeRecipe(r);
    }

    private static IVoidable voidable(boolean voidItems, boolean voidFluids) {
        IVoidable v = Mockito.mock(IVoidable.class);
        when(v.getItemOutputLimit()).thenReturn(-1);
        when(v.getFluidOutputLimit()).thenReturn(-1);
        when(v.canVoidRecipeItemOutputs()).thenReturn(voidItems);
        when(v.canVoidRecipeFluidOutputs()).thenReturn(voidFluids);
        return v;
    }

    private static Recipe recipeWithEu(GTRecipeInput itemIn, GTRecipeInput fluidIn,
                                       ItemStack itemOut, FluidStack fluidOut, long eut) {
        return new Recipe(itemIn == null ? Collections.emptyList() : Collections.singletonList(itemIn),
                itemOut.isEmpty() ? Collections.emptyList() : Collections.singletonList(itemOut),
                RecipeUnitTestFixtures.recipe(20, eut).getChancedOutputs(),
                fluidIn == null ? Collections.emptyList() : Collections.singletonList(fluidIn),
                fluidOut == null ? Collections.emptyList() : Collections.singletonList(fluidOut),
                RecipeUnitTestFixtures.recipe(20, eut).getChancedFluidOutputs(),
                Collections.singletonList(ItemStack.EMPTY), 20, eut, false,
                new RecipePropertyStorageImpl(), RecipeUnitTestFixtures.recipe(20, eut).getRecipeCategory());
    }

    @Test
    void appendFluidRecipesDeductsMultiTankInputsAndFiltersVoltage() {
        recipeMap.compileRecipe(recipeWithEu(null, new GTRecipeFluidInput(FluidRegistry.WATER, 10),
                ItemStack.EMPTY, new FluidStack(extraFluid, 40), 64));
        recipeMap.compileRecipe(recipeWithEu(null,
                new GTRecipeFluidInput(FluidRegistry.WATER, 10).setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.ANY),
                ItemStack.EMPTY, new FluidStack(FluidRegistry.LAVA, 40), 64));
        recipeMap.compileRecipe(recipeWithEu(null, new GTRecipeFluidInput(FluidRegistry.LAVA, 10),
                ItemStack.EMPTY, new FluidStack(extraFluid, 10), 16));
        FluidTankList in = new FluidTankList(true,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 10), 100),
                new FluidTank(new FluidStack(FluidRegistry.WATER, 10), 100),
                new FluidTank(new FluidStack(FluidRegistry.LAVA, 20), 100));
        RecipeBuilder<?> b = ParallelLogic.appendFluidRecipes(recipeMap, in,
                new FluidTankList(false, new FluidTank(500), new FluidTank(500)), 3, 64, voidable(false, false));
        assertNotNull(b);
        assertEquals(144, b.getEUt());
        RecipeBuilder<?> capped = ParallelLogic.appendFluidRecipes(recipeMap,
                new FluidTankList(false, new FluidTank(new FluidStack(FluidRegistry.WATER, 50), 100)),
                new FluidTankList(false, new FluidTank(500)), 5, 63, voidable(false, false));
        assertNull(capped);
    }

    @Test
    void appendParallelRecipesTracksAccumulatorsAndStopsAtBudget() {
        recipeMap.compileRecipe(recipeWithEu(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1)), null,
                new ItemStack(Items.GOLD_INGOT, 10), new FluidStack(extraFluid, 40), 16));
        recipeMap.compileRecipe(recipeWithEu(new GTRecipeItemInput(new ItemStack(Items.DIAMOND, 1)), null,
                new ItemStack(Items.GOLD_INGOT, 10), new FluidStack(extraFluid, 40), 16));
        ItemStackHandler inItems = new ItemStackHandler(2);
        inItems.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        inItems.setStackInSlot(1, new ItemStack(Items.DIAMOND, 3));
        RecipeBuilder<?> b = ParallelLogic.appendParallelRecipes(
                recipeMap, inItems, new FluidTankList(false), new ItemStackHandler(1), new FluidTankList(false, new FluidTank(120)), 3, 64, voidable(false, false));
        assertNotNull(b);
        assertEquals(48, b.getEUt());
        assertEquals(20, b.getOutputs().get(0).getCount());
        assertEquals(10, b.getOutputs().get(1).getCount());
        RecipeBuilder<?> voided = ParallelLogic.appendParallelRecipes(
                recipeMap, inItems, new FluidTankList(false), new ItemStackHandler(0), new FluidTankList(false), 3, 20, voidable(true, true));
        assertEquals(32, voided.getEUt());
    }

    @Test
    void appendItemRecipesRespectsMultiCountBudgetAndFullOutput() {
        recipeMap.compileRecipe(recipeWithEu(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 2)), null,
                new ItemStack(Items.GOLD_INGOT, 4), null, 16));
        ItemStackHandler in = new ItemStackHandler(2);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        in.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 4));
        RecipeBuilder<?> b = ParallelLogic.appendItemRecipes(recipeMap, in, new ItemStackHandler(1), 3, 64, voidable(false, false));
        assertNotNull(b);
        assertEquals(8, b.getOutputs().get(0).getCount());
        assertEquals(4, b.getOutputs().get(1).getCount());
        ItemStackHandler full = new ItemStackHandler(1);
        full.setStackInSlot(0, new ItemStack(Items.DIAMOND, 64));
        assertTrue(ParallelLogic.appendItemRecipes(recipeMap, in, full, 3, 64, voidable(false, false)).getOutputs().isEmpty());
    }

    @Test
    void fluidAggregateCapAndMultiMultiplierBipartiteMatchWorkTogether() {
        GTRecipeInput waterCat = new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 4)).setNonConsumable();
        GTRecipeInput extraCat = new GTRecipeFluidInput(new FluidStack(extraFluid, 6)).setNonConsumable();
        GTRecipeInput either = new GTRecipeFluidInput(new FluidStack(extraFluid, 3)) {
            @Override
            public boolean acceptsFluid(FluidStack input) {
                return input != null && (input.getFluid() == FluidRegistry.WATER || input.getFluid() == extraFluid);
            }
        };
        GTRecipeInput waterUse = new GTRecipeFluidInput(new FluidStack(FluidRegistry.WATER, 2));
        Recipe r = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(),
                Arrays.asList(waterCat, extraCat, either, waterUse), Collections.emptyList(), Collections.emptyList());
        FluidTankList under = new FluidTankList(true,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 7), 20),
                new FluidTank(new FluidStack(extraFluid, 7), 20));
        assertEquals(0, ParallelLogic.getMaxRecipeMultiplier(r, new ItemStackHandler(0), under, 10));
        FluidTankList exact = new FluidTankList(true,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 9), 20),
                new FluidTank(new FluidStack(extraFluid, 11), 20));
        assertEquals(2, ParallelLogic.getMaxRecipeMultiplier(r, new ItemStackHandler(0), exact, 10));
    }

    @Test
    void outputZeroEuAndItemReuseBoundariesAreExact() {
        Recipe zeroEu = recipeWithEu(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1)), null,
                new ItemStack(Items.GOLD_INGOT, 1), null, 0);
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        ItemStackHandler full = new ItemStackHandler(1);
        full.setStackInSlot(0, new ItemStack(Items.DIAMOND, 64));
        assertTrue(ParallelLogic.doParallelRecipes(zeroEu, recipeMap, in, new FluidTankList(false),
                full, new FluidTankList(false), 5, 32, voidable(false, false)).getOutputs().isEmpty());
        var stock = new Object2IntOpenCustomHashMap<ItemStack>(ItemStackHashStrategy.comparingAllButCount());
        stock.put(new ItemStack(Items.IRON_INGOT), 3);
        Recipe reuse = RecipeUnitTestFixtures.recipe(Arrays.asList(
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1)).setNonConsumable(),
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1))), 20, 16, new RecipePropertyStorageImpl());
        assertEquals(2, ParallelLogic.getMaxRatioItem(stock, reuse, 5));
        Recipe zeroFluidOut = recipeWithEu(null, null, ItemStack.EMPTY, new FluidStack(FluidRegistry.WATER, 0), 16);
        assertEquals(7, ParallelLogic.limitParallelByFluids(zeroFluidOut, new OverlayedFluidHandler(new FluidTankList(false)), 7));
    }
}
