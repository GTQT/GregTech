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

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

class ParallelLogicBranchGapTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluidA;
    private static Fluid fluidB;
    private static RecipeMap<SimpleRecipeBuilder> recipeMap;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluidA = RecipeUnitTestFixtures.testFluid("s2_pl_branch_a");
        fluidB = RecipeUnitTestFixtures.testFluid("s2_pl_branch_b");
        recipeMap = new RecipeMap<>("s2_pl_branch_map", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
    }

    @AfterEach void clear() { GTRecipeHandler.removeAllRecipes(recipeMap); }
    @AfterAll static void restore() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    private static IVoidable voidable(boolean items, boolean fluids) {
        IVoidable v = Mockito.mock(IVoidable.class);
        when(v.canVoidRecipeItemOutputs()).thenReturn(items);
        when(v.canVoidRecipeFluidOutputs()).thenReturn(fluids);
        when(v.getItemOutputLimit()).thenReturn(Integer.MAX_VALUE);
        when(v.getFluidOutputLimit()).thenReturn(Integer.MAX_VALUE);
        return v;
    }

    @Test
    void fluidRatioHandlesZeroDemandNullBucketsAndTightOverlap() {
        Recipe zeroDemand = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(),
                Collections.singletonList(new GTRecipeFluidInput(fluidA, 0)),
                Collections.emptyList(), Collections.emptyList());
        Object2IntOpenHashMap<FluidStack> map = new Object2IntOpenHashMap<>();
        map.put(null, 100);
        map.put(new FluidStack(fluidA, 50), 50);
        assertEquals(Integer.MAX_VALUE, ParallelLogic.getMaxRatioFluid(map, zeroDemand, 8));

        Recipe tightOverlap = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(),
                Arrays.asList(
                        new GTRecipeFluidInput(fluidA, 100).setNonConsumable(),
                        new GTRecipeFluidInput(fluidA, 100)),
                Collections.emptyList(), Collections.emptyList());
        Object2IntOpenHashMap<FluidStack> small = new Object2IntOpenHashMap<>();
        small.put(new FluidStack(fluidA, 150), 150);
        assertEquals(0, ParallelLogic.getMaxRatioFluid(small, tightOverlap, 5));

        small.put(new FluidStack(fluidA, 200), 200);
        assertEquals(1, ParallelLogic.getMaxRatioFluid(small, tightOverlap, 5));
    }

    @Test
    void appendParallelHandlesVoltageLimitZeroInputAndEmptyOutputs() {
        recipeMap.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT))
                .fluidInputs(new FluidStack(fluidA, 500))
                .outputs(new ItemStack(Items.GOLD_INGOT)).duration(10).EUt(32).buildAndRegister();
        recipeMap.recipeBuilder().inputs(new ItemStack(Items.COAL))
                .outputs(new ItemStack(Items.DIAMOND)).duration(10).EUt(16).buildAndRegister();

        ItemStackHandler in = new ItemStackHandler(2);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        in.setStackInSlot(1, new ItemStack(Items.COAL, 4));
        FluidTankList inFluids = new FluidTankList(true, new FluidTank(new FluidStack(fluidB, 100), 1000));
        ItemStackHandler outItems = new ItemStackHandler(2);
        FluidTankList outFluids = new FluidTankList(true, new FluidTank(1000));

        SimpleRecipeBuilder built = (SimpleRecipeBuilder) ParallelLogic.appendParallelRecipes(
                recipeMap, in, inFluids, outItems, outFluids, 4, 32, voidable(false, false));
        assertNotNull(built);
        assertEquals(2, built.getParallel());
    }

    @Test
    void doParallelAndUpdateOutputsHandleZeroFluidOutputAndEmptyStack() {
        Recipe base = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT), 1)),
                Collections.emptyList(),
                Arrays.asList(ItemStack.EMPTY, new ItemStack(Items.GOLD_INGOT, 1)),
                Arrays.asList(new FluidStack(fluidA, 0), new FluidStack(fluidA, 100)));
        recipeMap.compileRecipe(new Recipe(base.getInputs(), base.getOutputs(), base.getChancedOutputs(),
                base.getFluidInputs(), base.getFluidOutputs(), base.getChancedFluidOutputs(),
                base.getMufflerDustList(), 10, 16L, false, base.propertyStorage(), base.getRecipeCategory()));

        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        ItemStackHandler out = new ItemStackHandler(2);
        FluidTankList outFluids = new FluidTankList(true, new FluidTank(1000));

        SimpleRecipeBuilder built = (SimpleRecipeBuilder) ParallelLogic.appendParallelRecipes(
                recipeMap, in, outFluids, out, outFluids, 4, 16, voidable(true, true));
        assertNotNull(built);
        assertEquals(1, built.getParallel());
    }
}
