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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CrossRecipeParallelSchedulerEdgeTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s2_sched_edge_fluid");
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
    void doubleReleaseDoesNotDuplicatePoolOrAliasConcurrentSlots() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(10);
        RecipeSlot slot = s.acquireSlot();
        s.releaseSlot(slot);
        s.releaseSlot(slot);

        RecipeSlot first = s.acquireSlot();
        RecipeSlot second = s.acquireSlot();
        assertNotSame(first, second);
        assertEquals(2, s.getActiveSlotCount());
    }

    @Test
    void deserializeClearsHasNotEnoughEnergyAndIgnoresIdleSlots() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(8);
        start(s, 10, 100, 1, 1, "r1");
        s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> false, true, true);
        assertTrue(s.isHasNotEnoughEnergy());

        NBTTagCompound tag = s.serializeNBT();
        NBTTagCompound idleTag = new RecipeSlot(99).serializeNBT();
        tag.getTagList("slots", 10).appendTag(idleTag);
        s.deserializeNBT(tag);
        assertFalse(s.isHasNotEnoughEnergy());
        assertEquals(1, s.getActiveSlotCount());
    }

    @Test
    void energyShortageFreezesWithoutHandlersAndConsultsHandlersWhenPresent() {
        boolean prev = ConfigHolder.machines.resetRecipeOnPowerLoss;
        try {
            ConfigHolder.machines.resetRecipeOnPowerLoss = true;
            CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
            RecipeSlot slot = start(s, 10, 100, 1, 1, "r");
            ItemStackHandler items = new ItemStackHandler(1);
            FluidTankList fluids = new FluidTankList(true);
            s.tickSlots(items, fluids, (eu, sim) -> false, true, true);
            assertTrue(s.isHasNotEnoughEnergy() && slot.isPaused() && slot.getProgressTime() == 1);

            IRecipeCondition cond = Mockito.mock(IRecipeCondition.class);
            when(cond.requiresTickCheck(any(), any())).thenReturn(true);
            when(cond.testTick(any())).thenReturn(true);
            when(cond.handlesEnergyShortage()).thenReturn(true);
            when(cond.onTickFailed(any(), eq(true))).thenReturn(IRecipeCondition.TickFailureAction.PAUSE);
            s.tickSlots(items, fluids, (eu, sim) -> false, true, true, Collections.singletonList(cond));
            assertEquals(1, s.getActiveSlotCount());

            when(cond.onTickFailed(any(), eq(true))).thenReturn(IRecipeCondition.TickFailureAction.DECREASE_PROGRESS);
            s.tickSlots(items, fluids, (eu, sim) -> false, true, true, Collections.singletonList(cond));
            assertEquals(0, s.getActiveSlotCount());
            verify(cond).onInvalidate(any());
        } finally {
            ConfigHolder.machines.resetRecipeOnPowerLoss = prev;
        }
    }

    @Test
    void passiveConditionIgnoredOnEnergyShortageAndZeroEUtClearsFlag() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
        RecipeSlot slot = start(s, 10, 0, 1, 1, "free");
        IRecipeCondition passive = Mockito.mock(IRecipeCondition.class);
        when(passive.requiresTickCheck(any(), any())).thenReturn(false);
        when(passive.handlesEnergyShortage()).thenReturn(false);

        s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> false,
                true, true, Collections.singletonList(passive));
        assertFalse(s.isHasNotEnoughEnergy());
        assertEquals(2, slot.getProgressTime());

        start(s, 10, 100, 1, 1, "paid");
        s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> false,
                true, true, Collections.singletonList(passive));
        assertTrue(s.isHasNotEnoughEnergy());
        assertEquals(2, s.getActiveSlotCount());
    }

    @Test
    void beginTickOncePerTickAndConditionHooksOnComplete() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
        start(s, 1, 10, 1, 0, "a");
        start(s, 1, 10, 1, 2, "b");
        AtomicInteger begins = new AtomicInteger();
        IRecipeCondition cond = Mockito.mock(IRecipeCondition.class);
        when(cond.requiresTickCheck(any(), any())).thenReturn(true);
        Mockito.doAnswer(inv -> { begins.incrementAndGet(); return null; }).when(cond).beginTick();
        when(cond.testTick(any())).thenReturn(true);

        int completed = s.tickSlots(new ItemStackHandler(1), new FluidTankList(true), (eu, sim) -> true,
                true, true, Collections.singletonList(cond));
        assertEquals(3, completed);
        assertEquals(1, begins.get());
        verify(cond, times(2)).reserveTick(any());
        verify(cond, times(2)).consumeTick(any());
        verify(cond, times(2)).onRecipeComplete(any());
    }

    @Test
    void blockedItemOutputsAndFluidOutputsRetryThenNotifyComplete() {
        CrossRecipeParallelScheduler s = new CrossRecipeParallelScheduler(4);
        RecipeSlot slot = s.acquireSlot();
        Recipe r = RecipeUnitTestFixtures.recipe(1, 10);
        slot.startRecipe(r, 1, 10,
                Collections.singletonList(new ItemStack(Items.IRON_INGOT, 2)),
                Collections.singletonList(new FluidStack(fluid, 200)), 1, 3, "out", 10);
        ItemStackHandler full = new ItemStackHandler(1);
        full.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 64));
        FluidTankList outFluids = new FluidTankList(true, new FluidTank(100));
        IRecipeCondition cond = Mockito.mock(IRecipeCondition.class);
        when(cond.requiresTickCheck(any(), any())).thenReturn(false);

        assertEquals(0, s.tickSlots(full, outFluids, (eu, sim) -> true, false, true,
                Collections.singletonList(cond)));
        assertTrue(slot.isCompleted());
        assertEquals(0, s.tickSlots(new ItemStackHandler(1), outFluids, (eu, sim) -> true, false, false,
                Collections.singletonList(cond)));
        assertEquals(3, s.tickSlots(new ItemStackHandler(1), new FluidTankList(true, new FluidTank(500)),
                (eu, sim) -> true, false, false, Collections.singletonList(cond)));
        verify(cond).onRecipeComplete(any());
    }
}
