package gregtech.common.metatileentities.multi.electric;

import gregtech.common.covers.CoverDigitalInterface;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PowerSubstationStatsPropertyTest {

    @Property(tries = 250)
    void clampToNonNegativeLongIsMonotonicAndSaturatesCorrectly(
            @ForAll("wideBigIntegers") BigInteger a,
            @ForAll("wideBigIntegers") BigInteger b) {
        long clampedA = PowerSubstationStats.clampToNonNegativeLong(a);
        long clampedB = PowerSubstationStats.clampToNonNegativeLong(b);

        assertTrue(clampedA >= 0L);
        if (a.signum() <= 0) {
            assertEquals(0L, clampedA);
        } else if (a.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) >= 0) {
            assertEquals(Long.MAX_VALUE, clampedA);
        } else {
            assertEquals(a, BigInteger.valueOf(clampedA));
        }
        if (a.compareTo(b) <= 0) {
            assertTrue(clampedA <= clampedB);
        }
    }

    @Property(tries = 250)
    void timeToFillAndDrainNeverThrowAndSatisfyExactEuclideanDivision(
            @ForAll("wideBigIntegers") BigInteger stored,
            @ForAll("wideBigIntegers") BigInteger capacity,
            @ForAll("nonNegativeBigIntegers") BigInteger avgIn,
            @ForAll("nonNegativeBigIntegers") BigInteger avgOut) {
        BigInteger fill = PowerSubstationStats.computeTimeToFillSeconds(stored, capacity, avgIn, avgOut);
        BigInteger drain = PowerSubstationStats.computeTimeToDrainSeconds(stored, avgIn, avgOut);

        assertTrue(fill == null || drain == null);
        int cmp = avgIn.compareTo(avgOut);
        if (cmp == 0) {
            assertNull(fill);
            assertNull(drain);
        } else if (cmp > 0) {
            assertNull(drain);
            BigInteger divisor = avgIn.subtract(avgOut).multiply(BigInteger.valueOf(20L));
            BigInteger expected = capacity.subtract(stored).max(BigInteger.ZERO).divide(divisor);
            assertEquals(expected, fill);
        } else {
            assertNull(fill);
            BigInteger divisor = avgOut.subtract(avgIn).multiply(BigInteger.valueOf(20L));
            BigInteger expected = stored.max(BigInteger.ZERO).divide(divisor);
            assertEquals(expected, drain);
        }
    }

    @Property(tries = 200)
    void accumulatorMatchesExactBigIntegerSumOfPositiveInputs(@ForAll List<Long> tickSamples) {
        PowerSubstationStats stats = new PowerSubstationStats();
        BigInteger expectedNet = BigInteger.ZERO;
        for (long sample : tickSamples) {
            stats.recordEnergyIn(sample);
            if (sample > 0L) {
                expectedNet = expectedNet.add(BigInteger.valueOf(sample));
            }
        }
        assertEquals(expectedNet, stats.getNetInLastSec());
        stats.tickSecond();
        BigInteger expectedAvg = expectedNet.divide(BigInteger.valueOf(20L));
        assertEquals(expectedAvg, stats.getAverageInLastSec());
        assertEquals(PowerSubstationStats.clampToNonNegativeLong(expectedAvg), stats.getAverageInLastSecLong());
    }

    @Property(tries = 250)
    void coverDigitalInterfacePerSecondSaturationIsMonotonicAndNonNegative(@ForAll long a, @ForAll long b) {
        long satA = CoverDigitalInterface.saturatePerSecondFromPerTick(a);
        long satB = CoverDigitalInterface.saturatePerSecondFromPerTick(b);

        assertTrue(satA >= 0L);
        if (a <= 0L) {
            assertEquals(0L, satA);
        } else if (a > Long.MAX_VALUE / 20L) {
            assertEquals(Long.MAX_VALUE, satA);
        } else {
            assertEquals(a * 20L, satA);
        }
        if (a <= b) {
            assertTrue(satA <= satB);
        }
    }

    @Provide
    Arbitrary<BigInteger> wideBigIntegers() {
        BigInteger bound = BigInteger.ONE.shiftLeft(128);
        return Arbitraries.oneOf(
                Arbitraries.bigIntegers().between(bound.negate(), bound),
                Arbitraries.of(
                        BigInteger.ZERO,
                        BigInteger.ONE,
                        BigInteger.valueOf(-1L),
                        BigInteger.valueOf(Long.MAX_VALUE),
                        BigInteger.ONE.shiftLeft(62),
                        BigInteger.ONE.shiftLeft(63)));
    }

    @Provide
    Arbitrary<BigInteger> nonNegativeBigIntegers() {
        return wideBigIntegers().map(BigInteger::abs);
    }
}
