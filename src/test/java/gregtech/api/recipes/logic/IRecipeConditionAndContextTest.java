package gregtech.api.recipes.logic;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IRecipeConditionAndContextTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s2_ctx_fluid");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void recipeConditionDefaultMethodsAndEnumValues() {
        IRecipeCondition cond = new IRecipeCondition() {
            @Override
            public @NotNull String getConditionId() {
                return "test:default";
            }
        };
        Recipe recipe = RecipeUnitTestFixtures.recipe(20, 32);
        NBTTagCompound extra = new NBTTagCompound();
        RecipeExecutionContext ctx = RecipeExecutionContext.forSingle(
                recipe, 1, 1, 0, 20, 32, extra,
                Collections.emptyList(), Collections.emptyList(), null, null);
        IItemHandlerModifiable inv = Mockito.mock(IItemHandlerModifiable.class);
        IMultipleTankHandler fluids = Mockito.mock(IMultipleTankHandler.class);

        assertEquals("test:default", cond.getConditionId());
        assertTrue(cond.canStart(recipe, inv, fluids));
        assertTrue(cond.requiresTickCheck(recipe, extra));
        assertTrue(cond.testTick(ctx));
        assertTrue(cond.handlesEnergyShortage());
        assertEquals(IRecipeCondition.TickFailureAction.DECREASE_PROGRESS, cond.onTickFailed(ctx, false));
        cond.onRecipeStart(ctx);
        cond.beginTick();
        cond.reserveTick(ctx);
        cond.consumeTick(ctx);
        cond.onRecipeComplete(ctx);
        cond.onInvalidate(ctx);
        assertEquals(2, IRecipeCondition.TickFailureAction.values().length);
    }

    @Test
    void slotBackedContextDelegatesAllGettersAndMutatesConditionData() {
        Recipe recipe = RecipeUnitTestFixtures.recipe(40, 128);
        List<ItemStack> items = new ArrayList<>();
        items.add(new ItemStack(Items.IRON_INGOT));
        List<FluidStack> fluids = new ArrayList<>();
        fluids.add(new FluidStack(fluid, 250));
        RecipeSlot slot = new RecipeSlot(3);
        slot.startRecipe(recipe, 40, 128, items, fluids, 2, 6, "test");
        IItemHandlerModifiable inv = Mockito.mock(IItemHandlerModifiable.class);
        IMultipleTankHandler tanks = Mockito.mock(IMultipleTankHandler.class);
        RecipeExecutionContext ctx = RecipeExecutionContext.forSlot(slot, inv, tanks);
        assertTrue(ctx.isSchedulerSlot());
        assertSame(slot, ctx.getSlot());
        assertSame(recipe, ctx.getRecipe());
        assertEquals(2, ctx.getParallelCount());
        assertEquals(6, ctx.getTotalOperations());
        assertEquals(1, ctx.getProgressTime());
        assertEquals(40, ctx.getMaxProgressTime());
        assertEquals(128L, ctx.getRecipeEUt());
        assertSame(slot.getExtraData(), ctx.getExtraData());
        assertEquals(items, ctx.getItemOutputs());
        assertEquals(fluids, ctx.getFluidOutputs());
        assertSame(inv, ctx.getInputInventory());
        assertSame(tanks, ctx.getInputFluids());
        NBTTagCompound c1 = ctx.getConditionData("cond:a");
        c1.setInteger("v", 7);
        assertSame(c1, ctx.getConditionData("cond:a"));
        assertEquals(7, slot.getExtraData().getCompoundTag("cond:a").getInteger("v"));
    }

    @Test
    void singleContextDelegatesAllGetters() {
        Recipe recipe = RecipeUnitTestFixtures.recipe(15, 64);
        NBTTagCompound extra = new NBTTagCompound();
        List<ItemStack> items = Collections.singletonList(new ItemStack(Items.GOLD_INGOT));
        List<FluidStack> fluids = Collections.singletonList(new FluidStack(fluid, 50));
        RecipeExecutionContext eager = RecipeExecutionContext.forSingle(
                recipe, 3, 9, 5, 15, 64, extra, items, fluids, null, null);
        assertFalse(eager.isSchedulerSlot());
        assertNull(eager.getSlot());
        assertSame(recipe, eager.getRecipe());
        assertEquals(3, eager.getParallelCount());
        assertEquals(9, eager.getTotalOperations());
        assertEquals(5, eager.getProgressTime());
        assertEquals(15, eager.getMaxProgressTime());
        assertEquals(64L, eager.getRecipeEUt());
        assertSame(extra, eager.getExtraData());
        assertSame(items, eager.getItemOutputs());
        assertSame(fluids, eager.getFluidOutputs());
        assertNull(eager.getInputInventory());
        assertNull(eager.getInputFluids());
    }

    @Test
    void lazySingleContextResolvesSuppliersOnce() {
        AtomicInteger invCalls = new AtomicInteger();
        AtomicInteger fluidCalls = new AtomicInteger();
        IItemHandlerModifiable inv = Mockito.mock(IItemHandlerModifiable.class);
        IMultipleTankHandler tanks = Mockito.mock(IMultipleTankHandler.class);
        RecipeExecutionContext lazy = RecipeExecutionContext.forSingleLazy(
                RecipeUnitTestFixtures.recipe(15, 64), 1, 1, 0, 15, 64, new NBTTagCompound(),
                Collections.emptyList(), Collections.emptyList(),
                () -> { invCalls.incrementAndGet(); return inv; },
                () -> { fluidCalls.incrementAndGet(); return tanks; });
        assertEquals(0, invCalls.get());
        assertEquals(0, fluidCalls.get());
        assertSame(inv, lazy.getInputInventory());
        assertSame(inv, lazy.getInputInventory());
        assertSame(tanks, lazy.getInputFluids());
        assertSame(tanks, lazy.getInputFluids());
        assertEquals(1, invCalls.get());
        assertEquals(1, fluidCalls.get());
        assertNotNull(lazy.getConditionData("lazy:c"));
    }
}
