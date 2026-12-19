package gregtech.api.capability.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeLogicMathEnergyTest {

    @Test
    void saturatedNegateAndAbsHandleMinValueAndSigns() {
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedNegate(Long.MIN_VALUE));
        assertEquals(-Long.MAX_VALUE, RecipeLogicMath.saturatedNegate(Long.MAX_VALUE));
        assertEquals(42L, RecipeLogicMath.saturatedNegate(-42L));
        assertEquals(-42L, RecipeLogicMath.saturatedNegate(42L));
        assertEquals(0L, RecipeLogicMath.saturatedNegate(0L));

        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedAbs(Long.MIN_VALUE));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedAbs(Long.MAX_VALUE));
        assertEquals(15L, RecipeLogicMath.saturatedAbs(-15L));
        assertEquals(15L, RecipeLogicMath.saturatedAbs(15L));
        assertEquals(0L, RecipeLogicMath.saturatedAbs(0L));
    }

    @Test
    void saturatedAddClampsBothEndsWithoutWrapping() {
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedAdd(Long.MAX_VALUE, 1L));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedAdd(Long.MAX_VALUE - 5L, 10L));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedAdd(Long.MAX_VALUE - 5L, 5L));
        assertEquals(Long.MIN_VALUE, RecipeLogicMath.saturatedAdd(Long.MIN_VALUE, -1L));
        assertEquals(Long.MIN_VALUE, RecipeLogicMath.saturatedAdd(Long.MIN_VALUE + 5L, -10L));
        assertEquals(Long.MIN_VALUE, RecipeLogicMath.saturatedAdd(Long.MIN_VALUE + 5L, -5L));
        assertEquals(-1L, RecipeLogicMath.saturatedAdd(Long.MAX_VALUE, Long.MIN_VALUE));
        assertEquals(30L, RecipeLogicMath.saturatedAdd(12L, 18L));
    }

    @Test
    void saturatedMulHandlesSignedBoundariesAndZero() {
        assertEquals(0L, RecipeLogicMath.saturatedMul(0L, Long.MIN_VALUE));
        assertEquals(0L, RecipeLogicMath.saturatedMul(Long.MAX_VALUE, 0L));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedMul(-1L, Long.MIN_VALUE));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedMul(Long.MIN_VALUE, -1L));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedMul(Long.MAX_VALUE / 2L + 1L, 2L));
        assertEquals(Long.MAX_VALUE - 1L, RecipeLogicMath.saturatedMul(Long.MAX_VALUE / 2L, 2L));
        assertEquals(Long.MIN_VALUE, RecipeLogicMath.saturatedMul(Long.MAX_VALUE, -2L));
        assertEquals(Long.MIN_VALUE, RecipeLogicMath.saturatedMul(Long.MIN_VALUE / 2L - 1L, 2L));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedMul(-2L, Long.MIN_VALUE));
        assertEquals(Long.MAX_VALUE, RecipeLogicMath.saturatedMul(Long.MIN_VALUE / 2L, -2L));
        assertEquals(-6L, RecipeLogicMath.saturatedMul(2L, -3L));
        assertEquals(-6L, RecipeLogicMath.saturatedMul(-2L, 3L));
        assertEquals(6L, RecipeLogicMath.saturatedMul(-2L, -3L));
        assertEquals(6L, RecipeLogicMath.saturatedMul(2L, 3L));
    }

    @Test
    void canApplyEnergyDeltaChecksBoundsWithoutOverflow() {
        assertFalse(RecipeLogicMath.canApplyEnergyDelta(10L, -1L, 0L));
        assertTrue(RecipeLogicMath.canApplyEnergyDelta(0L, 0L, 0L));
        assertTrue(RecipeLogicMath.canApplyEnergyDelta(0L, Long.MAX_VALUE, Long.MAX_VALUE));
        assertFalse(RecipeLogicMath.canApplyEnergyDelta(1L, Long.MAX_VALUE, Long.MAX_VALUE));
        assertFalse(RecipeLogicMath.canApplyEnergyDelta(-1L, 100L, 1L));
        assertFalse(RecipeLogicMath.canApplyEnergyDelta(50L, 40L, 0L));
        assertFalse(RecipeLogicMath.canApplyEnergyDelta(Long.MAX_VALUE, Long.MAX_VALUE, Long.MIN_VALUE));
        assertTrue(RecipeLogicMath.canApplyEnergyDelta(100L, 100L, -100L));
        assertFalse(RecipeLogicMath.canApplyEnergyDelta(99L, 100L, -100L));
        assertTrue(RecipeLogicMath.canApplyEnergyDelta(100L, 50L, -60L));
        assertFalse(RecipeLogicMath.canApplyEnergyDelta(100L, 50L, -20L));
    }

    @Test
    void hasEnoughPowerHandlesConsumptionAndGenerationModes() {
        assertTrue(RecipeLogicMath.hasEnoughPower(100L, 1000L, 100L, true));
        assertFalse(RecipeLogicMath.hasEnoughPower(99L, 1000L, 100L, true));
        assertTrue(RecipeLogicMath.hasEnoughPower(0L, 0L, 0L, true));

        assertTrue(RecipeLogicMath.hasEnoughPower(900L, 1000L, 100L, false));
        assertFalse(RecipeLogicMath.hasEnoughPower(901L, 1000L, 100L, false));
        assertTrue(RecipeLogicMath.hasEnoughPower(900L, 1000L, -100L, true));
        assertFalse(RecipeLogicMath.hasEnoughPower(901L, 1000L, -100L, true));
        assertFalse(RecipeLogicMath.hasEnoughPower(0L, Long.MAX_VALUE, Long.MIN_VALUE, true));
        assertFalse(RecipeLogicMath.hasEnoughPower(10L, -5L, -1L, true));
        assertTrue(RecipeLogicMath.hasEnoughPower(-50L, 100L, -150L, true));
        assertFalse(RecipeLogicMath.hasEnoughPower(-50L, 100L, -151L, true));
        assertFalse(RecipeLogicMath.hasEnoughPower(Long.MAX_VALUE - 5L, Long.MAX_VALUE, -10L, true));
    }
}
