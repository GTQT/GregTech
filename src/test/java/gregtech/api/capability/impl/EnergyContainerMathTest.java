package gregtech.api.capability.impl;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnergyContainerMathTest {

    private static final BigInteger MIN_LONG = BigInteger.valueOf(Long.MIN_VALUE);
    private static final BigInteger MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);

    @Property(tries = 200)
    void saturatingAddMatchesBigIntegerClamp(@ForAll long a, @ForAll long b) {
        BigInteger exact = BigInteger.valueOf(a).add(BigInteger.valueOf(b));
        long expected = exact.compareTo(MAX_LONG) > 0 ? Long.MAX_VALUE :
                exact.compareTo(MIN_LONG) < 0 ? Long.MIN_VALUE : exact.longValue();
        assertEquals(expected, EnergyContainerMath.saturatingAdd(a, b));
    }

    @Property(tries = 200)
    void saturatingMultiplyMatchesBigIntegerClamp(@ForAll long a, @ForAll long b) {
        BigInteger exact = BigInteger.valueOf(a).multiply(BigInteger.valueOf(b));
        long expected = exact.compareTo(MAX_LONG) > 0 ? Long.MAX_VALUE :
                exact.compareTo(MIN_LONG) < 0 ? Long.MIN_VALUE : exact.longValue();
        assertEquals(expected, EnergyContainerMath.saturatingMultiply(a, b));
    }

    @Property(tries = 200)
    void computeHeatAfterChangeAlwaysStaysWithinZeroAndCapacity(
            @ForAll long oldHeat, @ForAll long delta, @ForAll long cap) {
        long result = EnergyContainerMath.computeHeatAfterChange(oldHeat, delta, cap);
        long upper = Math.max(0L, cap);
        assertTrue(result >= 0L && result <= upper);
    }

    @Test
    void boundaryChecksForSpaceFractionAndAmbientTemp() {
        assertEquals(0L, EnergyContainerMath.clampStored(-5L, 100L));
        assertEquals(0L, EnergyContainerMath.clampStored(50L, 0L));
        assertEquals(100L, EnergyContainerMath.clampStored(150L, 100L));
        assertEquals(60L, EnergyContainerMath.availableSpace(40L, 100L));
        assertEquals(0L, EnergyContainerMath.availableSpace(120L, 100L));
        assertEquals(0.0D, EnergyContainerMath.chargeFraction(50L, 0L));
        assertEquals(0.0D, EnergyContainerMath.chargeFraction(-5L, 100L));
        assertEquals(0.5D, EnergyContainerMath.chargeFraction(50L, 100L));
        assertEquals(1.0D, EnergyContainerMath.chargeFraction(150L, 100L));
        assertEquals(293, EnergyContainerMath.ambientTemperature(100));
        assertEquals(1500, EnergyContainerMath.ambientTemperature(1500));
    }

    @Test
    void saturatingMultiplyAndFeCapCoverOverflowAndNonPositiveInputs() {
        assertEquals(0L, EnergyContainerMath.saturatingMultiply(0L, 5L));
        assertEquals(0L, EnergyContainerMath.saturatingMultiply(5L, 0L));
        assertEquals(Long.MAX_VALUE, EnergyContainerMath.saturatingMultiply(Long.MIN_VALUE, -1L));
        assertEquals(Long.MAX_VALUE, EnergyContainerMath.saturatingMultiply(-1L, Long.MIN_VALUE));
        assertEquals(Long.MIN_VALUE, EnergyContainerMath.saturatingMultiply(Long.MIN_VALUE, 2L));
        assertEquals(Long.MIN_VALUE, EnergyContainerMath.saturatingMultiply(2L, Long.MIN_VALUE));
        assertEquals(Long.MAX_VALUE, EnergyContainerMath.saturatingMultiply(Long.MAX_VALUE, 2L));
        assertEquals(Long.MIN_VALUE, EnergyContainerMath.saturatingMultiply(Long.MAX_VALUE, -2L));
        assertEquals(0L, EnergyContainerMath.computeFeInsertCap(50L, 0L, 32L));
        assertEquals(0L, EnergyContainerMath.computeFeInsertCap(0L, 100L, 32L));
        assertEquals(0L, EnergyContainerMath.computeFeInsertCap(-5L, 100L, 32L));
        assertEquals(0L, EnergyContainerMath.computeFeInsertCap(90L, 100L, 0L));
        assertEquals(20L, EnergyContainerMath.computeFeInsertCap(20L, 100L, 32L));
        assertEquals(32L, EnergyContainerMath.computeFeInsertCap(90L, 100L, 32L));
    }

    @Test
    void acceptedAmpsAndNegativeAmpsRejectNonPositiveBounds() {
        assertEquals(0L, EnergyContainerMath.computeAcceptedAmps(0L, 32L, 4L, 4L));
        assertEquals(0L, EnergyContainerMath.computeAcceptedAmps(31L, 32L, 4L, 4L));
        assertEquals(0L, EnergyContainerMath.computeAcceptedAmps(100L, 0L, 4L, 1L));
        assertEquals(0L, EnergyContainerMath.computeAcceptedAmps(100L, 32L, 0L, 4L));
        assertEquals(0L, EnergyContainerMath.computeAcceptedAmps(100L, 32L, 4L, 0L));
        assertEquals(2L, EnergyContainerMath.computeAcceptedAmps(100L, 32L, 2L, 4L));
        assertEquals(1L, EnergyContainerMath.computeAcceptedAmps(100L, 32L, 4L, 1L));
        assertEquals(0L, EnergyContainerMath.negativeAmps(10L, 32L));
        assertEquals(0L, EnergyContainerMath.negativeAmps(-100L, 0L));
        assertEquals(0L, EnergyContainerMath.negativeAmps(-100L, -32L));
        assertEquals(0L, EnergyContainerMath.negativeAmps(-10L, 32L));
        assertEquals(3L, EnergyContainerMath.negativeAmps(-100L, 32L));
        assertEquals(Long.MAX_VALUE, EnergyContainerMath.negativeAmps(Long.MIN_VALUE, 1L));
    }
}
