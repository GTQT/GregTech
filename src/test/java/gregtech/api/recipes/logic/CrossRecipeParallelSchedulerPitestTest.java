package gregtech.api.recipes.logic;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CrossRecipeParallelSchedulerPitestTest {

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
    void phase1ConditionFailureCallsOnInvalidateWhenResetOnPowerLossEnabled() {
        boolean prev = ConfigHolder.machines.resetRecipeOnPowerLoss;
        try {
            ConfigHolder.machines.resetRecipeOnPowerLoss = true;
            CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
            start(s, 10, 50, 1, 1, "fail");
            IRecipeCondition cond = Mockito.mock(IRecipeCondition.class);
            when(cond.requiresTickCheck(any(), any())).thenReturn(true);
            when(cond.testTick(any())).thenReturn(false);
            when(cond.onTickFailed(any(), eq(false))).thenReturn(IRecipeCondition.TickFailureAction.DECREASE_PROGRESS);

            s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> true,
                    true, true, Collections.singletonList(cond));
            assertEquals(0, s.getActiveSlotCount());
            verify(cond).onInvalidate(any());
        } finally {
            ConfigHolder.machines.resetRecipeOnPowerLoss = prev;
        }
    }

    @Test
    void tickSlotsReturnsCompletedCountEvenWhenSiblingHitsEnergyShortage() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
        RecipeSlot done = start(s, 1, 10, 1, 3, "done");
        done.tick();
        assertTrue(done.isCompleted());
        RecipeSlot running = start(s, 10, 100, 1, 1, "run");

        int completed = s.tickSlots(new ItemStackHandler(1), new FluidTankList(true),
                (eu, sim) -> false, true, true);
        assertEquals(3, completed);
        assertTrue(s.isHasNotEnoughEnergy());
        assertTrue(running.isPaused());
    }

    @Test
    void resumingSlotClearsPausedAndShortageBuildsContextWhenNull() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
        RecipeSlot slot = start(s, 10, 50, 1, 1, "resume");
        slot.setPaused(true);
        s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> true, true, true);
        assertFalse(slot.isPaused());

        AtomicBoolean sawNonNullCtx = new AtomicBoolean(false);
        IRecipeCondition energyOnly = Mockito.mock(IRecipeCondition.class);
        when(energyOnly.requiresTickCheck(any(), any())).thenReturn(false);
        when(energyOnly.handlesEnergyShortage()).thenReturn(true);
        when(energyOnly.onTickFailed(any(), eq(true))).thenAnswer(inv -> {
            sawNonNullCtx.set(inv.getArgument(0) != null);
            return IRecipeCondition.TickFailureAction.PAUSE;
        });
        s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> false,
                true, true, Collections.singletonList(energyOnly));
        assertTrue(sawNonNullCtx.get());
    }

    @Test
    void invalidateAllResetsSlotAndSerializeNbtPersistsConfiguration() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(12);
        s.setMaxVoltage(512L);
        s.setTotalPowerBudget(2048L);
        NBTTagCompound tag = s.serializeNBT();
        assertEquals(12, tag.getInteger("parallelLimit"));
        assertEquals(512L, tag.getLong("maxVoltage"));
        assertEquals(2048L, tag.getLong("totalPowerBudget"));

        RecipeSlot slot = start(s, 10, 50, 2, 4, "active");
        slot.tick();
        s.invalidateAll();
        assertTrue(slot.isIdle());
        assertEquals(0, slot.getProgressTime());
        assertEquals(1, slot.getParallelCount());
    }
}
