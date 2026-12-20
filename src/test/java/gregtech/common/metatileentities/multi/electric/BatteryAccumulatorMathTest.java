package gregtech.common.metatileentities.multi.electric;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BatteryAccumulatorMathTest {

    @Test
    void computeEuForAmountAvoidsOverflowAndGuardsNonPositive() {
        assertEquals(0L, BatteryAccumulatorMath.computeEuForAmount(0L, 1_000));
        assertEquals(0L, BatteryAccumulatorMath.computeEuForAmount(-1_000L, 1_000));
        assertEquals(0L, BatteryAccumulatorMath.computeEuForAmount(2_000_000L, 0));
        assertEquals(0L, BatteryAccumulatorMath.computeEuForAmount(2_000_000L, -5));
        assertEquals(1_000_000L, BatteryAccumulatorMath.computeEuForAmount(2_000_000L, 500));
        assertEquals(32_000_000_000_000_000L,
                BatteryAccumulatorMath.computeEuForAmount(32_000_000_000L, 1_000_000_000));
        assertEquals(Long.MAX_VALUE, BatteryAccumulatorMath.computeEuForAmount(Long.MAX_VALUE, 1_000));
        assertEquals(Long.MAX_VALUE, BatteryAccumulatorMath.computeEuForAmount(Long.MAX_VALUE, 1_001));
    }

    @Test
    void computeAmountForEuAvoidsOverflowAndClampsToIntMax() {
        assertEquals(0, BatteryAccumulatorMath.computeAmountForEu(0L, 1_000L));
        assertEquals(0, BatteryAccumulatorMath.computeAmountForEu(-500L, 1_000L));
        assertEquals(0, BatteryAccumulatorMath.computeAmountForEu(2_000_000L, 0L));
        assertEquals(0, BatteryAccumulatorMath.computeAmountForEu(2_000_000L, -10L));
        assertEquals(500, BatteryAccumulatorMath.computeAmountForEu(2_000_000L, 1_000_000L));
        assertEquals(312_500_000,
                BatteryAccumulatorMath.computeAmountForEu(32_000_000_000L, 10_000_000_000_000_000L));
        assertEquals(Integer.MAX_VALUE,
                BatteryAccumulatorMath.computeAmountForEu(1_000L, Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE,
                BatteryAccumulatorMath.computeAmountForEu(1_000L, (long) Integer.MAX_VALUE + 1L));
    }

    @Test
    void chargeAndDischargeEuPerMbValidateLossAndBoundaries() {
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEuNeededPerMb(999L, 0.1));
        assertEquals(1L, BatteryAccumulatorMath.computeChargeEuNeededPerMb(1_000L, 0.0));
        assertEquals(2_222L, BatteryAccumulatorMath.computeChargeEuNeededPerMb(2_000_000L, 0.10));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEuNeededPerMb(2_000_000L, -0.01));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEuNeededPerMb(2_000_000L, 1.0));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEuNeededPerMb(2_000_000L, Double.NaN));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEuNeededPerMb(2_000_000L, Double.POSITIVE_INFINITY));
        assertEquals(Long.MAX_VALUE, BatteryAccumulatorMath.computeChargeEuNeededPerMb(Long.MAX_VALUE, 0.9999));

        assertEquals(0L, BatteryAccumulatorMath.computeDischargeEuPerMb(999L, 0.1));
        assertEquals(1L, BatteryAccumulatorMath.computeDischargeEuPerMb(1_000L, 0.0));
        assertEquals(1_800L, BatteryAccumulatorMath.computeDischargeEuPerMb(2_000_000L, 0.10));
        assertEquals(0L, BatteryAccumulatorMath.computeDischargeEuPerMb(2_000_000L, -0.01));
        assertEquals(0L, BatteryAccumulatorMath.computeDischargeEuPerMb(2_000_000L, 1.0));
        assertEquals(0L, BatteryAccumulatorMath.computeDischargeEuPerMb(2_000_000L, Double.NaN));
    }

    @Test
    void computeChargeEnergyToDrawHandlesLimitsOverflowAndProgress() {
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEnergyToDraw(0L, 100L, 4L, 10, 100L, 0L));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEnergyToDraw(500L, 0L, 4L, 10, 100L, 0L));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEnergyToDraw(500L, 100L, 0L, 10, 100L, 0L));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEnergyToDraw(500L, 100L, 4L, 0, 100L, 0L));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEnergyToDraw(500L, 100L, 4L, 10, 0L, 0L));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEnergyToDraw(500L, 100L, 4L, 2, 100L, 200L));
        assertEquals(0L, BatteryAccumulatorMath.computeChargeEnergyToDraw(500L, 100L, 4L, 2, 100L, 250L));
        assertEquals(150L, BatteryAccumulatorMath.computeChargeEnergyToDraw(500L, 100L, 4L, 2, 100L, 50L));
        assertEquals(400L, BatteryAccumulatorMath.computeChargeEnergyToDraw(500L, 100L, 4L, 10, 100L, 0L));
        assertEquals(250L, BatteryAccumulatorMath.computeChargeEnergyToDraw(250L, 100L, 4L, 10, 100L, 0L));
        assertEquals(200L, BatteryAccumulatorMath.computeChargeEnergyToDraw(500L, 1_000L, 1L, 2, 100L, -100L));
        assertEquals(50L, BatteryAccumulatorMath.computeChargeEnergyToDraw(
                Long.MAX_VALUE, Long.MAX_VALUE, 4L, Integer.MAX_VALUE, 32_000_000_000L, Long.MAX_VALUE - 50L));
    }

    @Test
    void computeDischargeMbAndTotalEuHandleLimitsAndSaturation() {
        assertEquals(0, BatteryAccumulatorMath.computeDischargeMbToProcess(100L, 4L, 1_000L, 0L, 0L));
        assertEquals(0, BatteryAccumulatorMath.computeDischargeMbToProcess(100L, 4L, 1_000L, 1_000L, 100L));
        assertEquals(0, BatteryAccumulatorMath.computeDischargeMbToProcess(100L, 4L, 1_000L, 1_200L, 100L));
        assertEquals(0, BatteryAccumulatorMath.computeDischargeMbToProcess(100L, 4L, -5L, -10L, 100L));
        assertEquals(0, BatteryAccumulatorMath.computeDischargeMbToProcess(0L, 4L, 1_000L, 0L, 100L));
        assertEquals(4, BatteryAccumulatorMath.computeDischargeMbToProcess(100L, 4L, 1_000L, 0L, 100L));
        assertEquals(3, BatteryAccumulatorMath.computeDischargeMbToProcess(100L, 10L, 1_000L, 650L, 100L));
        assertEquals(10, BatteryAccumulatorMath.computeDischargeMbToProcess(100L, 20L, 1_000L, -100L, 100L));
        assertEquals(Integer.MAX_VALUE,
                BatteryAccumulatorMath.computeDischargeMbToProcess(Long.MAX_VALUE, 2L, Long.MAX_VALUE, 0L, 1L));

        assertEquals(0L, BatteryAccumulatorMath.computeTotalDischargeEu(0L, 10));
        assertEquals(0L, BatteryAccumulatorMath.computeTotalDischargeEu(10L, -2));
        long exactBoundary = Long.MAX_VALUE / 3L;
        assertEquals(exactBoundary * 3L, BatteryAccumulatorMath.computeTotalDischargeEu(exactBoundary, 3));
        assertEquals(Long.MAX_VALUE, BatteryAccumulatorMath.computeTotalDischargeEu(exactBoundary + 1L, 3));
    }

    @Test
    void progressRatioAndRoundTripEfficiencyClampInvalidInputs() {
        assertEquals(0.0, BatteryAccumulatorMath.computeChargeProgressRatio(50L, 0L));
        assertEquals(0.0, BatteryAccumulatorMath.computeChargeProgressRatio(50L, -10L));
        assertEquals(0.0, BatteryAccumulatorMath.computeChargeProgressRatio(0L, 100L));
        assertEquals(0.0, BatteryAccumulatorMath.computeChargeProgressRatio(-5L, 100L));
        assertEquals(0.25, BatteryAccumulatorMath.computeChargeProgressRatio(25L, 100L), 1e-12);
        assertEquals(1.0, BatteryAccumulatorMath.computeChargeProgressRatio(100L, 100L), 1e-12);
        assertEquals(1.0, BatteryAccumulatorMath.computeChargeProgressRatio(150L, 100L), 1e-12);

        assertEquals(100.0, BatteryAccumulatorMath.computeRoundTripEfficiencyPercent(0.0), 1e-12);
        assertEquals(81.0, BatteryAccumulatorMath.computeRoundTripEfficiencyPercent(0.10), 1e-12);
        assertEquals(25.0, BatteryAccumulatorMath.computeRoundTripEfficiencyPercent(0.50), 1e-12);
        assertEquals(0.0, BatteryAccumulatorMath.computeRoundTripEfficiencyPercent(-0.01));
        assertEquals(0.0, BatteryAccumulatorMath.computeRoundTripEfficiencyPercent(1.0));
        assertEquals(0.0, BatteryAccumulatorMath.computeRoundTripEfficiencyPercent(Double.NaN));
    }
}
