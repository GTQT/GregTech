package gregtech.common.metatileentities.multi.electric.generator;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombustionEngineMathTest {

    @Test
    void isBoostAllowed_checksVoltageThresholdAndBounds() {
        long[] voltages = { 8L, 32L, 128L, 512L };
        assertFalse(CombustionEngineMath.isBoostAllowed(512L, 1, null));
        assertFalse(CombustionEngineMath.isBoostAllowed(512L, -1, voltages));
        assertFalse(CombustionEngineMath.isBoostAllowed(512L, 3, voltages));
        assertFalse(CombustionEngineMath.isBoostAllowed(511L, 2, voltages));
        assertTrue(CombustionEngineMath.isBoostAllowed(512L, 2, voltages));
        assertTrue(CombustionEngineMath.isBoostAllowed(1000L, 2, voltages));
    }

    @Test
    void voltageAndBoostProduction_saturateAndRespectMode() {
        assertEquals(0L, CombustionEngineMath.getMaxVoltage(0L, true));
        assertEquals(0L, CombustionEngineMath.getMaxVoltage(-5L, false));
        assertEquals(100L, CombustionEngineMath.getMaxVoltage(100L, false));
        assertEquals(200L, CombustionEngineMath.getMaxVoltage(100L, true));
        assertEquals(Long.MAX_VALUE, CombustionEngineMath.getMaxVoltage(Long.MAX_VALUE, true));

        assertEquals(0L, CombustionEngineMath.boostProduction(-10L, true, true));
        assertEquals(100L, CombustionEngineMath.boostProduction(100L, false, true));
        assertEquals(150L, CombustionEngineMath.boostProduction(100L, true, false));
        assertEquals(7L, CombustionEngineMath.boostProduction(5L, true, false));
        assertEquals(200L, CombustionEngineMath.boostProduction(100L, true, true));
        assertEquals(Long.MAX_VALUE, CombustionEngineMath.boostProduction(Long.MAX_VALUE, true, false));
        assertEquals(Long.MAX_VALUE, CombustionEngineMath.boostProduction(Long.MAX_VALUE, true, true));
    }

    @Test
    void drainIntervalsAndPollution_matchExactBoundaries() {
        assertFalse(CombustionEngineMath.shouldDrainLubricant(-72));
        assertTrue(CombustionEngineMath.shouldDrainLubricant(0));
        assertTrue(CombustionEngineMath.shouldDrainLubricant(1));
        assertFalse(CombustionEngineMath.shouldDrainLubricant(2));
        assertFalse(CombustionEngineMath.shouldDrainLubricant(71));
        assertTrue(CombustionEngineMath.shouldDrainLubricant(72));
        assertTrue(CombustionEngineMath.shouldDrainLubricant(144));

        assertFalse(CombustionEngineMath.shouldDrainOxygen(false, 20));
        assertFalse(CombustionEngineMath.shouldDrainOxygen(true, -20));
        assertTrue(CombustionEngineMath.shouldDrainOxygen(true, 0));
        assertFalse(CombustionEngineMath.shouldDrainOxygen(true, 19));
        assertTrue(CombustionEngineMath.shouldDrainOxygen(true, 20));
        assertEquals(300.0D, CombustionEngineMath.getPollutionPerSecond(false), 1e-9);
        assertEquals(375.0D, CombustionEngineMath.getPollutionPerSecond(true), 1e-9);
    }

    @Test
    void speedAndDurabilityTiers_classifyExactThresholds() {
        assertEquals(0, CombustionEngineMath.classifyTurbineSpeedTier(0, 100));
        assertEquals(0, CombustionEngineMath.classifyTurbineSpeedTier(100, 0));
        assertEquals(0, CombustionEngineMath.classifyTurbineSpeedTier(100, 39));
        assertEquals(1, CombustionEngineMath.classifyTurbineSpeedTier(100, 40));
        assertEquals(1, CombustionEngineMath.classifyTurbineSpeedTier(100, 79));
        assertEquals(2, CombustionEngineMath.classifyTurbineSpeedTier(100, 80));
        assertEquals(2, CombustionEngineMath.classifyTurbineSpeedTier(100, 120));

        assertEquals(0, CombustionEngineMath.classifyRotorDurabilityTier(10, 10));
        assertEquals(1, CombustionEngineMath.classifyRotorDurabilityTier(11, 10));
        assertEquals(1, CombustionEngineMath.classifyRotorDurabilityTier(40, 10));
        assertEquals(2, CombustionEngineMath.classifyRotorDurabilityTier(41, 10));
    }

    @Property
    void boostProduction_isNonNegativeAndMonotonicInBoost(@ForAll long rawProduction) {
        long base = CombustionEngineMath.boostProduction(rawProduction, false, false);
        long standard = CombustionEngineMath.boostProduction(rawProduction, true, false);
        long extreme = CombustionEngineMath.boostProduction(rawProduction, true, true);
        assertTrue(base >= 0L);
        assertTrue(standard >= base);
        assertTrue(extreme >= standard);
    }

    @Property
    void speedTier_staysWithinZeroToTwo(@ForAll @IntRange(min = -10, max = 1000) int maxSpeed,
                                        @ForAll @IntRange(min = -10, max = 1000) int speed) {
        int tier = CombustionEngineMath.classifyTurbineSpeedTier(maxSpeed, speed);
        assertTrue(tier >= 0 && tier <= 2);
    }
}
