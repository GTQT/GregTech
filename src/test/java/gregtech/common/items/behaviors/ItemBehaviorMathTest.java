package gregtech.common.items.behaviors;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemBehaviorMathTest {

    @Test
    void clampPage_handlesBoundsOverflowAndNonPositiveMax() {
        assertEquals(0, ItemBehaviorMath.clampPage(5, 1, 0));
        assertEquals(0, ItemBehaviorMath.clampPage(5, -1, -3));
        assertEquals(0, ItemBehaviorMath.clampPage(0, -1, 25));
        assertEquals(24, ItemBehaviorMath.clampPage(20, 10, 25));
        assertEquals(24, ItemBehaviorMath.clampPage(10, Integer.MAX_VALUE, 25));
        assertEquals(0, ItemBehaviorMath.clampPage(10, Integer.MIN_VALUE, 25));
        assertEquals(12, ItemBehaviorMath.clampPage(2, 10, 25));
    }

    @Test
    void buttonBits_masksStateAndIgnoresInvalidSlots() {
        short bits = ItemBehaviorMath.setButtonBits((short) 0, 0, 3);
        bits = ItemBehaviorMath.setButtonBits(bits, 7, 2);
        bits = ItemBehaviorMath.setButtonBits(bits, 3, 0b11101);
        assertEquals(3, ItemBehaviorMath.getButtonBits(bits, 0));
        assertEquals(2, ItemBehaviorMath.getButtonBits(bits, 7));
        assertEquals(1, ItemBehaviorMath.getButtonBits(bits, 3));
        assertEquals(bits, ItemBehaviorMath.setButtonBits(bits, -1, 3));
        assertEquals(bits, ItemBehaviorMath.setButtonBits(bits, 8, 3));
        assertEquals(0, ItemBehaviorMath.getButtonBits(bits, -1));
        assertEquals(0, ItemBehaviorMath.getButtonBits(bits, 8));
    }

    @Test
    void modeAndUsesHelpers_handleInvalidCountsAndUnderflow() {
        assertEquals(0, ItemBehaviorMath.clampModeIndex(2, 0));
        assertEquals(0, ItemBehaviorMath.clampModeIndex(-1, 4));
        assertEquals(0, ItemBehaviorMath.clampModeIndex(4, 4));
        assertEquals(3, ItemBehaviorMath.clampModeIndex(3, 4));
        assertEquals(0, ItemBehaviorMath.nextMode(3, 4));
        assertEquals(0, ItemBehaviorMath.nextMode(-1, 4));
        assertEquals(0, ItemBehaviorMath.nextMode(0, 0));
        assertEquals(0, ItemBehaviorMath.usesLeftAfterConsume(Integer.MIN_VALUE, 1));
        assertEquals(5, ItemBehaviorMath.usesLeftAfterConsume(5, 0));
        assertEquals(5, ItemBehaviorMath.usesLeftAfterConsume(5, -2));
        assertEquals(0, ItemBehaviorMath.usesLeftAfterConsume(2, Integer.MAX_VALUE));
        assertEquals(3, ItemBehaviorMath.usesLeftAfterConsume(5, 2));
    }

    @Test
    void remainingDurabilityAndChunkCoord_handleNegativesAndBounds() {
        assertEquals(0, ItemBehaviorMath.clampRemainingDurability(0, 5));
        assertEquals(0, ItemBehaviorMath.clampRemainingDurability(10, 10));
        assertEquals(0, ItemBehaviorMath.clampRemainingDurability(10, 12));
        assertEquals(10, ItemBehaviorMath.clampRemainingDurability(10, -5));
        assertEquals(7, ItemBehaviorMath.clampRemainingDurability(10, 3));
        assertEquals(0, ItemBehaviorMath.chunkCoordFromBlock(0));
        assertEquals(0, ItemBehaviorMath.chunkCoordFromBlock(15));
        assertEquals(1, ItemBehaviorMath.chunkCoordFromBlock(16));
        assertEquals(-1, ItemBehaviorMath.chunkCoordFromBlock(-1));
        assertEquals(-1, ItemBehaviorMath.chunkCoordFromBlock(-16));
        assertEquals(-2, ItemBehaviorMath.chunkCoordFromBlock(-17));
    }

    @Test
    void laserHingeStepAndParticleHelpers_matchExpectedValues() {
        assertTrue(ItemBehaviorMath.isMostlyHorizontal(0.0D));
        assertTrue(ItemBehaviorMath.isMostlyHorizontal(-0.7D));
        assertFalse(ItemBehaviorMath.isMostlyHorizontal(0.75D));
        assertFalse(ItemBehaviorMath.isMostlyHorizontal(Double.NaN));
        assertEquals(1.8F, ItemBehaviorMath.miningLaserPitch(1));
        assertEquals(0.8F, ItemBehaviorMath.miningLaserPitch(2));
        assertEquals(1.2F, ItemBehaviorMath.miningLaserPitch(5));
        assertEquals(0.6F, ItemBehaviorMath.miningLaserPitch(6));
        assertEquals(1.2F, ItemBehaviorMath.miningLaserPitch(7));
        assertEquals(1.0F, ItemBehaviorMath.miningLaserPitch(0));
        assertTrue(ItemBehaviorMath.doorIsRightHinge(-1, 0, 0.5F, 0.4F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(-1, 0, 0.5F, 0.6F));
        assertEquals(1, ItemBehaviorMath.vajraIntervalStep(false, false));
        assertEquals(10, ItemBehaviorMath.vajraIntervalStep(true, false));
        assertEquals(50, ItemBehaviorMath.vajraIntervalStep(false, true));
        assertEquals(500, ItemBehaviorMath.vajraIntervalStep(true, true));
        assertEquals(18, ItemBehaviorMath.relocatorParticleCount(0));
        assertEquals(64, ItemBehaviorMath.relocatorParticleCount(10000));
    }

    @Test
    void rotorStats_handleZeroNegativeOverflowAndNonFinite() {
        assertEquals(0, ItemBehaviorMath.rotorMaxDurability(0));
        assertEquals(15200, ItemBehaviorMath.rotorMaxDurability(100));
        assertEquals(930_773_600, ItemBehaviorMath.rotorMaxDurability(Integer.MAX_VALUE));
        assertEquals(0, ItemBehaviorMath.rotorEfficiency(Float.NaN));
        assertEquals(65, ItemBehaviorMath.rotorEfficiency(1.0F));
        assertEquals(0, ItemBehaviorMath.rotorPower(Float.POSITIVE_INFINITY));
        assertEquals(100, ItemBehaviorMath.rotorPower(2.0F));
        assertEquals(0, ItemBehaviorMath.rotorDurabilityPercent(10, 0));
        assertEquals(100, ItemBehaviorMath.rotorDurabilityPercent(-5, 100));
        assertEquals(0, ItemBehaviorMath.rotorDurabilityPercent(150, 100));
        assertEquals(51, ItemBehaviorMath.rotorDurabilityPercent(Integer.MAX_VALUE / 2, Integer.MAX_VALUE));
    }

    @Test
    void partDamageExposureSprayAndDisplayDurability_coverBoundaries() {
        assertEquals(0, ItemBehaviorMath.applyPartDamage(5, 1, 0));
        assertEquals(0, ItemBehaviorMath.applyPartDamage(5, -10, 100));
        assertEquals(100, ItemBehaviorMath.applyPartDamage(90, Integer.MAX_VALUE, 100));
        assertTrue(ItemBehaviorMath.isDamageExhausted(10, Integer.MAX_VALUE, 100));
        assertTrue(ItemBehaviorMath.isDamageExhausted(0, 1, 0));
        assertFalse(ItemBehaviorMath.isDamageExhausted(5, -10, 100));
        assertEquals(100, ItemBehaviorMath.advanceExposure(90, Integer.MAX_VALUE, 100));
        assertEquals(0, ItemBehaviorMath.advanceExposure(5, 10, 0));
        assertEquals(0.0F, ItemBehaviorMath.clampUnitFloat(Float.NaN));
        assertEquals(0.0F, ItemBehaviorMath.clampUnitFloat(Float.NEGATIVE_INFINITY));
        assertEquals(0.0F, ItemBehaviorMath.clampUnitFloat(Float.POSITIVE_INFINITY));
        assertEquals(0, ItemBehaviorMath.resolvePreferredSprayMode(true, true, true));
        assertEquals(1, ItemBehaviorMath.resolvePreferredSprayMode(true, false, true));
        assertEquals(1, ItemBehaviorMath.resolvePreferredSprayMode(false, true, true));
        assertEquals(0, ItemBehaviorMath.resolvePreferredSprayMode(false, true, false));
        assertEquals(-1, ItemBehaviorMath.resolvePreferredSprayMode(true, false, false));
        assertEquals(-1, ItemBehaviorMath.resolvePreferredSprayMode(false, false, false));
        assertEquals(0.0D, ItemBehaviorMath.durabilityFromRemaining(10, 0));
        assertEquals(0.0D, ItemBehaviorMath.durabilityFromRemaining(15, 10));
        assertEquals(1.0D, ItemBehaviorMath.durabilityFromRemaining(-2, 10));
        assertEquals(0.5D, ItemBehaviorMath.durabilityFromRemaining(5, 10));
    }

    @Test
    void doorIsRightHinge_coversAllFourDirectionsAndHalfThresholds() {
        assertTrue(ItemBehaviorMath.doorIsRightHinge(-1, 0, 0.5F, 0.4F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(-1, 0, 0.5F, 0.5F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(-1, 0, 0.5F, 0.6F));
        assertTrue(ItemBehaviorMath.doorIsRightHinge(1, 0, 0.5F, 0.6F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(1, 0, 0.5F, 0.5F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(1, 0, 0.5F, 0.4F));
        assertTrue(ItemBehaviorMath.doorIsRightHinge(0, -1, 0.6F, 0.5F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(0, -1, 0.5F, 0.5F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(0, -1, 0.4F, 0.5F));
        assertTrue(ItemBehaviorMath.doorIsRightHinge(0, 1, 0.4F, 0.5F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(0, 1, 0.5F, 0.5F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(0, 1, 0.6F, 0.5F));
        assertFalse(ItemBehaviorMath.doorIsRightHinge(0, 0, 0.2F, 0.2F));
    }
}
