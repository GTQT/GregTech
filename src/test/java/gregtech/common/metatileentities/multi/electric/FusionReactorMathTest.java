package gregtech.common.metatileentities.multi.electric;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FusionReactorMathTest {

    @Test
    void calculateEnergyStorageCapacityHandlesGuardsNormalAndOverflow() {
        long maxSafeMultiplier = Long.MAX_VALUE / FusionReactorMath.ENERGY_PER_HATCH;
        assertEquals(0L, FusionReactorMath.calculateEnergyStorageCapacity(0, 1L));
        assertEquals(0L, FusionReactorMath.calculateEnergyStorageCapacity(-1, 4L));
        assertEquals(0L, FusionReactorMath.calculateEnergyStorageCapacity(16, 0L));
        assertEquals(0L, FusionReactorMath.calculateEnergyStorageCapacity(16, -2L));
        assertEquals(10_000_000L, FusionReactorMath.calculateEnergyStorageCapacity(1, 1L));
        assertEquals(160_000_000L, FusionReactorMath.calculateEnergyStorageCapacity(16, 1L));
        assertEquals(640_000_000L, FusionReactorMath.calculateEnergyStorageCapacity(16, 4L));
        assertEquals(21_474_836_470_000_000L,
                FusionReactorMath.calculateEnergyStorageCapacity(Integer.MAX_VALUE, 1L));
        assertEquals(maxSafeMultiplier * 10_000_000L,
                FusionReactorMath.calculateEnergyStorageCapacity(1, maxSafeMultiplier));
        assertEquals(Long.MAX_VALUE,
                FusionReactorMath.calculateEnergyStorageCapacity(1, maxSafeMultiplier + 1L));
        assertEquals(Long.MAX_VALUE, FusionReactorMath.calculateEnergyStorageCapacity(16, Long.MAX_VALUE));
    }

    @Test
    void computeMaxFusionOverclocksNeverReturnsNegative() {
        assertEquals(0, FusionReactorMath.computeMaxFusionOverclocks(8, 0, 5));
        assertEquals(0, FusionReactorMath.computeMaxFusionOverclocks(8, 0, -2));
        assertEquals(0, FusionReactorMath.computeMaxFusionOverclocks(6, 7, 3));
        assertEquals(0, FusionReactorMath.computeMaxFusionOverclocks(6, 8, 1));
        assertEquals(0, FusionReactorMath.computeMaxFusionOverclocks(6, 6, 3));
        assertEquals(0, FusionReactorMath.computeMaxFusionOverclocks(8, 6, 0));
        assertEquals(0, FusionReactorMath.computeMaxFusionOverclocks(8, 6, -1));
        assertEquals(1, FusionReactorMath.computeMaxFusionOverclocks(8, 6, 1));
        assertEquals(2, FusionReactorMath.computeMaxFusionOverclocks(8, 6, 2));
        assertEquals(2, FusionReactorMath.computeMaxFusionOverclocks(8, 6, 5));
    }

    @Test
    void decayHeatHandlesIdlePausedStarvedAndBoundaryHeat() {
        assertEquals(0L, FusionReactorMath.decayHeat(0L, false, false, true, 0));
        assertEquals(0L, FusionReactorMath.decayHeat(-100L, true, true, false, 10));
        assertEquals(100_000L, FusionReactorMath.decayHeat(100_000L, true, true, false, 0));
        assertEquals(100_000L, FusionReactorMath.decayHeat(100_000L, true, true, true, 1));
        assertEquals(90_000L, FusionReactorMath.decayHeat(100_000L, true, true, true, 0));
        assertEquals(90_000L, FusionReactorMath.decayHeat(100_000L, false, true, false, 5));
        assertEquals(90_000L, FusionReactorMath.decayHeat(100_000L, true, false, false, 5));
        assertEquals(0L, FusionReactorMath.decayHeat(5_000L, false, true, false, 0));
        assertEquals(0L, FusionReactorMath.decayHeat(10_000L, false, true, false, 0));
        assertEquals(1L, FusionReactorMath.decayHeat(10_001L, false, true, false, 0));
    }

    @Test
    void heatDeficitAndCanStartMatchRequiredCapacityBoundaries() {
        assertEquals(0L, FusionReactorMath.computeHeatDeficit(100L, 150L));
        assertEquals(0L, FusionReactorMath.computeHeatDeficit(100L, 100L));
        assertEquals(1L, FusionReactorMath.computeHeatDeficit(101L, 100L));
        assertEquals(60_000_000L, FusionReactorMath.computeHeatDeficit(160_000_000L, 100_000_000L));
        assertEquals(0L, FusionReactorMath.computeHeatDeficit(0L, 0L));
        assertTrue(FusionReactorMath.canStartFusionRecipe(99L, 100L));
        assertTrue(FusionReactorMath.canStartFusionRecipe(100L, 100L));
        assertFalse(FusionReactorMath.canStartFusionRecipe(101L, 100L));
        assertTrue(FusionReactorMath.canStartFusionRecipe(0L, 0L));
        assertFalse(FusionReactorMath.canStartFusionRecipe(1L, 0L));
    }

    @Test
    void ringColorForcesOpaqueAlphaAndBarRatioClampsRange() {
        assertEquals(0xFF123456, FusionReactorMath.resolveFusionRingColor(0x00123456));
        assertEquals(0xFF000000, FusionReactorMath.resolveFusionRingColor(0x00000000));
        assertEquals(0xFF00FF00, FusionReactorMath.resolveFusionRingColor(0xAA00FF00));
        assertEquals(0.0, FusionReactorMath.computeBarRatio(50L, 0L));
        assertEquals(0.0, FusionReactorMath.computeBarRatio(50L, -10L));
        assertEquals(0.0, FusionReactorMath.computeBarRatio(0L, 100L));
        assertEquals(0.0, FusionReactorMath.computeBarRatio(-5L, 100L));
        assertEquals(0.25, FusionReactorMath.computeBarRatio(25L, 100L));
        assertEquals(0.5, FusionReactorMath.computeBarRatio(1L, 2L));
        assertEquals(1.0, FusionReactorMath.computeBarRatio(100L, 100L));
        assertEquals(1.0, FusionReactorMath.computeBarRatio(150L, 100L));
    }
}
