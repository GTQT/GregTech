package gregtech.common.metatileentities.electric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectricMachineHelperPowerAndRangeTest {

    @ParameterizedTest
    @CsvSource({
            "-10, 4, 0",
            "0, 4, 0",
            "2, 4, 2",
            "3, 4, 3",
            "4, 4, 3",
            "99, 4, 3",
            "2, 0, 0",
            "2, -3, 0"
    })
    void clampAmpIndexEnforcesValidBounds(int index, int length, int expected) {
        int actual = ElectricMachineHelper.clampAmpIndex(index, length);
        assertEquals(expected, actual);
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0, 0",
            "0, 1, 0",
            "0, 4, 1",
            "2, 4, 3",
            "3, 4, 0",
            "-5, 4, 1",
            "99, 4, 0",
            "2147483647, 4, 0"
    })
    void nextAmpIndexWrapsSafely(int current, int length, int expected) {
        int actual = ElectricMachineHelper.nextAmpIndex(current, length);
        assertEquals(expected, actual);
    }

    @Test
    void computeTransformerBufferCapacityHandlesBoundariesAndOverflow() {
        assertEquals(0L, ElectricMachineHelper.computeTransformerBufferCapacity(0L, 4));
        assertEquals(0L, ElectricMachineHelper.computeTransformerBufferCapacity(-32L, 4));
        assertEquals(0L, ElectricMachineHelper.computeTransformerBufferCapacity(32L, 0));
        assertEquals(0L, ElectricMachineHelper.computeTransformerBufferCapacity(32L, -2));
        assertEquals(1024L, ElectricMachineHelper.computeTransformerBufferCapacity(32L, 4));
        long exactEighth = Long.MAX_VALUE / 8L;
        assertEquals(exactEighth * 8L, ElectricMachineHelper.computeTransformerBufferCapacity(exactEighth, 1));
        assertEquals(Long.MAX_VALUE, ElectricMachineHelper.computeTransformerBufferCapacity(exactEighth + 1L, 1));
        assertEquals(Long.MAX_VALUE, ElectricMachineHelper.computeTransformerBufferCapacity(Long.MAX_VALUE / 16L, 4));
    }

    @Test
    void computeHighSideVoltageHandlesNonPositiveAndOverflow() {
        assertEquals(0L, ElectricMachineHelper.computeHighSideVoltage(0L));
        assertEquals(0L, ElectricMachineHelper.computeHighSideVoltage(-8L));
        assertEquals(128L, ElectricMachineHelper.computeHighSideVoltage(32L));
        long exactQuarter = Long.MAX_VALUE / 4L;
        assertEquals(exactQuarter * 4L, ElectricMachineHelper.computeHighSideVoltage(exactQuarter));
        assertEquals(Long.MAX_VALUE, ElectricMachineHelper.computeHighSideVoltage(exactQuarter + 1L));
    }

    @ParameterizedTest
    @CsvSource({
            "0, 16, 1",
            "-4, 16, 1",
            "1, 16, 1",
            "3, 16, 2",
            "8, 16, 8",
            "15, 16, 8",
            "64, 16, 16",
            "8, 1, 1",
            "8, 0, 1",
            "12, 12, 8"
    })
    void normalizeDiodeAmpsClampsToPowerOfTwoWithinMax(int amps, int maxAmps, int expected) {
        int actual = ElectricMachineHelper.normalizeDiodeAmps(amps, maxAmps);
        assertEquals(expected, actual);
    }

    @Test
    void nextDiodeAmpsCyclesWithoutZeroStuckOrOverflow() {
        assertEquals(1, ElectricMachineHelper.nextDiodeAmps(1, 0));
        assertEquals(1, ElectricMachineHelper.nextDiodeAmps(1, 1));
        assertEquals(2, ElectricMachineHelper.nextDiodeAmps(0, 16));
        assertEquals(4, ElectricMachineHelper.nextDiodeAmps(2, 16));
        assertEquals(16, ElectricMachineHelper.nextDiodeAmps(8, 16));
        assertEquals(1, ElectricMachineHelper.nextDiodeAmps(16, 16));
        assertEquals(1, ElectricMachineHelper.nextDiodeAmps(8, 12));
        int halfMax = 1 << 29;
        assertEquals(1 << 30, ElectricMachineHelper.nextDiodeAmps(halfMax, Integer.MAX_VALUE));
        assertEquals(1, ElectricMachineHelper.nextDiodeAmps(1 << 30, Integer.MAX_VALUE));
    }

    @Test
    void acceleratorSpeedLimitAndYBoundsMatchExactContract() {
        assertEquals(1, ElectricMachineHelper.computeAcceleratorSpeed(-1));
        assertEquals(1, ElectricMachineHelper.computeAcceleratorSpeed(0));
        assertEquals(2, ElectricMachineHelper.computeAcceleratorSpeed(1));
        assertEquals(16384, ElectricMachineHelper.computeAcceleratorSpeed(14));
        assertEquals(1 << 29, ElectricMachineHelper.computeAcceleratorSpeed(29));
        assertEquals(1 << 30, ElectricMachineHelper.computeAcceleratorSpeed(30));
        assertEquals(1 << 30, ElectricMachineHelper.computeAcceleratorSpeed(31));
        assertEquals(1, ElectricMachineHelper.computeAcceleratorSuccessLimit(0));
        assertEquals(27, ElectricMachineHelper.computeAcceleratorSuccessLimit(3));
        assertEquals(2744, ElectricMachineHelper.computeAcceleratorSuccessLimit(14));
        assertEquals(2744, ElectricMachineHelper.computeAcceleratorSuccessLimit(20));
        assertFalse(ElectricMachineHelper.isValidAccelerationY(-1, 256));
        assertTrue(ElectricMachineHelper.isValidAccelerationY(0, 256));
        assertTrue(ElectricMachineHelper.isValidAccelerationY(255, 256));
        assertFalse(ElectricMachineHelper.isValidAccelerationY(256, 256));
    }

    @Test
    void teleporterRangeAndWithinRangeGuardBoundaries() {
        assertEquals(8, ElectricMachineHelper.calculateTeleporterRange(0));
        assertEquals(8, ElectricMachineHelper.calculateTeleporterRange(-2));
        assertEquals(16, ElectricMachineHelper.calculateTeleporterRange(1));
        assertEquals(32, ElectricMachineHelper.calculateTeleporterRange(2));
        assertEquals(1 << 30, ElectricMachineHelper.calculateTeleporterRange(27));
        assertEquals(Integer.MAX_VALUE, ElectricMachineHelper.calculateTeleporterRange(28));
        assertTrue(ElectricMachineHelper.isWithinRange(0.0D, 16));
        assertTrue(ElectricMachineHelper.isWithinRange(16.0D, 16));
        assertFalse(ElectricMachineHelper.isWithinRange(16.01D, 16));
        assertFalse(ElectricMachineHelper.isWithinRange(-0.01D, 16));
        assertFalse(ElectricMachineHelper.isWithinRange(Double.NaN, 16));
        assertFalse(ElectricMachineHelper.isWithinRange(Double.POSITIVE_INFINITY, 16));
    }

    @Test
    void teleporterEuCostPreventsOverflowAndHandlesSpecialInputs() {
        assertEquals(0, ElectricMachineHelper.calculateTeleporterEuCost(32.0D, 0));
        assertEquals(0, ElectricMachineHelper.calculateTeleporterEuCost(32.0D, -5));
        assertEquals(30, ElectricMachineHelper.calculateTeleporterEuCost(-10.0D, 30));
        assertEquals(30, ElectricMachineHelper.calculateTeleporterEuCost(0.0D, 30));
        assertEquals(30, ElectricMachineHelper.calculateTeleporterEuCost(15.9D, 30));
        assertEquals(60, ElectricMachineHelper.calculateTeleporterEuCost(32.0D, 30));
        assertEquals(Integer.MAX_VALUE, ElectricMachineHelper.calculateTeleporterEuCost(Double.NaN, 30));
        assertEquals(Integer.MAX_VALUE, ElectricMachineHelper.calculateTeleporterEuCost(Double.POSITIVE_INFINITY, 30));
        assertEquals(Integer.MAX_VALUE, ElectricMachineHelper.calculateTeleporterEuCost(1.0E12D, 30));
        int nearMaxSteps = Integer.MAX_VALUE / 30;
        assertEquals(nearMaxSteps * 30, ElectricMachineHelper.calculateTeleporterEuCost(nearMaxSteps * 16.0D, 30));
        assertEquals(Integer.MAX_VALUE, ElectricMachineHelper.calculateTeleporterEuCost(
                ((double) Integer.MAX_VALUE / 30.0D) * 16.0D, 30));
    }
}
