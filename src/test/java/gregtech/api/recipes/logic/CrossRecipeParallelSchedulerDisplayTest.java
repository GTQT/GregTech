package gregtech.api.recipes.logic;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class CrossRecipeParallelSchedulerDisplayTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static RecipeSlot start(CrossRecipeParallelScheduler s, int dur, long eut, int par, int ops, String name) {
        RecipeSlot slot = s.acquireSlot();
        slot.startRecipe(RecipeUnitTestFixtures.recipe(dur, eut), dur, eut,
                Collections.emptyList(), Collections.emptyList(), par, ops, name, eut);
        return slot;
    }

    @Test
    void configurationGettersClampNegativesAndBudgetChecks() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
        s.setParallelLimit(6);
        s.setMaxSlots(-3);
        s.setPerSlotParallelCap(-2);
        s.setMaxVoltage(512L);
        s.setTotalPowerBudget(100L);

        assertEquals(6, s.getParallelLimit());
        assertEquals(0, s.getMaxSlots());
        assertEquals(0, s.getPerSlotParallelCap());
        assertEquals(512L, s.getMaxVoltage());
        assertEquals(100L, s.getTotalPowerBudget());
        assertTrue(s.canAcceptMoreRecipes());

        s.setPerSlotParallelCap(3);
        assertEquals(3, s.getPerSlotParallelCap());
        s.setMaxSlots(2);
        assertEquals(2, s.getMaxSlots());
        s.setTotalPowerBudget(0L);
        assertFalse(s.canAcceptMoreRecipes());
        s.setTotalPowerBudget(100L);
        s.setParallelLimit(0);
        assertFalse(s.canAcceptMoreRecipes());
    }

    @Test
    void displaySlotEmptyCompletedAndTieBreakingSelection() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(10);
        assertNull(s.getDisplaySlot());
        assertEquals(0, s.getDisplayProgressTime());
        assertEquals(0, s.getDisplayMaxProgressTime());
        assertEquals(0.0, s.getDisplayProgressPercent());
        assertTrue(s.getMergedDisplaySlots().isEmpty());
        assertFalse(s.hasWorkingSlots());

        RecipeSlot shorterFirst = start(s, 4, 50, 1, 1, "short");
        RecipeSlot slowerHigherPct = start(s, 10, 50, 2, 2, "slow");
        for (int i = 0; i < 6; i++) slowerHigherPct.tick();
        assertSame(slowerHigherPct, s.getDisplaySlot());
        assertEquals(7, s.getDisplayProgressTime());
        assertEquals(10, s.getDisplayMaxProgressTime());
        assertEquals(0.7, s.getDisplayProgressPercent(), 1e-9);

        shorterFirst.tick();
        shorterFirst.tick();
        shorterFirst.tick();
        shorterFirst.tick();
        assertTrue(shorterFirst.isCompleted());
        assertEquals(3, s.getTotalParallelCount());
        assertEquals(2, s.getRunningParallelCount());
        assertSame(slowerHigherPct, s.getDisplaySlot());
    }

    @Test
    void mergedDisplaySlotsCombineSameNameAndMaxProgressOnly() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(10);
        RecipeSlot a1 = start(s, 20, 40, 2, 4, "iron");
        a1.tick();
        a1.tick();
        RecipeSlot a2 = start(s, 20, 60, 3, 6, "iron");
        a2.setPaused(true);
        start(s, 10, 30, 1, 1, "iron");
        start(s, 20, 20, 1, 1, "gold");
        RecipeSlot done = start(s, 1, 10, 1, 1, "done");
        done.tick();

        List<CrossRecipeParallelScheduler.MergedSlotDisplay> merged = s.getMergedDisplaySlots();
        assertEquals(3, merged.size());
        CrossRecipeParallelScheduler.MergedSlotDisplay iron20 = merged.get(0);
        assertEquals(a1.getSlotIndex(), iron20.slotIndex);
        assertEquals("iron", iron20.recipeName);
        assertEquals(5, iron20.totalParallelCount);
        assertEquals(10, iron20.totalOperations);
        assertEquals(3, iron20.progress);
        assertEquals(20, iron20.maxProgress);
        assertEquals(40L, iron20.totalEUt);

        a2.setPaused(false);
        assertEquals(100L, s.getMergedDisplaySlots().get(0).totalEUt);
    }

    @Test
    void displaySlotTieBreaksEqualRemainingByProgressPercent() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(10);
        RecipeSlot lowerPct = start(s, 6, 10, 1, 1, "low");
        RecipeSlot higherPct = start(s, 10, 10, 1, 1, "high");
        for (int i = 0; i < 4; i++) higherPct.tick();
        assertSame(higherPct, s.getDisplaySlot());

        RecipeSlot tieKeepFirst = start(s, 10, 10, 1, 1, "tie");
        for (int i = 0; i < 4; i++) tieKeepFirst.tick();
        start(s, 12, 10, 1, 1, "far");
        assertSame(higherPct, s.getDisplaySlot());
        assertEquals(5, lowerPct.getMaxProgressTime() - lowerPct.getProgressTime());
    }

    @Test
    void workingSlotsPowerReservationAndInvalidateAllHooks() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(10);
        s.setTotalPowerBudget(500L);
        RecipeSlot s1 = start(s, 10, 80, 1, 1, "a");
        RecipeSlot s2 = start(s, 10, 120, 2, 2, "b");
        s1.setPaused(true);
        assertTrue(s.hasWorkingSlots());
        assertEquals(200L, s.getTotalPowerReservation());
        assertEquals(120L, s.getTotalEnergyConsumption());
        assertEquals(200L, s.getTotalScheduledEUt());

        s2.setPaused(true);
        assertFalse(s.hasWorkingSlots());
        s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> false, true, true);
        assertTrue(s.isHasNotEnoughEnergy());

        IRecipeCondition cond = Mockito.mock(IRecipeCondition.class);
        s.invalidateAll(Collections.singletonList(cond));
        verify(cond, times(2)).onInvalidate(any());
        assertFalse(s.hasActiveSlots());
        assertFalse(s.isHasNotEnoughEnergy());
        assertEquals(0L, s.getTotalPowerReservation());

        start(s, 10, 10, 1, 1, "c");
        s.invalidateAll();
        assertFalse(s.hasActiveSlots());
    }
}
