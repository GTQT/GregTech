package gregtech.api.recipes.logic;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.metatileentity.IVoidable;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.GTRecipeHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.api.util.OverlayedFluidHandler;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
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

class ParallelLogicPitestTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fInA;
    private static Fluid fInB;
    private static Fluid fOut;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fInA = RecipeUnitTestFixtures.testFluid("s13b_pl_in_a");
        fInB = RecipeUnitTestFixtures.testFluid("s13b_pl_in_b");
        fOut = RecipeUnitTestFixtures.testFluid("s13b_pl_out");
        map = new RecipeMap<>("s13b_pl_pitest_map", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
    }

    @AfterEach
    void clear() {
        GTRecipeHandler.removeAllRecipes(map);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static IVoidable noVoid() {
        IVoidable v = Mockito.mock(IVoidable.class);
        when(v.canVoidRecipeItemOutputs()).thenReturn(false);
        when(v.canVoidRecipeFluidOutputs()).thenReturn(false);
        when(v.getItemOutputLimit()).thenReturn(Integer.MAX_VALUE);
        when(v.getFluidOutputLimit()).thenReturn(Integer.MAX_VALUE);
        return v;
    }

    @Test
    void limitParallelByFluidsHandlesExactOverflowBoundaryAndMultiFluidBreak() {
        Recipe single = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(new FluidStack(fOut, 2)));
        FluidTankList almostMax = new FluidTankList(true, new FluidTank(Integer.MAX_VALUE - 1));
        int maxFit = Integer.MAX_VALUE / 2;
        assertEquals(maxFit, ParallelLogic.limitParallelByFluids(single, new OverlayedFluidHandler(almostMax), maxFit));

        Recipe twoFluids = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                Arrays.asList(new FluidStack(fInA, 100), new FluidStack(fInB, 100)));
        FluidTankList partial = new FluidTankList(true, new FluidTank(100));
        assertEquals(0, ParallelLogic.limitParallelByFluids(twoFluids, new OverlayedFluidHandler(partial), 1));
    }

    @Test
    void getMaxRatioItemContinuesPastPartialNonConsumableStack() {
        Recipe r = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(
                        new GTRecipeItemInput(new ItemStack(Items.COAL, 1, GTValues.W), 5).setNonConsumable()),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        Object2IntOpenCustomHashMap<ItemStack> stock =
                new Object2IntOpenCustomHashMap<>(ItemStackHashStrategy.comparingAllButCount());
        stock.put(new ItemStack(Items.COAL, 3, 0), 3);
        stock.put(new ItemStack(Items.COAL, 5, 1), 5);
        assertEquals(4, ParallelLogic.getMaxRatioItem(stock, r, 4));
    }

    @Test
    void getMaxRatioFluidIndexesMultipleConsumablesAfterNonConsumable() {
        Recipe r = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(),
                Arrays.asList(
                        new GTRecipeFluidInput(fInA, 100).setNonConsumable(),
                        new GTRecipeFluidInput(fInA, 50),
                        new GTRecipeFluidInput(fInA, 50)),
                Collections.emptyList(), Collections.emptyList());
        Object2IntOpenHashMap<FluidStack> stock = new Object2IntOpenHashMap<>();
        stock.put(new FluidStack(fInA, 200), 200);
        assertEquals(1, ParallelLogic.getMaxRatioFluid(stock, r, 5));
    }

    @Test
    void doParallelZeroEUtWithZeroOutputLimitDoesNotAppendRecipe() {
        Recipe zeroEUt = map.recipeBuilder().inputs(new ItemStack(Items.STICK))
                .outputs(new ItemStack(Items.COAL)).duration(10).EUt(0).build().getResult();
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        ItemStackHandler fullOut = new ItemStackHandler(1);
        fullOut.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 64));

        RecipeBuilder<?> built = ParallelLogic.doParallelRecipes(zeroEUt, map, in, new FluidTankList(true),
                fullOut, new FluidTankList(true), 4, 32, noVoid());
        assertNotNull(built);
        assertEquals(0, built.getDuration());
        assertEquals(0, built.getParallel());
    }

    @Test
    void appendFluidRecipesMultipliesAccumulatedFluidOutputs() {
        map.recipeBuilder().fluidInputs(new FluidStack(fInA, 100))
                .fluidOutputs(new FluidStack(fOut, 500)).duration(10).EUt(8).buildAndRegister();
        map.recipeBuilder().fluidInputs(new FluidStack(fInB, 100))
                .fluidOutputs(new FluidStack(fOut, 500)).duration(10).EUt(8).buildAndRegister();
        FluidTankList inFluids = new FluidTankList(true,
                new FluidTank(new FluidStack(fInA, 200), 1000),
                new FluidTank(new FluidStack(fInB, 200), 1000));
        FluidTankList outFluids = new FluidTankList(true, new FluidTank(1500));

        RecipeBuilder<?> built = ParallelLogic.appendFluidRecipes(map, inFluids, outFluids, 10, 64, noVoid());
        assertNotNull(built);
        assertEquals(24, built.getEUt());
        assertEquals(2, built.getParallel());
        assertEquals(1500, built.getFluidOutputs().stream().mapToInt(f -> f.amount).sum());
    }

    @Test
    void appendParallelRecipesMultipliesAccumulatedFluidOutputs() {
        map.recipeBuilder().inputs(new ItemStack(Items.STICK))
                .fluidOutputs(new FluidStack(fOut, 500)).duration(10).EUt(8).buildAndRegister();
        map.recipeBuilder().inputs(new ItemStack(Items.APPLE))
                .fluidOutputs(new FluidStack(fOut, 500)).duration(10).EUt(8).buildAndRegister();
        ItemStackHandler in = new ItemStackHandler(2);
        in.setStackInSlot(0, new ItemStack(Items.STICK, 2));
        in.setStackInSlot(1, new ItemStack(Items.APPLE, 2));
        FluidTankList outFluids = new FluidTankList(true, new FluidTank(1500));

        RecipeBuilder<?> built = ParallelLogic.appendParallelRecipes(
                map, in, new FluidTankList(true), new ItemStackHandler(2), outFluids, 10, 64, noVoid());
        assertNotNull(built);
        assertEquals(24, built.getEUt());
        assertEquals(2, built.getParallel());
        assertEquals(1500, built.getFluidOutputs().stream().mapToInt(f -> f.amount).sum());
    }
}
