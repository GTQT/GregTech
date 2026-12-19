package gregtech.api.items.armor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArmorLogicMathTest {

    @Test
    void tieredCapacityScalesByFourAndSaturates() {
        assertEquals(0L, ArmorLogicMath.tieredCapacity(0L, 5, 3));
        assertEquals(0L, ArmorLogicMath.tieredCapacity(-10L, 5, 3));
        assertEquals(1_000_000L, ArmorLogicMath.tieredCapacity(1_000_000L, 1, 2));
        assertEquals(1_000_000L, ArmorLogicMath.tieredCapacity(1_000_000L, 2, 2));
        assertEquals(16_000_000L, ArmorLogicMath.tieredCapacity(1_000_000L, 4, 2));
        assertEquals(Long.MAX_VALUE, ArmorLogicMath.tieredCapacity(1_000_000_000L, 40, 6));
    }

    @Test
    void damageLimitHandlesMissingContainerZeroEnergyAndCap() {
        assertEquals(0, ArmorLogicMath.damageLimit(100_000L, 100, 10, false));
        assertEquals(0, ArmorLogicMath.damageLimit(0L, 100, 10, true));
        assertEquals(0, ArmorLogicMath.damageLimit(-50L, 100, 10, true));
        assertEquals(Integer.MAX_VALUE, ArmorLogicMath.damageLimit(100L, 0, 10, true));
        assertEquals(Integer.MAX_VALUE, ArmorLogicMath.damageLimit(100L, 10, 0, true));
        assertEquals(250, ArmorLogicMath.damageLimit(10_000L, 100, 10, true));
        assertEquals(Integer.MAX_VALUE, ArmorLogicMath.damageLimit(Long.MAX_VALUE, 1, 1, true));
    }

    @Test
    void armorDisplayUsesFullOrDepletedFactor() {
        assertEquals(8, ArmorLogicMath.armorDisplay(512L, 512, 0.4F, 1.0D));
        assertEquals(2, ArmorLogicMath.armorDisplay(511L, 512, 0.4F, 1.0D));
        assertEquals(0, ArmorLogicMath.armorDisplay(512L, 512, 0.0F, 1.0D));
        assertEquals(0, ArmorLogicMath.armorDisplay(512L, 512, 0.4F, -1.0D));
        assertEquals(Integer.MAX_VALUE, ArmorLogicMath.armorDisplay(512L, 512, 1.0F, 1e12));
    }

    @Test
    void durabilityAndDisplayHandleOverflowAndZeroMax() {
        assertEquals(0, ArmorLogicMath.durabilityAfterDamage(10, -20, 100));
        assertEquals(100, ArmorLogicMath.durabilityAfterDamage(90, 50, 100));
        assertEquals(0, ArmorLogicMath.durabilityAfterDamage(10, Integer.MIN_VALUE, 100));
        assertEquals(100, ArmorLogicMath.durabilityAfterDamage(10, Integer.MAX_VALUE, 100));
        assertEquals(0, ArmorLogicMath.durabilityAfterDamage(50, -1, 0));
        assertEquals(1.0D, ArmorLogicMath.durabilityForDisplay(50, 0));
        assertEquals(0.0D, ArmorLogicMath.durabilityForDisplay(120, 100));
        assertEquals(1.0D, ArmorLogicMath.durabilityForDisplay(-10, 100));
        assertEquals(0.25D, ArmorLogicMath.durabilityForDisplay(75, 100), 1e-9);
    }

    @Test
    void simpleGasMaskAndOxygenClampNanAndBounds() {
        assertEquals(0.0D, ArmorLogicMath.simpleGasMaskDamageAfterDelta(Double.NaN, Double.NaN));
        assertEquals(0.25D, ArmorLogicMath.simpleGasMaskDamageAfterDelta(0.25D, Double.NaN));
        assertEquals(0.0D, ArmorLogicMath.simpleGasMaskDamageAfterDelta(0.2D, -0.5D));
        assertEquals(1.0D, ArmorLogicMath.simpleGasMaskDamageAfterDelta(0.8D, 0.5D));
        assertEquals(0.0D, ArmorLogicMath.oxygenAfterDelta(10.0D, 5.0D, 0.0D));
        assertEquals(0.0D, ArmorLogicMath.oxygenAfterDelta(10.0D, 5.0D, Double.NaN));
        assertEquals(5.0D, ArmorLogicMath.oxygenAfterDelta(5.0D, Double.NaN, 100.0D));
        assertEquals(0.0D, ArmorLogicMath.oxygenAfterDelta(Double.NaN, -1.0D, 100.0D));
        assertEquals(100.0D, ArmorLogicMath.oxygenAfterDelta(90.0D, 50.0D, 100.0D));
    }

    @Test
    void potionRemovalCostIsNonNegativeAndOverflowSafe() {
        assertEquals(0L, ArmorLogicMath.potionRemovalCost(0, 2));
        assertEquals(0L, ArmorLogicMath.potionRemovalCost(10000, -1));
        assertEquals(30000L, ArmorLogicMath.potionRemovalCost(10000, 2));
        assertEquals((long) Integer.MAX_VALUE * ((long) Integer.MAX_VALUE + 1L),
                ArmorLogicMath.potionRemovalCost(Integer.MAX_VALUE, Integer.MAX_VALUE));
    }

    @Test
    void isPossibleToChargePreventsOverflowAndChecksChargeable() {
        assertFalse(ArmorLogicMath.isPossibleToCharge(0L, 100L, 10L, false));
        assertFalse(ArmorLogicMath.isPossibleToCharge(0L, 0L, 10L, true));
        assertFalse(ArmorLogicMath.isPossibleToCharge(0L, 100L, 0L, true));
        assertFalse(ArmorLogicMath.isPossibleToCharge(100L, 100L, 10L, true));
        assertFalse(ArmorLogicMath.isPossibleToCharge(Long.MAX_VALUE - 5L, Long.MAX_VALUE, 10L, true));
        assertTrue(ArmorLogicMath.isPossibleToCharge(Long.MAX_VALUE - 10L, Long.MAX_VALUE, 10L, true));
        assertTrue(ArmorLogicMath.isPossibleToCharge(-50L, 100L, 50L, true));
        assertFalse(ArmorLogicMath.isPossibleToCharge(-50L, 100L, 150L, true));
    }

    @Test
    void timersAndAttemptedChargeAmountSaturate() {
        assertEquals(0L, ArmorLogicMath.attemptedChargeAmount(0L));
        assertEquals(0L, ArmorLogicMath.attemptedChargeAmount(-10L));
        assertEquals(500L, ArmorLogicMath.attemptedChargeAmount(50L));
        assertEquals(Long.MAX_VALUE, ArmorLogicMath.attemptedChargeAmount(Long.MAX_VALUE / 5L));
        assertEquals(0, ArmorLogicMath.cooldownStep(0));
        assertEquals(0, ArmorLogicMath.cooldownStep(-5));
        assertEquals(4, ArmorLogicMath.cooldownStep(5));
        assertEquals(0, ArmorLogicMath.burnTimerAfterTick(0, 0));
        assertEquals(9, ArmorLogicMath.burnTimerAfterTick(0, 10));
        assertEquals(4, ArmorLogicMath.burnTimerAfterTick(5, 10));
    }

    @Test
    void jetpackWaterBoostAndStepAssistCoverAllBranches() {
        assertEquals(0, ArmorLogicMath.jetpackSprintEnergy(0, 4.0D));
        assertEquals(0, ArmorLogicMath.jetpackSprintEnergy(10, Double.NaN));
        assertEquals(0, ArmorLogicMath.jetpackSprintEnergy(10, -2.0D));
        assertEquals(15, ArmorLogicMath.jetpackSprintEnergy(10, 1.5D));
        assertEquals(Integer.MAX_VALUE, ArmorLogicMath.jetpackSprintEnergy(Integer.MAX_VALUE, 2.0D));
        assertEquals(0.2D, ArmorLogicMath.jetpackVerticalMotion(0.1D, 0.1D, 0.3D, 0.25D, 0.1D, true, false, false), 1e-9);
        assertEquals(0.1D, ArmorLogicMath.jetpackVerticalMotion(0.2D, 0.1D, 0.3D, 0.25D, 0.1D, true, true, true), 1e-9);
        assertEquals(0.25D, ArmorLogicMath.jetpackVerticalMotion(0.2D, 0.1D, 0.3D, 0.25D, 0.1D, true, true, false), 1e-9);
        assertEquals(-0.25D, ArmorLogicMath.jetpackVerticalMotion(0.0D, 0.1D, 0.3D, 0.25D, 0.1D, false, true, true), 1e-9);
        assertEquals(-0.1D, ArmorLogicMath.jetpackVerticalMotion(0.0D, 0.1D, 0.3D, 0.25D, 0.1D, false, true, false), 1e-9);
        assertFalse(ArmorLogicMath.shouldApplyWaterVerticalBoost(false, true, true, true));
        assertFalse(ArmorLogicMath.shouldApplyWaterVerticalBoost(true, false, false, true));
        assertFalse(ArmorLogicMath.shouldApplyWaterVerticalBoost(true, true, false, false));
        assertTrue(ArmorLogicMath.shouldApplyWaterVerticalBoost(true, true, true, false));
        assertTrue(ArmorLogicMath.shouldApplyWaterVerticalBoost(true, true, false, true));
        assertEquals(ArmorLogicMath.MAGIC_STEP_HEIGHT, ArmorLogicMath.stepAssistHeight(false, 0.6F));
        assertEquals(1.5F, ArmorLogicMath.stepAssistHeight(false, 1.5F));
        assertEquals(ArmorLogicMath.DEFAULT_STEP_HEIGHT,
                ArmorLogicMath.stepAssistHeight(true, ArmorLogicMath.MAGIC_STEP_HEIGHT));
        assertEquals(1.5F, ArmorLogicMath.stepAssistHeight(true, 1.5F));
    }
}
