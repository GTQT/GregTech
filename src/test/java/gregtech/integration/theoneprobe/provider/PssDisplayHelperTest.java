package gregtech.integration.theoneprobe.provider;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PssDisplayHelperTest {

    @Test
    void fillPercentageHandlesZeroCapacityOverfillAndBeyondLongMax() {
        assertEquals(0.0D, PssDisplayHelper.computeFillPercentage(null, BigInteger.TEN), 1.0E-9D);
        assertEquals(0.0D, PssDisplayHelper.computeFillPercentage(BigInteger.TEN, null), 1.0E-9D);
        assertEquals(0.0D, PssDisplayHelper.computeFillPercentage(BigInteger.TEN, BigInteger.ZERO), 1.0E-9D);
        assertEquals(0.0D, PssDisplayHelper.computeFillPercentage(BigInteger.valueOf(-5L), BigInteger.TEN), 1.0E-9D);
        assertEquals(100.0D, PssDisplayHelper.computeFillPercentage(BigInteger.valueOf(20L), BigInteger.TEN), 1.0E-9D);

        // Beyond Long.MAX_VALUE: 10% of 10^25 (previously saturated to 100% via getStoredLong()/getCapacityLong())
        BigInteger hugeCap = BigInteger.TEN.pow(25);
        BigInteger hugeStored = BigInteger.TEN.pow(24);
        assertEquals(10.0D, PssDisplayHelper.computeFillPercentage(hugeStored, hugeCap), 1.0E-6D);
        assertEquals(10, PssDisplayHelper.computeProgressPercent(hugeStored, hugeCap));
        assertEquals("10.000%", PssDisplayHelper.formatFillPercentage(10.0D));
    }

    @Test
    void progressPercentHandlesInvalidAndBoundaryInputs() {
        assertEquals(0, PssDisplayHelper.computeProgressPercent(null, BigInteger.TEN));
        assertEquals(0, PssDisplayHelper.computeProgressPercent(BigInteger.TEN, null));
        assertEquals(0, PssDisplayHelper.computeProgressPercent(BigInteger.TEN, BigInteger.ZERO));
        assertEquals(0, PssDisplayHelper.computeProgressPercent(BigInteger.valueOf(-1L), BigInteger.TEN));
        assertEquals(100, PssDisplayHelper.computeProgressPercent(BigInteger.TEN, BigInteger.TEN));
        assertEquals(100, PssDisplayHelper.computeProgressPercent(BigInteger.valueOf(15L), BigInteger.TEN));
        assertEquals(33, PssDisplayHelper.computeProgressPercent(BigInteger.ONE, BigInteger.valueOf(3L)));
        assertEquals(67, PssDisplayHelper.computeProgressPercent(BigInteger.valueOf(2L), BigInteger.valueOf(3L)));
    }

    @Test
    void formatCompactLongCoversAllSuffixesNegativesAndLongMinValue() {
        assertEquals("0 ", PssDisplayHelper.formatCompactLong(0L));
        assertEquals("10000 ", PssDisplayHelper.formatCompactLong(10_000L));
        assertEquals("15.5 k", PssDisplayHelper.formatCompactLong(15_500L));
        assertEquals("1 M", PssDisplayHelper.formatCompactLong(1_000_000L));
        assertEquals("-2.5 M", PssDisplayHelper.formatCompactLong(-2_500_000L));
        assertEquals("3 G", PssDisplayHelper.formatCompactLong(3_000_000_000L));
        assertEquals("4 T", PssDisplayHelper.formatCompactLong(4_000_000_000_000L));
        assertEquals("5 P", PssDisplayHelper.formatCompactLong(5_000_000_000_000_000L));
        assertEquals("9.2 E", PssDisplayHelper.formatCompactLong(Long.MAX_VALUE));
        // Previously Long.MIN_VALUE overflowed -1*value and printed "--9223372036854775808  "
        assertEquals("-9.2 E", PssDisplayHelper.formatCompactLong(Long.MIN_VALUE));
    }

    @Test
    void formatCompactBigIntegerCoversAllSuffixesNullAndNegative() {
        assertEquals("0 ", PssDisplayHelper.formatCompactBigInteger(null));
        assertEquals("999 ", PssDisplayHelper.formatCompactBigInteger(BigInteger.valueOf(999L)));
        assertEquals("1 k", PssDisplayHelper.formatCompactBigInteger(BigInteger.valueOf(1_000L)));
        assertEquals("-2 M", PssDisplayHelper.formatCompactBigInteger(BigInteger.valueOf(-2_000_000L)));
        assertEquals("3 G", PssDisplayHelper.formatCompactBigInteger(BigInteger.TEN.pow(9).multiply(BigInteger.valueOf(3))));
        assertEquals("4 T", PssDisplayHelper.formatCompactBigInteger(BigInteger.TEN.pow(12).multiply(BigInteger.valueOf(4))));
        assertEquals("5 P", PssDisplayHelper.formatCompactBigInteger(BigInteger.TEN.pow(15).multiply(BigInteger.valueOf(5))));
        assertEquals("6 E", PssDisplayHelper.formatCompactBigInteger(BigInteger.TEN.pow(18).multiply(BigInteger.valueOf(6))));
        assertEquals("7000 Z", PssDisplayHelper.formatCompactBigInteger(BigInteger.TEN.pow(24).multiply(BigInteger.valueOf(7))));
    }

    @Test
    void computeNetIoSaturatesOnLongOverflowAndUnderflow() {
        assertEquals(300L, PssDisplayHelper.computeNetIo(500L, 200L));
        assertEquals(-300L, PssDisplayHelper.computeNetIo(200L, 500L));
        assertEquals(Long.MAX_VALUE, PssDisplayHelper.computeNetIo(Long.MAX_VALUE, -10L));
        assertEquals(Long.MIN_VALUE, PssDisplayHelper.computeNetIo(Long.MIN_VALUE, 10L));
    }

    @Property
    void compactLongNeverProducesDoubleMinusOrDoubleSpaces(@ForAll long value) {
        String formatted = PssDisplayHelper.formatCompactLong(value);
        assertFalse(formatted.startsWith("--"));
        assertFalse(formatted.contains("  "));
        assertTrue(formatted.contains(" "));
    }
}
