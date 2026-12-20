package gregtech.common.metatileentities.multi.multiblockpart;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RotorAndMaintenanceMathTest {

    @Test
    void maxRotorSpeedScalesLinearlyWithTier() {
        assertEquals(2000, RotorAndMaintenanceMath.maxRotorSpeed(0));
        assertEquals(3000, RotorAndMaintenanceMath.maxRotorSpeed(1));
        assertEquals(6000, RotorAndMaintenanceMath.maxRotorSpeed(4));
        assertEquals(11000, RotorAndMaintenanceMath.maxRotorSpeed(9));
        assertEquals(16000, RotorAndMaintenanceMath.maxRotorSpeed(14));
    }

    @Test
    void nextRotorSpeedAcceleratesWhenActiveAndStopsAtMax() {
        assertEquals(1, RotorAndMaintenanceMath.nextRotorSpeed(0, 3000, true, true));
        assertEquals(2, RotorAndMaintenanceMath.nextRotorSpeed(1, 3000, true, false));
        assertEquals(3000, RotorAndMaintenanceMath.nextRotorSpeed(2999, 3000, true, true));
        assertEquals(3000, RotorAndMaintenanceMath.nextRotorSpeed(3000, 3000, true, true));
        assertEquals(3500, RotorAndMaintenanceMath.nextRotorSpeed(3500, 3000, true, true));
    }

    @Test
    void nextRotorSpeedDeceleratesAndClampsWhenInactive() {
        assertEquals(0, RotorAndMaintenanceMath.nextRotorSpeed(500, 3000, false, false));
        assertEquals(0, RotorAndMaintenanceMath.nextRotorSpeed(-5, 3000, false, true));
        assertEquals(0, RotorAndMaintenanceMath.nextRotorSpeed(0, 3000, false, true));
        assertEquals(0, RotorAndMaintenanceMath.nextRotorSpeed(1, 3000, false, true));
        assertEquals(0, RotorAndMaintenanceMath.nextRotorSpeed(2, 3000, false, true));
        assertEquals(0, RotorAndMaintenanceMath.nextRotorSpeed(3, 3000, false, true));
        assertEquals(1, RotorAndMaintenanceMath.nextRotorSpeed(4, 3000, false, true));
        assertEquals(97, RotorAndMaintenanceMath.nextRotorSpeed(100, 3000, false, true));
    }

    @Test
    void rotorContactDamageClampsBetweenZeroAndOne() {
        assertEquals(0.0f, RotorAndMaintenanceMath.rotorContactDamage(Integer.MIN_VALUE), 1.0e-6f);
        assertEquals(0.0f, RotorAndMaintenanceMath.rotorContactDamage(-100), 1.0e-6f);
        assertEquals(0.0f, RotorAndMaintenanceMath.rotorContactDamage(0), 1.0e-6f);
        assertEquals(0.25f, RotorAndMaintenanceMath.rotorContactDamage(250), 1.0e-6f);
        assertEquals(0.999f, RotorAndMaintenanceMath.rotorContactDamage(999), 1.0e-6f);
        assertEquals(1.0f, RotorAndMaintenanceMath.rotorContactDamage(1000), 1.0e-6f);
        assertEquals(1.0f, RotorAndMaintenanceMath.rotorContactDamage(5000), 1.0e-6f);
    }

    @Test
    void holderPowerMultiplierRejectsAllNegativeDiffsAndCapsShift() {
        assertEquals(-1, RotorAndMaintenanceMath.holderPowerMultiplier(Integer.MIN_VALUE));
        assertEquals(-1, RotorAndMaintenanceMath.holderPowerMultiplier(-2));
        assertEquals(-1, RotorAndMaintenanceMath.holderPowerMultiplier(-1));
        assertEquals(1, RotorAndMaintenanceMath.holderPowerMultiplier(0));
        assertEquals(2, RotorAndMaintenanceMath.holderPowerMultiplier(1));
        assertEquals(8, RotorAndMaintenanceMath.holderPowerMultiplier(3));
        assertEquals(1 << 29, RotorAndMaintenanceMath.holderPowerMultiplier(29));
        assertEquals(1 << 30, RotorAndMaintenanceMath.holderPowerMultiplier(30));
        assertEquals(1 << 30, RotorAndMaintenanceMath.holderPowerMultiplier(31));
        assertEquals(1 << 30, RotorAndMaintenanceMath.holderPowerMultiplier(Integer.MAX_VALUE));
    }

    @Test
    void holderEfficiencyRejectsAllNegativeDiffsAndScalesAboveZero() {
        assertEquals(-1, RotorAndMaintenanceMath.holderEfficiency(Integer.MIN_VALUE));
        assertEquals(-1, RotorAndMaintenanceMath.holderEfficiency(-5));
        assertEquals(-1, RotorAndMaintenanceMath.holderEfficiency(-2));
        assertEquals(-1, RotorAndMaintenanceMath.holderEfficiency(-1));
        assertEquals(100, RotorAndMaintenanceMath.holderEfficiency(0));
        assertEquals(110, RotorAndMaintenanceMath.holderEfficiency(1));
        assertEquals(140, RotorAndMaintenanceMath.holderEfficiency(4));
    }

    @Test
    void sanitizeDurationMultiplierHandlesNonConfigurableAndNonFinite() {
        assertEquals(1.0d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(false, 0.95d, 0.5d));
        assertEquals(1.0d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(false, 1.05d, 1.1d));
        assertEquals(1.0d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(false, 1.0d, Double.NaN));
        assertEquals(1.03d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.03d, Double.NaN));
        assertEquals(1.03d,
                RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.03d, Double.POSITIVE_INFINITY));
        assertEquals(1.03d,
                RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.03d, Double.NEGATIVE_INFINITY));
    }

    @Test
    void sanitizeDurationMultiplierClampsConfiguredBounds() {
        assertEquals(0.9d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.0d, -1.0d));
        assertEquals(0.9d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.0d, 0.8999d));
        assertEquals(0.9d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.0d, 0.9d));
        assertEquals(0.95d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.0d, 0.95d), 1.0e-12);
        assertEquals(1.0d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 0.95d, 1.0d), 1.0e-12);
        assertEquals(1.07d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.0d, 1.07d), 1.0e-12);
        assertEquals(1.1d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.0d, 1.1d));
        assertEquals(1.1d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.0d, 1.1001d));
        assertEquals(1.1d, RotorAndMaintenanceMath.sanitizeDurationMultiplier(true, 1.0d, 3.0d));
    }

    @Test
    void timeMultiplierUsesPiecewiseLinearCurveAroundUnitDuration() {
        assertEquals(3.0d, RotorAndMaintenanceMath.timeMultiplier(0.9d), 1.0e-9);
        assertEquals(2.0d, RotorAndMaintenanceMath.timeMultiplier(0.95d), 1.0e-9);
        assertEquals(1.2d, RotorAndMaintenanceMath.timeMultiplier(0.99d), 1.0e-9);
        assertEquals(1.0d, RotorAndMaintenanceMath.timeMultiplier(1.0d), 1.0e-9);
        assertEquals(0.92d, RotorAndMaintenanceMath.timeMultiplier(1.01d), 1.0e-9);
        assertEquals(0.6d, RotorAndMaintenanceMath.timeMultiplier(1.05d), 1.0e-9);
        assertEquals(0.2d, RotorAndMaintenanceMath.timeMultiplier(1.1d), 1.0e-9);
    }
}
