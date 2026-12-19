package gregtech.api.recipes.logic;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.metatileentity.IVoidable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.ParallelLogicType;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.GTRecipeHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class IParallelableRecipeLogicTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluid;
    private static RecipeMap<SimpleRecipeBuilder> recipeMap;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s2_iparallel_fluid");
        recipeMap = new RecipeMap<>("s2_iparallel_map", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
    }

    @AfterEach
    void clear() {
        GTRecipeHandler.removeAllRecipes(recipeMap);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static class StubLogic implements IParallelableRecipeLogic {

        RecipeMap<?> map;
        ParallelLogicType type = ParallelLogicType.MULTIPLY;
        RecipeBuilder<?> nextBuilder;
        int parallelPerformed = -1;
        boolean inputsInvalidated;
        boolean outputsInvalidated;
        boolean bonusApplied;
        String lastCalled = "";

        @Override public void applyParallelBonus(@NotNull RecipeBuilder<?> builder) { bonusApplied = true; }
        @Override public @NotNull MetaTileEntity getMetaTileEntity() { return null; }
        @Override public @Nullable RecipeMap<?> getRecipeMap() { return map; }
        @Override public @NotNull ParallelLogicType getParallelLogicType() { return type; }
        @Override public void setParallelRecipesPerformed(int amount) { parallelPerformed = amount; }
        @Override public void invalidateInputs() { inputsInvalidated = true; }
        @Override public void invalidateOutputs() { outputsInvalidated = true; }

        @Override public RecipeBuilder<?> findMultipliedParallelRecipe(@NotNull RecipeMap<?> m, @NotNull Recipe r,
                @NotNull IItemHandlerModifiable i, @NotNull IMultipleTankHandler fi, @NotNull IItemHandlerModifiable o,
                @NotNull IMultipleTankHandler fo, int p, long v, @NotNull IVoidable vd) {
            lastCalled = "MULTIPLY"; return nextBuilder;
        }
        @Override public RecipeBuilder<?> findAppendedParallelItemRecipe(@NotNull RecipeMap<?> m,
                @NotNull IItemHandlerModifiable i, @NotNull IItemHandlerModifiable o, int p, long v, @NotNull IVoidable vd) {
            lastCalled = "APPEND_ITEMS"; return nextBuilder;
        }
        @Override public RecipeBuilder<?> findAppendedParallelFluidRecipe(@NotNull RecipeMap<?> m,
                @NotNull IMultipleTankHandler fi, @NotNull IMultipleTankHandler fo, int p, long v, @NotNull IVoidable vd) {
            lastCalled = "APPEND_FLUIDS"; return nextBuilder;
        }
        @Override public RecipeBuilder<?> findAppendedParallelRecipe(@NotNull RecipeMap<?> m,
                @NotNull IItemHandlerModifiable i, @NotNull IMultipleTankHandler fi, @NotNull IItemHandlerModifiable o,
                @NotNull IMultipleTankHandler fo, int p, long v, @NotNull IVoidable vd) {
            lastCalled = "APPEND_ALL"; return nextBuilder;
        }
    }

    @Test
    void findParallelRecipeReturnsCurrentWhenLimitAtMostOneOrMapNull() {
        Recipe current = RecipeUnitTestFixtures.recipe(20, 16);
        StubLogic logic = new StubLogic();
        logic.map = recipeMap;
        ItemStackHandler items = new ItemStackHandler(1);
        FluidTankList fluids = new FluidTankList(true);

        assertSame(current, logic.findParallelRecipe(current, items, fluids, items, fluids, 128, 1));
        assertSame(current, logic.findParallelRecipe(current, items, fluids, items, fluids, 128, 0));

        logic.map = null;
        assertSame(current, logic.findParallelRecipe(current, items, fluids, items, fluids, 128, 4));
    }

    @ParameterizedTest
    @EnumSource(ParallelLogicType.class)
    void findParallelRecipeDispatchesEveryLogicTypeAndInvalidatesOnNull(ParallelLogicType type) {
        StubLogic logic = new StubLogic();
        logic.map = recipeMap;
        logic.type = type;
        logic.nextBuilder = null;
        ItemStackHandler items = new ItemStackHandler(1);
        FluidTankList fluids = new FluidTankList(true);

        assertNull(logic.findParallelRecipe(
                RecipeUnitTestFixtures.recipe(20, 16), items, fluids, items, fluids, 128, 4));
        assertTrue(logic.inputsInvalidated);
        String expected = type == ParallelLogicType.CROSS_RECIPE ? "MULTIPLY" : type.name();
        assertEquals(expected, logic.lastCalled);
    }

    @Test
    void findParallelRecipeHandlesZeroParallelAndPositiveParallel() {
        StubLogic logic = new StubLogic();
        logic.map = recipeMap;
        logic.nextBuilder = recipeMap.recipeBuilder().EUt(16).duration(20);
        ItemStackHandler items = new ItemStackHandler(1);
        FluidTankList fluids = new FluidTankList(true);
        Recipe current = RecipeUnitTestFixtures.recipe(20, 16);

        assertNull(logic.findParallelRecipe(current, items, fluids, items, fluids, 128, 4));
        assertTrue(logic.outputsInvalidated);

        RecipeBuilder<?> built = recipeMap.recipeBuilder()
                .inputs(new ItemStack(Items.IRON_INGOT)).outputs(new ItemStack(Items.GOLD_INGOT))
                .duration(20).EUt(16).append(current, 3, false);
        logic.nextBuilder = built;
        Recipe result = logic.findParallelRecipe(current, items, fluids, items, fluids, 128, 4);
        assertNotNull(result);
        assertEquals(3, logic.parallelPerformed);
        assertTrue(logic.bonusApplied);
    }

    @Test
    void defaultParallelDelegateMethodsRouteToParallelLogic() {
        recipeMap.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT))
                .outputs(new ItemStack(Items.GOLD_INGOT)).duration(20).EUt(16).buildAndRegister();
        recipeMap.recipeBuilder().fluidInputs(new FluidStack(fluid, 100))
                .fluidOutputs(new FluidStack(fluid, 100)).duration(20).EUt(16).buildAndRegister();
        IVoidable v = Mockito.mock(IVoidable.class);
        when(v.canVoidRecipeItemOutputs()).thenReturn(true);
        when(v.canVoidRecipeFluidOutputs()).thenReturn(true);
        ItemStackHandler inItems = new ItemStackHandler(1);
        inItems.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        FluidTankList inFluids = new FluidTankList(true, new FluidTank(new FluidStack(fluid, 400), 1000));
        ItemStackHandler outItems = new ItemStackHandler(1);
        FluidTankList outFluids = new FluidTankList(true, new FluidTank(1000));
        IParallelableRecipeLogic defaults = new IParallelableRecipeLogic() {
            @Override public @NotNull MetaTileEntity getMetaTileEntity() { return null; }
            @Override public @Nullable RecipeMap<?> getRecipeMap() { return recipeMap; }
            @Override public @NotNull ParallelLogicType getParallelLogicType() { return ParallelLogicType.MULTIPLY; }
            @Override public void setParallelRecipesPerformed(int amount) {}
            @Override public void invalidateInputs() {}
            @Override public void invalidateOutputs() {}
        };
        defaults.applyParallelBonus(recipeMap.recipeBuilder());
        Recipe r = recipeMap.getRecipeList().iterator().next();
        assertNotNull(defaults.findMultipliedParallelRecipe(recipeMap, r, inItems, inFluids, outItems, outFluids, 4, 128, v));
        assertNotNull(defaults.findAppendedParallelItemRecipe(recipeMap, inItems, outItems, 4, 128, v));
        assertNotNull(defaults.findAppendedParallelFluidRecipe(recipeMap, inFluids, outFluids, 4, 128, v));
        assertNotNull(defaults.findAppendedParallelRecipe(recipeMap, inItems, inFluids, outItems, outFluids, 4, 128, v));
    }
}
