package gregtech.integration.jei.recipe;

import gregtech.api.GTValues;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiOverclockHelperTest {

    @Test
    void resolveMaxOverclockTierRespectsHighTierFlagAndRecipeFloor() {
        // Regression test: previously isHighTier() ternary was inverted (UIV when enabled, MAX_TRUE when disabled)
        assertEquals(GTValues.MAX_TRUE, JeiOverclockHelper.resolveMaxOverclockTier(GTValues.LV, true));
        assertEquals(GTValues.UIV, JeiOverclockHelper.resolveMaxOverclockTier(GTValues.LV, false));
        assertEquals(GTValues.UXV, JeiOverclockHelper.resolveMaxOverclockTier(GTValues.UXV, false));
        assertEquals(GTValues.MAX_TRUE, JeiOverclockHelper.resolveMaxOverclockTier(99, false));
        assertEquals(GTValues.UIV, JeiOverclockHelper.resolveMaxOverclockTier(GTValues.ULV, false));
    }

    @Test
    void cycleTierHandlesLeftRightMiddleAndUnhandledButtons() {
        assertEquals(2, JeiOverclockHelper.cycleTier(1, 1, 4, 0));
        assertEquals(4, JeiOverclockHelper.cycleTier(3, 1, 4, 0));
        assertEquals(1, JeiOverclockHelper.cycleTier(4, 1, 4, 0));
        assertEquals(3, JeiOverclockHelper.cycleTier(4, 1, 4, 1));
        assertEquals(1, JeiOverclockHelper.cycleTier(2, 1, 4, 1));
        assertEquals(4, JeiOverclockHelper.cycleTier(1, 1, 4, 1));
        assertEquals(1, JeiOverclockHelper.cycleTier(3, 1, 4, 2));
        assertEquals(-1, JeiOverclockHelper.cycleTier(2, 1, 4, 3));
        assertEquals(2, JeiOverclockHelper.cycleTier(2, 2, 1, 0));
    }

    @Test
    void calculateJeiOverclockHandlesWarningThresholdAndPreventsIntOverflow() {
        assertArrayEquals(new long[] { 30L, 100L, JeiOverclockHelper.COLOR_DEFAULT },
                JeiOverclockHelper.calculateJeiOverclock(30L, 100, GTValues.LV));
        assertArrayEquals(new long[] { 120L, 50L, JeiOverclockHelper.COLOR_DEFAULT },
                JeiOverclockHelper.calculateJeiOverclock(30L, 100, GTValues.MV));
        assertArrayEquals(new long[] { 480L, 1L, JeiOverclockHelper.COLOR_DEFAULT },
                JeiOverclockHelper.calculateJeiOverclock(30L, 4, GTValues.HV));
        // Duration 2 ticks with 2 OCs -> floor(2/4) = 0 <= 0.5 -> yellow warning + clamped 1 tick
        assertArrayEquals(new long[] { 480L, 1L, JeiOverclockHelper.COLOR_OVERCLOCK_WARNING },
                JeiOverclockHelper.calculateJeiOverclock(30L, 2, GTValues.HV));
        // 16 overclocks previously overflowed (int) Math.pow(4, 16) to Integer.MAX_VALUE (odd!)
        long[] hugeOc = JeiOverclockHelper.calculateJeiOverclock(8L, 1000, GTValues.LV + 16);
        assertEquals(8L * (1L << 32), hugeOc[0]);
        assertEquals((Long.MAX_VALUE / 4L) * 4L, JeiOverclockHelper.scaleEUtByOverclocks(Long.MAX_VALUE / 4L, 1));
        assertEquals(Long.MAX_VALUE, JeiOverclockHelper.scaleEUtByOverclocks(Long.MAX_VALUE / 2L, 1));
        assertEquals(0L, JeiOverclockHelper.scaleEUtByOverclocks(0L, 5));
        assertEquals(Long.MAX_VALUE, JeiOverclockHelper.calculateJeiOverclock(Long.MIN_VALUE, 10, 20)[0]);
    }

    @Test
    void buildOverclockTierTableAvoidsDuplicateBaseRowAndStopsOnOverflow() {
        List<long[]> lvTable = JeiOverclockHelper.buildOverclockTierTable(30L, 16);
        assertEquals(5, lvTable.size());
        assertArrayEquals(new long[] { GTValues.LV, 30L, 16L }, lvTable.get(0));
        assertArrayEquals(new long[] { GTValues.MV, 120L, 8L }, lvTable.get(1));
        assertArrayEquals(new long[] { GTValues.HV, 480L, 4L }, lvTable.get(2));
        assertArrayEquals(new long[] { GTValues.EV, 1920L, 2L }, lvTable.get(3));
        assertArrayEquals(new long[] { GTValues.IV, 7680L, 1L }, lvTable.get(4));

        // Base tier at MAX has no higher tier in GTValues.V
        assertTrue(JeiOverclockHelper.buildOverclockTierTable(GTValues.V[GTValues.MAX], 100).isEmpty());
        assertTrue(JeiOverclockHelper.buildOverclockTierTable(Long.MIN_VALUE, 100).isEmpty());
        assertTrue(JeiOverclockHelper.buildOverclockTierTable(30L, 0).isEmpty());
        // Long duration climbs all remaining tiers up to MAX cleanly
        List<long[]> fullClimb = JeiOverclockHelper.buildOverclockTierTable(30L, 1_000_000);
        assertEquals(GTValues.V.length - GTValues.LV, fullClimb.size());
        assertEquals(GTValues.MAX, fullClimb.get(fullClimb.size() - 1)[0]);
        List<long[]> oneTick = JeiOverclockHelper.buildOverclockTierTable(32L, 1);
        assertEquals(1, oneTick.size());
        assertEquals(0, JeiOverclockHelper.computeScrollStartIndex(5, 0));
        assertEquals(2, JeiOverclockHelper.computeScrollStartIndex(-1, 3));
    }

    @Test
    void chanceComputationCalorificAndSlotBoundsProtectAgainstDivisionByZeroAndOob() {
        assertEquals(14.0D, JeiOverclockHelper.calculateTotalChance(1400, 850, GTValues.LV, GTValues.LV), 1.0E-9D);
        assertEquals(31.0D, JeiOverclockHelper.calculateTotalChance(1400, 850, GTValues.HV, GTValues.LV), 1.0E-9D);
        assertEquals(100.0D, JeiOverclockHelper.calculateTotalChance(8000, 5000, GTValues.EV, GTValues.LV), 1.0E-9D);

        assertEquals(0L, JeiOverclockHelper.computeTotalEu(0L, 100L));
        assertEquals(0L, JeiOverclockHelper.computeTotalEu(32L, 0L));
        assertEquals(Long.MAX_VALUE, JeiOverclockHelper.computeTotalEu(Long.MAX_VALUE, 2L));
        assertEquals(-Long.MAX_VALUE, JeiOverclockHelper.computeTotalEu(-Long.MAX_VALUE, 2L));
        assertEquals(-Long.MAX_VALUE, JeiOverclockHelper.computeTotalEu(Long.MIN_VALUE, 1L));
        assertEquals(640L, JeiOverclockHelper.computeMaxComputationEu(32L, 40, 2));
        assertEquals(1280L, JeiOverclockHelper.computeMaxComputationEu(32L, 40, 0));
        assertEquals(Long.MAX_VALUE, JeiOverclockHelper.computeMaxComputationEu(Long.MIN_VALUE, 1, 1));

        assertEquals(250.0D, JeiOverclockHelper.computeCalorificValue(1000L, 4.0D), 1.0E-9D);
        assertEquals(1000.0D, JeiOverclockHelper.computeCalorificValue(1000L, 0.0D), 1.0E-9D);
        assertEquals(1000.0D, JeiOverclockHelper.computeCalorificValue(1000L, Double.NaN), 1.0E-9D);

        assertEquals(-1, JeiOverclockHelper.safeChancedSlotIndex(0, 6, 2, 0));
        assertEquals(-1, JeiOverclockHelper.safeChancedSlotIndex(7, 6, 2, 3));
        assertEquals(0, JeiOverclockHelper.safeChancedSlotIndex(8, 6, 2, 3));
        assertEquals(1, JeiOverclockHelper.safeChancedSlotIndex(9, 6, 2, 3));
        assertEquals(-1, JeiOverclockHelper.safeChancedSlotIndex(11, 6, 2, 3));

        assertFalse(JeiOverclockHelper.isValidSlotIndex(-1, 3));
        assertTrue(JeiOverclockHelper.isValidSlotIndex(0, 3));
        assertFalse(JeiOverclockHelper.isValidSlotIndex(3, 3));
    }
}
