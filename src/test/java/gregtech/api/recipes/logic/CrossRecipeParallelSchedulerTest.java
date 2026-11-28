package gregtech.api.recipes.logic;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class CrossRecipeParallelSchedulerTest {

    private static Fluid testFluid;
    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        testFluid = RecipeUnitTestFixtures.testFluid("scheduler_unit_fluid");
    }

    @AfterAll
    static void restore() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    private static RecipeSlot startEmpty(CrossRecipeParallelScheduler s, Recipe r, int dur, long eut, int par, int ops, String name, long res) {
        RecipeSlot slot = s.acquireSlot();
        slot.startRecipe(r, dur, eut, Collections.emptyList(), Collections.emptyList(), par, ops, name, res);
        return slot;
    }

    private static int tickCond(CrossRecipeParallelScheduler s, IRecipeCondition cond, AtomicLong drawn) {
        return s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> {
            if (!sim && drawn != null) drawn.addAndGet(eu);
            return true;
        }, true, true, Collections.singletonList(cond), null);
    }

    @Test
    void slotCapPoolReuseAndBudgetAccounting() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(10);
        s.setMaxSlots(2);
        s.setTotalPowerBudget(500);
        RecipeSlot s1 = startEmpty(s, RecipeUnitTestFixtures.recipe(10, 40), 10, 80, 3, 6, "r1", 120);
        startEmpty(s, RecipeUnitTestFixtures.recipe(10, 50), 10, 100, 4, 4, "r2", 200);
        assertNull(s.acquireSlot());
        assertEquals(3, s.getRemainingParallelBudget());
        assertEquals(180, s.getRemainingPowerBudget());
        assertFalse(s.canAcceptMoreRecipes());

        s.releaseSlot(s1);
        assertTrue(s.canAcceptMoreRecipes());
        RecipeSlot reused = s.acquireSlot();
        assertSame(s1, reused);
        assertTrue(reused.isIdle());
    }

    @Test
    void twoPhaseTickDrawsEnergyCompletesAndCommitsOutputs() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(8);
        RecipeSlot slot = s.acquireSlot();
        slot.startRecipe(RecipeUnitTestFixtures.recipe(2, 100), 2, 100,
                Collections.singletonList(new ItemStack(Items.IRON_INGOT, 3)),
                Collections.singletonList(new FluidStack(testFluid, 250)), 2, 4, "iron", 100);
        ItemStackHandler outItems = new ItemStackHandler(2);
        FluidTank outTank = new FluidTank(1000);
        FluidTankList outFluids = new FluidTankList(true, outTank);
        AtomicLong drawn = new AtomicLong();
        CrossRecipeParallelScheduler.EnergyDrawer drawer = (eu, sim) -> { if (!sim) drawn.addAndGet(eu); return true; };

        assertEquals(0, s.tickSlots(outItems, outFluids, drawer, false, false));
        assertEquals(2, slot.getProgressTime());
        assertEquals(4, s.tickSlots(outItems, outFluids, drawer, false, false));
        assertEquals(200, drawn.get());
        assertFalse(s.hasActiveSlots());
        assertEquals(3, outItems.getStackInSlot(0).getCount());
        assertEquals(250, outTank.getFluidAmount());
    }

    @Test
    void pausedConditionSlotIsIsolatedAndZeroesActivePowerAndDisplay() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(8);
        Recipe rA = RecipeUnitTestFixtures.recipe(5, 100);
        Recipe rB = RecipeUnitTestFixtures.recipe(5, 100);
        RecipeSlot sA = startEmpty(s, rA, 5, 100, 1, 1, "A", 100);
        RecipeSlot sB = startEmpty(s, rB, 5, 100, 1, 1, "B", 100);

        IRecipeCondition cond = Mockito.mock(IRecipeCondition.class);
        when(cond.requiresTickCheck(any(), any())).thenReturn(true);
        when(cond.testTick(any())).thenAnswer(inv -> inv.getArgument(0, RecipeExecutionContext.class).getRecipe() == rB);
        when(cond.onTickFailed(any(), eq(false))).thenReturn(IRecipeCondition.TickFailureAction.PAUSE);

        AtomicLong drawn = new AtomicLong();
        tickCond(s, cond, drawn);
        assertTrue(sA.isPaused());
        assertEquals(1, sA.getProgressTime());
        assertFalse(sB.isPaused());
        assertEquals(2, sB.getProgressTime());
        assertEquals(100, drawn.get());
        assertEquals(100, s.getTotalEnergyConsumption());
        assertEquals(200, s.getTotalScheduledEUt());
        List<CrossRecipeParallelScheduler.MergedSlotDisplay> display = s.getMergedDisplaySlots();
        assertEquals(0L, display.get(0).totalEUt);
        assertEquals(100L, display.get(1).totalEUt);
    }

    @Test
    void decreaseProgressRespectsResetRecipeOnPowerLossConfig() {
        boolean previous = ConfigHolder.machines.resetRecipeOnPowerLoss;
        try {
            IRecipeCondition failCond = Mockito.mock(IRecipeCondition.class);
            when(failCond.requiresTickCheck(any(), any())).thenReturn(true);
            when(failCond.testTick(any())).thenReturn(false);
            when(failCond.onTickFailed(any(), eq(false))).thenReturn(IRecipeCondition.TickFailureAction.DECREASE_PROGRESS);

            CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
            RecipeSlot slot = startEmpty(s, RecipeUnitTestFixtures.recipe(10, 50), 10, 50, 1, 1, "r", 50);

            ConfigHolder.machines.resetRecipeOnPowerLoss = false;
            tickCond(s, failCond, null);
            assertTrue(s.hasActiveSlots());
            assertEquals(0, slot.getProgressTime());

            ConfigHolder.machines.resetRecipeOnPowerLoss = true;
            tickCond(s, failCond, null);
            assertFalse(s.hasActiveSlots());
        } finally {
            ConfigHolder.machines.resetRecipeOnPowerLoss = previous;
        }
    }

    @Test
    void blockedOutputsRetainCompletedSlotUntilFluidOutputHandlerAccepts() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
        RecipeSlot slot = s.acquireSlot();
        slot.startRecipe(RecipeUnitTestFixtures.recipe(1, 30), 1, 30, Collections.emptyList(),
                Collections.singletonList(new FluidStack(testFluid, 100)), 2, 2, "distill", 30);
        AtomicBoolean accept = new AtomicBoolean(false);
        AtomicBoolean committed = new AtomicBoolean(false);
        CrossRecipeParallelScheduler.FluidOutputHandler fluidOut = (fluids, sim) -> {
            if (!accept.get()) return false;
            if (!sim) committed.set(true);
            return true;
        };

        assertEquals(0, s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> true, false, false, Collections.emptyList(), fluidOut));
        assertTrue(slot.isCompleted());
        assertEquals(1, s.getActiveSlotCount());

        accept.set(true);
        assertEquals(2, s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> true, false, false, Collections.emptyList(), fluidOut));
        assertTrue(committed.get());
        assertFalse(s.hasActiveSlots());
    }

    @Test
    void nbtRoundTripPreservesActiveSlotsAndExtraData() {
        CrossRecipeParallelScheduler src = new CrossRecipeParallelScheduler(6);
        src.setTotalPowerBudget(1000);
        RecipeSlot slot = startEmpty(src, RecipeUnitTestFixtures.recipe(20, 64), 20, 64, 2, 4, "tag", 64);
        slot.getExtraData().setString("k", "v");

        NBTTagCompound tag = src.serializeNBT();
        CrossRecipeParallelScheduler restored = new CrossRecipeParallelScheduler(1);
        restored.deserializeNBT(tag);
        assertEquals(1, restored.getActiveSlotCount());
        RecipeSlot rSlot = restored.getActiveSlots().get(0);
        assertEquals(2, rSlot.getParallelCount());
        assertEquals(4, rSlot.getTotalOperations());
        assertEquals("v", rSlot.getExtraData().getString("k"));
    }
}
