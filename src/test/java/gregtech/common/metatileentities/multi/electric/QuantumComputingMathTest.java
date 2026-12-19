package gregtech.common.metatileentities.multi.electric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuantumComputingMathTest {

    @ParameterizedTest
    @CsvSource({
            "-4, 1",
            "0, 1",
            "6, 1",
            "8, 2",
            "14, 3",
            "20, 4",
            "26, 5",
            "40, 5"
    })
    void maxUncertaintyModeClampsToOneThroughFive(int rackCount, int expectedMode) {
        int actual = QuantumComputingMath.computeMaxUncertaintyMode(rackCount);
        assertEquals(expectedMode, actual);
        int floorCheck = QuantumComputingMath.computeMaxUncertaintyMode(Integer.MIN_VALUE / 4);
        assertEquals(1, floorCheck);
        int ceilCheck = QuantumComputingMath.computeMaxUncertaintyMode(100);
        assertEquals(5, ceilCheck);
        assertEquals(1, QuantumComputingMath.computeMaxUncertaintyMode(7));
        assertEquals(2, QuantumComputingMath.computeMaxUncertaintyMode(13));
    }

    @Test
    void allocateCWUtGuardsNonPositiveOverflowAndMidTickDamage() {
        assertEquals(0, QuantumComputingMath.computeAllocatedCWUt(10, 0, 0));
        assertEquals(0, QuantumComputingMath.computeAllocatedCWUt(10, 0, -5));
        assertEquals(0, QuantumComputingMath.computeAllocatedCWUt(10, 10, 5));
        assertEquals(0, QuantumComputingMath.computeAllocatedCWUt(10, 15, 5));
        assertEquals(4, QuantumComputingMath.computeAllocatedCWUt(10, 6, 7));
        assertEquals(3, QuantumComputingMath.computeAllocatedCWUt(10, 6, 3));
        assertEquals(0, QuantumComputingMath.computeAllocatedCWUt(0, 0, 5));
        assertEquals(5, QuantumComputingMath.computeAllocatedCWUt(Integer.MAX_VALUE, -1, 5));
        assertEquals(10, QuantumComputingMath.computeAllocatedCWUt(10, -2, 10));
        assertEquals(0, QuantumComputingMath.computeAllocatedCWUt(-1, -1, 5));
    }

    @Test
    void currentEUtScalesLinearlyCapsAtMaxAndAvoidsLongOverflow() {
        assertEquals(100L, QuantumComputingMath.computeCurrentEUt(100L, 100L, 5, 10));
        assertEquals(50L, QuantumComputingMath.computeCurrentEUt(100L, 50L, 5, 10));
        assertEquals(100L, QuantumComputingMath.computeCurrentEUt(100L, 500L, 0, 10));
        assertEquals(100L, QuantumComputingMath.computeCurrentEUt(100L, 500L, -3, 10));
        assertEquals(100L, QuantumComputingMath.computeCurrentEUt(100L, 500L, 5, 0));
        assertEquals(300L, QuantumComputingMath.computeCurrentEUt(100L, 500L, 5, 10));
        assertEquals(500L, QuantumComputingMath.computeCurrentEUt(100L, 500L, 20, 10));
        assertEquals(0L, QuantumComputingMath.computeCurrentEUt(-50L, -10L, 5, 10));
        long bigMax = Long.MAX_VALUE;
        long half = QuantumComputingMath.computeCurrentEUt(1L, bigMax, 1, 2);
        assertEquals(bigMax / 2L + 1L, half);
        long overflowSafe = QuantumComputingMath.computeCurrentEUt(0L, bigMax, 2, 4);
        assertEquals(bigMax / 2L, overflowSafe);
    }

    @Test
    void maintenanceAdjustedEUtHandlesFlagsZeroAndOverflow() {
        assertEquals(0L, QuantumComputingMath.computeMaintenanceAdjustedEUt(0L, true, 5));
        assertEquals(0L, QuantumComputingMath.computeMaintenanceAdjustedEUt(-20L, true, 5));
        assertEquals(100L, QuantumComputingMath.computeMaintenanceAdjustedEUt(100L, false, 6));
        assertEquals(100L, QuantumComputingMath.computeMaintenanceAdjustedEUt(100L, true, 0));
        assertEquals(100L, QuantumComputingMath.computeMaintenanceAdjustedEUt(100L, true, -2));
        assertEquals(130L, QuantumComputingMath.computeMaintenanceAdjustedEUt(100L, true, 3));
        assertEquals(105L, QuantumComputingMath.computeMaintenanceAdjustedEUt(105L, true, 0));
        long nearMax = Long.MAX_VALUE - 10L;
        assertEquals(Long.MAX_VALUE, QuantumComputingMath.computeMaintenanceAdjustedEUt(nearMax, true, 2));
        long halfMax = Long.MAX_VALUE / 2L;
        assertEquals(Long.MAX_VALUE, QuantumComputingMath.computeMaintenanceAdjustedEUt(halfMax, true, 20));
        assertEquals(160L, QuantumComputingMath.computeMaintenanceAdjustedEUt(100L, true, 6));
    }

    @Test
    void temperatureIncreaseRoundsAndGuardsZeroNegativeAndOverflow() {
        assertEquals(0, QuantumComputingMath.computeTemperatureIncrease(0, 10, 10));
        assertEquals(0, QuantumComputingMath.computeTemperatureIncrease(-5, 10, 10));
        assertEquals(0, QuantumComputingMath.computeTemperatureIncrease(100, 0, 10));
        assertEquals(0, QuantumComputingMath.computeTemperatureIncrease(100, -2, 10));
        assertEquals(50, QuantumComputingMath.computeTemperatureIncrease(100, 5, 10));
        assertEquals(3, QuantumComputingMath.computeTemperatureIncrease(10, 1, 3));
        assertEquals(7, QuantumComputingMath.computeTemperatureIncrease(10, 2, 3));
        assertEquals(20, QuantumComputingMath.computeTemperatureIncrease(10, 2, 0));
        assertEquals(Integer.MAX_VALUE,
                QuantumComputingMath.computeTemperatureIncrease(Integer.MAX_VALUE, 10, 1));
    }

    @Test
    void qcActiveCoolantTempChangeHandlesNonePartialFullAndOverDrain() {
        assertEquals(20.0, QuantumComputingMath.computeQcActiveCoolantTempChange(20, 16, 64, 0), 1e-9);
        assertEquals(20.0, QuantumComputingMath.computeQcActiveCoolantTempChange(20, 16, 64, -5), 1e-9);
        assertEquals(20.0, QuantumComputingMath.computeQcActiveCoolantTempChange(20, 16, 0, 64), 1e-9);
        assertEquals(12.0, QuantumComputingMath.computeQcActiveCoolantTempChange(20, 16, 64, 32), 1e-9);
        assertEquals(4.0, QuantumComputingMath.computeQcActiveCoolantTempChange(20, 16, 64, 64), 1e-9);
        assertEquals(4.0, QuantumComputingMath.computeQcActiveCoolantTempChange(20, 16, 64, 96), 1e-9);
        assertEquals(-4.0, QuantumComputingMath.computeQcActiveCoolantTempChange(12, 16, 64, 64), 1e-9);
        assertEquals(16.0, QuantumComputingMath.computeQcActiveCoolantTempChange(20, 16, 64, 16), 1e-9);
    }

    @Test
    void hpcaTempChangeCombinesPassiveAndActiveCooling() {
        assertEquals(15.0, QuantumComputingMath.computeHpCaTempChange(20, 5, 0, 10, 10), 1e-9);
        assertEquals(15.0, QuantumComputingMath.computeHpCaTempChange(20, 5, 10, 0, 10), 1e-9);
        assertEquals(15.0, QuantumComputingMath.computeHpCaTempChange(20, 5, 10, 10, 0), 1e-9);
        assertEquals(15.0, QuantumComputingMath.computeHpCaTempChange(20, 5, 10, 10, -2), 1e-9);
        assertEquals(10.0, QuantumComputingMath.computeHpCaTempChange(20, 5, 10, 10, 5), 1e-9);
        assertEquals(5.0, QuantumComputingMath.computeHpCaTempChange(20, 5, 10, 10, 10), 1e-9);
        assertEquals(5.0, QuantumComputingMath.computeHpCaTempChange(20, 5, 10, 10, 20), 1e-9);
        assertEquals(-5.0, QuantumComputingMath.computeHpCaTempChange(10, 5, 10, 10, 10), 1e-9);
    }

    @Test
    void hpcaPartialCoolantDrainClampsToAtLeastOneAndGuardsInvalidInputs() {
        assertEquals(0, QuantumComputingMath.computeHpCaPartialCoolantDrain(0.0, 10, 100));
        assertEquals(0, QuantumComputingMath.computeHpCaPartialCoolantDrain(-5.0, 10, 100));
        assertEquals(0, QuantumComputingMath.computeHpCaPartialCoolantDrain(5.0, 0, 100));
        assertEquals(0, QuantumComputingMath.computeHpCaPartialCoolantDrain(5.0, 10, 0));
        assertEquals(1, QuantumComputingMath.computeHpCaPartialCoolantDrain(0.01, 100, 10));
        assertEquals(50, QuantumComputingMath.computeHpCaPartialCoolantDrain(5.0, 10, 100));
        assertEquals(100, QuantumComputingMath.computeHpCaPartialCoolantDrain(25.0, 10, 100));
        assertEquals(25, QuantumComputingMath.computeHpCaPartialCoolantDrain(2.5, 10, 100));
    }

    @Test
    void stepTemperatureClampsAtIdleAndGuardsNonFiniteValues() {
        assertEquals(200.0, QuantumComputingMath.stepTemperature(200.0, 0.0, 200.0), 1e-9);
        assertEquals(200.0, QuantumComputingMath.stepTemperature(205.0, -5.0, 200.0), 1e-9);
        assertEquals(200.0, QuantumComputingMath.stepTemperature(205.0, -10.0, 200.0), 1e-9);
        assertEquals(212.5, QuantumComputingMath.stepTemperature(200.0, 12.5, 200.0), 1e-9);
        assertEquals(200.0, QuantumComputingMath.stepTemperature(Double.NaN, 5.0, 200.0), 1e-9);
        assertEquals(200.0, QuantumComputingMath.stepTemperature(Double.POSITIVE_INFINITY, -1.0, 200.0), 1e-9);
        assertEquals(250.0, QuantumComputingMath.stepTemperature(250.0, Double.NaN, 200.0), 1e-9);
        assertEquals(200.0, QuantumComputingMath.stepTemperature(150.0, Double.NEGATIVE_INFINITY, 200.0), 1e-9);
    }

    @Test
    void computationProgressAvoidsNanAndClampsToUnitRange() {
        assertEquals(0.0, QuantumComputingMath.computeComputationProgress(10, 0), 1e-9);
        assertEquals(0.0, QuantumComputingMath.computeComputationProgress(10, -4), 1e-9);
        assertEquals(0.0, QuantumComputingMath.computeComputationProgress(0, 10), 1e-9);
        assertEquals(0.0, QuantumComputingMath.computeComputationProgress(-3, 10), 1e-9);
        assertEquals(0.25, QuantumComputingMath.computeComputationProgress(25, 100), 1e-9);
        assertEquals(1.0, QuantumComputingMath.computeComputationProgress(100, 100), 1e-9);
        assertEquals(1.0, QuantumComputingMath.computeComputationProgress(150, 100), 1e-9);
    }
}
