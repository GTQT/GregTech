package gregtech.common.metatileentities.multi.multiblockpart;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HatchTierConfigMathTest {

    @Test
    void accelerateDefaultsClampAndLoad() {
        assertEquals(52, HatchTierConfigMath.defaultMinPercentage(0));
        assertEquals(50, HatchTierConfigMath.defaultMinPercentage(1));
        assertEquals(48, HatchTierConfigMath.defaultMinPercentage(2));
        assertEquals(24, HatchTierConfigMath.defaultMinPercentage(14));
        assertEquals(50, HatchTierConfigMath.clampPercentage(10, 50));
        assertEquals(50, HatchTierConfigMath.clampPercentage(50, 50));
        assertEquals(75, HatchTierConfigMath.clampPercentage(75, 50));
        assertEquals(100, HatchTierConfigMath.clampPercentage(100, 50));
        assertEquals(100, HatchTierConfigMath.clampPercentage(120, 50));
        assertEquals(110, HatchTierConfigMath.clampPercentage(80, 110));
        assertEquals(40, HatchTierConfigMath.loadPercentage(false, 0, 40));
        assertEquals(40, HatchTierConfigMath.loadPercentage(true, 10, 40));
        assertEquals(65, HatchTierConfigMath.loadPercentage(true, 65, 40));
        assertEquals(100, HatchTierConfigMath.loadPercentage(true, 150, 40));
    }

    @Test
    void overclockDefaultsClampAndLoad() {
        assertEquals(2, HatchTierConfigMath.defaultMaxDivisor(8));
        assertEquals(3, HatchTierConfigMath.defaultMaxDivisor(9));
        assertEquals(8, HatchTierConfigMath.defaultMaxDivisor(14));
        assertEquals(2, HatchTierConfigMath.clampDivisor(0, 8));
        assertEquals(2, HatchTierConfigMath.clampDivisor(2, 8));
        assertEquals(5, HatchTierConfigMath.clampDivisor(5, 8));
        assertEquals(8, HatchTierConfigMath.clampDivisor(8, 8));
        assertEquals(8, HatchTierConfigMath.clampDivisor(12, 8));
        assertEquals(2, HatchTierConfigMath.clampDivisor(5, 1));
        assertEquals(8, HatchTierConfigMath.loadDivisor(false, 0, 8));
        assertEquals(2, HatchTierConfigMath.loadDivisor(true, 0, 8));
        assertEquals(4, HatchTierConfigMath.loadDivisor(true, 4, 8));
        assertEquals(8, HatchTierConfigMath.loadDivisor(true, 99, 8));
    }

    @Test
    void parallelDefaultsClampAndLoad() {
        assertEquals(1, HatchTierConfigMath.defaultMaxParallel(-1));
        assertEquals(1, HatchTierConfigMath.defaultMaxParallel(0));
        assertEquals(4, HatchTierConfigMath.defaultMaxParallel(1));
        assertEquals(16, HatchTierConfigMath.defaultMaxParallel(2));
        assertEquals(268_435_456, HatchTierConfigMath.defaultMaxParallel(14));
        assertEquals(1_073_741_824, HatchTierConfigMath.defaultMaxParallel(15));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.defaultMaxParallel(16));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.defaultMaxParallel(40));
        assertEquals(1, HatchTierConfigMath.clampParallel(0, 16));
        assertEquals(8, HatchTierConfigMath.clampParallel(8, 16));
        assertEquals(16, HatchTierConfigMath.clampParallel(32, 16));
        assertEquals(16, HatchTierConfigMath.loadParallel(false, 0, 16));
        assertEquals(1, HatchTierConfigMath.loadParallel(true, -5, 16));
        assertEquals(9, HatchTierConfigMath.loadParallel(true, 9, 16));
    }

    @Test
    void threadDefaultsClampAndLoad() {
        assertEquals(1, HatchTierConfigMath.defaultMaxThread(-1));
        assertEquals(1, HatchTierConfigMath.defaultMaxThread(0));
        assertEquals(2, HatchTierConfigMath.defaultMaxThread(1));
        assertEquals(16, HatchTierConfigMath.defaultMaxThread(4));
        assertEquals(1_073_741_824, HatchTierConfigMath.defaultMaxThread(30));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.defaultMaxThread(31));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.defaultMaxThread(63));
        assertEquals(1, HatchTierConfigMath.clampThread(0, 32));
        assertEquals(1, HatchTierConfigMath.clampThread(1, 32));
        assertEquals(12, HatchTierConfigMath.clampThread(12, 32));
        assertEquals(32, HatchTierConfigMath.clampThread(64, 32));
        assertEquals(32, HatchTierConfigMath.loadThread(false, 0, 32));
        assertEquals(1, HatchTierConfigMath.loadThread(true, 0, 32));
        assertEquals(7, HatchTierConfigMath.loadThread(true, 7, 32));
    }

    @Test
    void energyHatchCapacityHandlesZeroAndSaturation() {
        assertEquals(0L, HatchTierConfigMath.energyHatchCapacity(0L, 4, false));
        assertEquals(0L, HatchTierConfigMath.energyHatchCapacity(-32L, 4, true));
        assertEquals(0L, HatchTierConfigMath.energyHatchCapacity(32L, 0, false));
        assertEquals(0L, HatchTierConfigMath.energyHatchCapacity(32L, -2, true));
        assertEquals(512L, HatchTierConfigMath.energyHatchCapacity(32L, 1, false));
        assertEquals(1024L, HatchTierConfigMath.energyHatchCapacity(32L, 2, false));
        assertEquals(2048L, HatchTierConfigMath.energyHatchCapacity(32L, 1, true));
        assertEquals(8192L, HatchTierConfigMath.energyHatchCapacity(32L, 4, true));
        assertEquals(Long.MAX_VALUE, HatchTierConfigMath.energyHatchCapacity(Long.MAX_VALUE / 8L, 1, true));
        assertEquals(Long.MAX_VALUE, HatchTierConfigMath.energyHatchCapacity(Long.MAX_VALUE / 64L, 4, true));
    }

    @Test
    void energyVoltageAndAmperageClampAndLoad() {
        assertEquals(1L, HatchTierConfigMath.clampVoltage(0L, 512L));
        assertEquals(1L, HatchTierConfigMath.clampVoltage(1L, 512L));
        assertEquals(128L, HatchTierConfigMath.clampVoltage(128L, 512L));
        assertEquals(512L, HatchTierConfigMath.clampVoltage(999L, 512L));
        assertEquals(512L, HatchTierConfigMath.loadVoltage(false, 0L, 512L));
        assertEquals(1L, HatchTierConfigMath.loadVoltage(true, 0L, 512L));
        assertEquals(256L, HatchTierConfigMath.loadVoltage(true, 256L, 512L));
        assertEquals(1, HatchTierConfigMath.clampAmperage(0, 16));
        assertEquals(1, HatchTierConfigMath.clampAmperage(1, 16));
        assertEquals(4, HatchTierConfigMath.clampAmperage(4, 16));
        assertEquals(16, HatchTierConfigMath.clampAmperage(64, 16));
        assertEquals(16, HatchTierConfigMath.loadAmperage(false, 0, 16));
        assertEquals(1, HatchTierConfigMath.loadAmperage(true, -3, 16));
        assertEquals(8, HatchTierConfigMath.loadAmperage(true, 8, 16));
    }

    @Test
    void heatSensorSignalClampsAndInvertsWithoutOverflow() {
        assertEquals(15, HatchTierConfigMath.heatSensorSignal(Integer.MIN_VALUE, false));
        assertEquals(0, HatchTierConfigMath.heatSensorSignal(Integer.MIN_VALUE, true));
        assertEquals(15, HatchTierConfigMath.heatSensorSignal(173, false));
        assertEquals(0, HatchTierConfigMath.heatSensorSignal(173, true));
        assertEquals(15, HatchTierConfigMath.heatSensorSignal(373, false));
        assertEquals(0, HatchTierConfigMath.heatSensorSignal(373, true));
        assertEquals(15, HatchTierConfigMath.heatSensorSignal(572, false));
        assertEquals(14, HatchTierConfigMath.heatSensorSignal(573, false));
        assertEquals(1, HatchTierConfigMath.heatSensorSignal(573, true));
        assertEquals(0, HatchTierConfigMath.heatSensorSignal(3373, false));
        assertEquals(15, HatchTierConfigMath.heatSensorSignal(3373, true));
        assertEquals(0, HatchTierConfigMath.heatSensorSignal(Integer.MAX_VALUE, false));
        assertEquals(15, HatchTierConfigMath.heatSensorSignal(Integer.MAX_VALUE, true));
    }

    @Test
    void fuelDepletionRatioAndThresholdBoundaries() {
        assertEquals(0.0D, HatchTierConfigMath.fuelDepletionRatio(10.0D, 0.0D, false, 0.0D, 1.0D), 1e-9);
        assertEquals(0.0D, HatchTierConfigMath.fuelDepletionRatio(10.0D, -4.0D, true, 1.0D, 1.0D), 1e-9);
        assertEquals(0.0D, HatchTierConfigMath.fuelDepletionRatio(10.0D, Double.NaN, false, 0.0D, 1.0D), 1e-9);
        assertEquals(0.0D,
                HatchTierConfigMath.fuelDepletionRatio(10.0D, Double.POSITIVE_INFINITY, false, 0.0D, 1.0D), 1e-9);
        assertEquals(0.75D, HatchTierConfigMath.fuelDepletionRatio(25.0D, 100.0D, false, 50.0D, 2.0D), 1e-9);
        assertEquals(0.50D, HatchTierConfigMath.fuelDepletionRatio(80.0D, 100.0D, true, 15.0D, 2.0D), 1e-9);
        assertTrue(HatchTierConfigMath.isFuelDepleted(19.0D, 10.0D, 2.0D));
        assertTrue(HatchTierConfigMath.isFuelDepleted(20.0D, 10.0D, 2.0D));
        assertFalse(HatchTierConfigMath.isFuelDepleted(20.1D, 10.0D, 2.0D));
    }
}
