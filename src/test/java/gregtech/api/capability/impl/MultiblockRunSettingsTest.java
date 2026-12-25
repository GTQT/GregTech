package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.recipes.logic.RecipeSlot;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MultiblockRunSettingsTest {

    @Test
    void absentPreferencesReturnToAutomatic() {
        MultiblockRunSettings settings = new MultiblockRunSettings();
        settings.overclockTier = GTValues.MV;
        settings.parallelLimit = 3;
        settings.read(new NBTTagCompound(), false);
        assertEquals(-1, settings.overclockTier);
        assertEquals(0, settings.parallelLimit);
        assertEquals(4, settings.limitOverclocks(4, GTValues.LV));
        assertEquals(16, settings.limitParallel(16));
        NBTTagCompound saved = new NBTTagCompound();
        settings.write(saved);
        assertTrue(saved.isEmpty());
    }

    @Test
    void lowerPowerDoesNotEraseTheRequestedTier() {
        MultiblockRunSettings settings = new MultiblockRunSettings();
        settings.overclockTier = GTValues.IV;
        assertEquals(GTValues.MV, settings.effectiveTier(GTValues.MV));
        assertEquals(1, settings.limitOverclocks(1, GTValues.LV));
        NBTTagCompound saved = new NBTTagCompound();
        settings.write(saved);
        MultiblockRunSettings restored = new MultiblockRunSettings();
        restored.read(saved, false);
        assertEquals(GTValues.IV, restored.effectiveTier(GTValues.UV));
        assertEquals(4, restored.limitOverclocks(7, GTValues.LV));
    }

    @Test
    void tierLimitCountsFromOneRecipeAndSkipsTheUlvStep() {
        MultiblockRunSettings settings = new MultiblockRunSettings();
        settings.overclockTier = GTValues.HV;
        int available = 6;
        assertEquals(2, settings.limitOverclocks(available, GTValues.ULV));
        assertEquals(2, settings.limitOverclocks(available, GTValues.LV));
        assertEquals(1, settings.limitOverclocks(available, GTValues.MV));
        assertEquals(0, settings.limitOverclocks(available, GTValues.HV));
        assertEquals(0, settings.limitOverclocks(available, GTValues.IV));
        assertEquals(1, settings.limitOverclocks(1, GTValues.LV));
    }

    @Test
    void explicitOffSurvivesSavingAndCopying() {
        MultiblockRunSettings settings = new MultiblockRunSettings();
        settings.overclockTier = 0;
        NBTTagCompound saved = new NBTTagCompound();
        settings.write(saved);
        MultiblockRunSettings restored = new MultiblockRunSettings();
        restored.read(saved, false);
        MultiblockRunSettings copy = new MultiblockRunSettings();
        copy.copyFrom(restored, true);
        assertEquals(0, copy.overclockTier);
        assertEquals(0, copy.limitOverclocks(7, GTValues.ULV));
    }

    @Test
    void hatchControlledParallelismNeverInheritsASecondLimit() {
        MultiblockRunSettings settings = new MultiblockRunSettings();
        settings.parallelLimit = 5;
        NBTTagCompound tag = new NBTTagCompound();
        settings.write(tag);
        MultiblockRunSettings copy = new MultiblockRunSettings();
        copy.read(tag, false);
        assertEquals(3, copy.limitParallel(3));
        assertEquals(5, copy.limitParallel(12));
        copy.copyFrom(settings, true);
        assertEquals(12, copy.limitParallel(12));
        copy.read(tag, true);
        assertEquals(12, copy.limitParallel(12));
    }

    @Test
    void subTickOverclockingDefaultsOnAndPersistsItsState() {
        MultiblockRunSettings settings = new MultiblockRunSettings();
        assertTrue(settings.subTickOverclocking);
        NBTTagCompound tag = new NBTTagCompound();
        settings.write(tag);
        assertTrue(tag.isEmpty());
        settings.subTickOverclocking = false;
        settings.write(tag);
        MultiblockRunSettings restored = new MultiblockRunSettings();
        restored.read(tag, false);
        assertFalse(restored.subTickOverclocking);
        MultiblockRunSettings copy = new MultiblockRunSettings();
        copy.copyFrom(restored, true);
        assertFalse(copy.subTickOverclocking);
        MultiblockRunSettings legacy = new MultiblockRunSettings();
        legacy.read(new NBTTagCompound(), false);
        assertTrue(legacy.subTickOverclocking);
    }

    @Test
    void onlyOrdinaryThreadsMultiplyTheParallelCap() {
        int parallel = 7;
        int threads = 4;
        assertEquals(28, MultiblockRunSettings.totalParallel(parallel, threads, false));
        assertEquals(7, MultiblockRunSettings.totalParallel(parallel, threads, true));
        assertEquals(7, MultiblockRunSettings.totalParallel(parallel, 1, false));
        assertEquals(1, MultiblockRunSettings.totalParallel(1, 1, true));
        int large = Integer.MAX_VALUE / 2 + 1;
        assertEquals(Integer.MAX_VALUE, MultiblockRunSettings.totalParallel(large, threads, false));
        assertEquals(large, MultiblockRunSettings.totalParallel(large, threads, true));
    }

    @Test
    void reducingLimitsKeepsPausedAndOutputBlockedSlotsUntilTheyDrain() {
        CrossRecipeParallelScheduler scheduler = new CrossRecipeParallelScheduler(8);
        scheduler.setTotalPowerBudget(1024);
        RecipeSlot paused = loadSlot(scheduler, RecipeSlot.State.RUNNING, 3);
        paused.setPaused(true);
        RecipeSlot blocked = loadSlot(scheduler, RecipeSlot.State.COMPLETED, 2);
        scheduler.setParallelLimit(1);
        scheduler.setMaxSlots(1);
        assertFalse(scheduler.canAcceptMoreRecipes());
        assertEquals(2, scheduler.getActiveSlotCount());
        assertEquals(5, scheduler.getTotalParallelCount());
        assertEquals(3, scheduler.getPausedParallelCount());
        assertEquals(3, scheduler.getRunningParallelCount());
        assertEquals(2, paused.getProgressTime());
        assertTrue(blocked.isCompleted());
        CrossRecipeParallelScheduler restored = new CrossRecipeParallelScheduler(1);
        restored.deserializeNBT(scheduler.serializeNBT());
        assertEquals(5, restored.getTotalParallelCount());
        assertFalse(restored.canAcceptMoreRecipes());
    }

    private static RecipeSlot loadSlot(CrossRecipeParallelScheduler scheduler, RecipeSlot.State state, int parallel) {
        NBTTagCompound saved = new NBTTagCompound();
        saved.setInteger("state", state.ordinal());
        saved.setInteger("parallelCount", parallel);
        saved.setInteger("totalOperations", parallel * 2);
        saved.setInteger("progressTime", 2);
        saved.setInteger("maxProgressTime", state == RecipeSlot.State.COMPLETED ? 1 : 10);
        RecipeSlot slot = scheduler.acquireSlot();
        slot.deserializeNBT(saved);
        return slot;
    }
}
