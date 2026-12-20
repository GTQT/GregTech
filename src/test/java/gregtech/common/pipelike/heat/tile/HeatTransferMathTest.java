package gregtech.common.pipelike.heat.tile;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class HeatTransferMathTest {

    @Test
    @SuppressWarnings("deprecation")
    void clampsOperatingTemperatureWithoutExploding() {
        assertFalse(HeatTransferMath.shouldOverheatExplode(1000, 1000));
        assertFalse(HeatTransferMath.shouldOverheatExplode(1199, 1000));
        assertFalse(HeatTransferMath.shouldOverheatExplode(1200, 1000));
        assertFalse(HeatTransferMath.shouldOverheatExplode(1500, 1000));
        assertFalse(HeatTransferMath.shouldOverheatExplode(0, 0));

        assertEquals(293, HeatTransferMath.clampOperatingTemperature(100, 1000));
        assertEquals(293, HeatTransferMath.clampOperatingTemperature(293, 1000));
        assertEquals(750, HeatTransferMath.clampOperatingTemperature(750, 1000));
        assertEquals(1000, HeatTransferMath.clampOperatingTemperature(1150, 1000));
        assertEquals(250, HeatTransferMath.clampOperatingTemperature(260, 250));
    }

    @Test
    void computesRemainingBudgetSegmentLossAndTransferBottleneck() {
        assertEquals(100L, HeatTransferMath.computeRemainingBudget(100L, 0L));
        assertEquals(100L, HeatTransferMath.computeRemainingBudget(100L, -10L));
        assertEquals(35L, HeatTransferMath.computeRemainingBudget(100L, 65L));
        assertEquals(0L, HeatTransferMath.computeRemainingBudget(100L, 120L));

        assertEquals(0.0f, HeatTransferMath.applySegmentLoss(0.0f, 0.1f));
        assertEquals(0.0f, HeatTransferMath.applySegmentLoss(-0.5f, 0.1f));
        assertEquals(1.0f, HeatTransferMath.applySegmentLoss(1.0f, -0.2f), 1e-6f);
        assertEquals(0.0f, HeatTransferMath.applySegmentLoss(1.0f, 1.5f), 1e-6f);
        assertEquals(0.81f, HeatTransferMath.applySegmentLoss(0.9f, 0.1f), 1e-6f);

        assertEquals(50, HeatTransferMath.combineTransferBottleneck(100, 50));
        assertEquals(50, HeatTransferMath.combineTransferBottleneck(50, 100));
    }

    @Test
    void computesOfferedAndConsumedHeatWithoutPrecisionLossOrBudgetOvershoot() {
        assertEquals(0L, HeatTransferMath.computeOfferedHeat(0L, 0.8f));
        assertEquals(0L, HeatTransferMath.computeOfferedHeat(100L, 0.0f));
        assertEquals(100L, HeatTransferMath.computeOfferedHeat(100L, 1.0f));
        assertEquals(100L, HeatTransferMath.computeOfferedHeat(100L, 1.2f));
        assertEquals(6L, HeatTransferMath.computeOfferedHeat(10L, 0.7f));
        assertEquals(7L, HeatTransferMath.computeOfferedHeat(10L, 0.75f));

        assertEquals(0L, HeatTransferMath.computeSourceHeatConsumed(0L, 10L, 0.7f));
        assertEquals(0L, HeatTransferMath.computeSourceHeatConsumed(5L, 0L, 0.7f));
        assertEquals(0L, HeatTransferMath.computeSourceHeatConsumed(5L, 10L, 0.0f));
        assertEquals(7L, HeatTransferMath.computeSourceHeatConsumed(7L, 10L, 1.0f));
        assertEquals(10L, HeatTransferMath.computeSourceHeatConsumed(15L, 10L, 1.0f));
        assertEquals(10L, HeatTransferMath.computeSourceHeatConsumed(7L, 10L, 0.7f));

        long largeAccepted = 100_000_001L;
        assertEquals(200_000_002L, HeatTransferMath.computeSourceHeatConsumed(largeAccepted, 300_000_000L, 0.5f));
    }

    @Test
    void computesConductorBlockLightLevelBoundaries() {
        assertEquals(0, HeatTransferMath.computeLightValue(293));
        assertEquals(0, HeatTransferMath.computeLightValue(500));
        assertEquals(0, HeatTransferMath.computeLightValue(599));
        assertEquals(1, HeatTransferMath.computeLightValue(600));
        assertEquals(1, HeatTransferMath.computeLightValue(699));
        assertEquals(2, HeatTransferMath.computeLightValue(700));
        assertEquals(5, HeatTransferMath.computeLightValue(1000));
        assertEquals(14, HeatTransferMath.computeLightValue(1999));
        assertEquals(15, HeatTransferMath.computeLightValue(2000));
        assertEquals(15, HeatTransferMath.computeLightValue(4000));
    }
}
