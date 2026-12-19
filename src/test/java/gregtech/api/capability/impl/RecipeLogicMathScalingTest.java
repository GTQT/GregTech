package gregtech.api.capability.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeLogicMathScalingTest {

    @Test
    void isValidPositiveFiniteRejectsNonPositiveAndSpecialDoubles() {
        assertTrue(RecipeLogicMath.isValidPositiveFinite(0.0001D));
        assertTrue(RecipeLogicMath.isValidPositiveFinite(1.0D));
        assertTrue(RecipeLogicMath.isValidPositiveFinite(Double.MAX_VALUE));
        assertFalse(RecipeLogicMath.isValidPositiveFinite(0.0D));
        assertFalse(RecipeLogicMath.isValidPositiveFinite(-0.0D));
        assertFalse(RecipeLogicMath.isValidPositiveFinite(-1.0D));
        assertFalse(RecipeLogicMath.isValidPositiveFinite(Double.NaN));
        assertFalse(RecipeLogicMath.isValidPositiveFinite(Double.POSITIVE_INFINITY));
        assertFalse(RecipeLogicMath.isValidPositiveFinite(Double.NEGATIVE_INFINITY));
    }

    @Test
    void scaleDiscountedEUtClampsAtLeastOneAndIgnoresInvalidDiscount() {
        assertEquals(75L, RecipeLogicMath.scaleDiscountedEUt(100L, 0.75D));
        assertEquals(1L, RecipeLogicMath.scaleDiscountedEUt(1L, 0.1D));
        assertEquals(1L, RecipeLogicMath.scaleDiscountedEUt(0L, 0.5D));
        assertEquals(1L, RecipeLogicMath.scaleDiscountedEUt(-50L, 0.5D));
        assertEquals(100L, RecipeLogicMath.scaleDiscountedEUt(100L, Double.NaN));
        assertEquals(100L, RecipeLogicMath.scaleDiscountedEUt(100L, Double.POSITIVE_INFINITY));
        assertEquals(100L, RecipeLogicMath.scaleDiscountedEUt(100L, 0.0D));
        assertEquals(1L, RecipeLogicMath.scaleDiscountedEUt(0L, -1.0D));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.scaleDiscountedEUt(Long.MAX_VALUE, 2.0D));
    }

    @Test
    void scaleDurationClampsToPositiveIntRange() {
        assertEquals(1, RecipeLogicMath.scaleDuration(0, 0.5D));
        assertEquals(1, RecipeLogicMath.scaleDuration(-10, 2.0D));
        assertEquals(1, RecipeLogicMath.scaleDuration(1, 0.4D));
        assertEquals(10, RecipeLogicMath.scaleDuration(20, 0.5D));
        assertEquals(20, RecipeLogicMath.scaleDuration(20, Double.NaN));
        assertEquals(20, RecipeLogicMath.scaleDuration(20, Double.POSITIVE_INFINITY));
        assertEquals(20, RecipeLogicMath.scaleDuration(20, -2.0D));
        assertEquals(Integer.MAX_VALUE, RecipeLogicMath.scaleDuration(1_000_000_000, 3.0D));
        assertEquals(Integer.MAX_VALUE, RecipeLogicMath.scaleDuration(Integer.MAX_VALUE, 1.0D));
        assertEquals(1, RecipeLogicMath.scaleDuration(2, 0.5D));
    }

    @Test
    void scaleEfficiencyPreservesExactLongAtOneAndGuardsInvalidValues() {
        assertEquals(0L, RecipeLogicMath.scaleEfficiency(0L, 2.0D));
        assertEquals(Long.MAX_VALUE - 1L, RecipeLogicMath.scaleEfficiency(Long.MAX_VALUE - 1L, 1.0D));
        assertEquals(1000L, RecipeLogicMath.scaleEfficiency(1000L, Double.NaN));
        assertEquals(1000L, RecipeLogicMath.scaleEfficiency(1000L, Double.POSITIVE_INFINITY));
        assertEquals(1000L, RecipeLogicMath.scaleEfficiency(1000L, -0.5D));
        assertEquals(0L, RecipeLogicMath.scaleEfficiency(1000L, 0.0D));
        assertEquals(125L, RecipeLogicMath.scaleEfficiency(100L, 1.25D));
        assertEquals(-150L, RecipeLogicMath.scaleEfficiency(-100L, 1.5D));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.scaleEfficiency(Long.MAX_VALUE, 2.0D));
    }

    @Test
    void clampOverclockTierAndZeroEutPauseCheckMatchBoundaries() {
        assertEquals(0, RecipeLogicMath.clampOverclockTier(-5, 0, 14));
        assertEquals(0, RecipeLogicMath.clampOverclockTier(0, 0, 14));
        assertEquals(7, RecipeLogicMath.clampOverclockTier(7, 0, 14));
        assertEquals(14, RecipeLogicMath.clampOverclockTier(14, 0, 14));
        assertEquals(14, RecipeLogicMath.clampOverclockTier(99, 0, 14));

        assertTrue(RecipeLogicMath.shouldPauseZeroEut(0L, false));
        assertFalse(RecipeLogicMath.shouldPauseZeroEut(0L, true));
        assertFalse(RecipeLogicMath.shouldPauseZeroEut(1L, false));
        assertFalse(RecipeLogicMath.shouldPauseZeroEut(-1L, false));
    }
}
