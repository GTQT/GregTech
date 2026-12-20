package gregtech.api.util;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TextFormattingUtilTest {

    @Test
    void formatLongToCompactStringHandlesMinValueLeadingZerosAndPrecision() {
        assertEquals("0", TextFormattingUtil.formatLongToCompactString(0L));
        assertEquals(TextFormattingUtil.formatNumbers(999L), TextFormattingUtil.formatLongToCompactString(999L, 3));
        assertEquals("1k", TextFormattingUtil.formatLongToCompactString(1_000L));
        assertEquals("1M", TextFormattingUtil.formatLongToCompactString(1_000_000L, 5));
        assertEquals("1.05M", TextFormattingUtil.formatLongToCompactString(1_050_000L, 5));
        assertEquals("1.5M", TextFormattingUtil.formatLongToCompactString(1_500_000L, 5));
        assertEquals("-1.05M", TextFormattingUtil.formatLongToCompactString(-1_050_000L, 5));
        assertEquals("-9E", TextFormattingUtil.formatLongToCompactString(Long.MIN_VALUE, 3));
        assertEquals("-9.2E", TextFormattingUtil.formatLongToCompactString(Long.MIN_VALUE, 4));
        assertEquals("9E", TextFormattingUtil.formatLongToCompactString(Long.MAX_VALUE, 3));
        assertEquals("1.234M", TextFormattingUtil.formatLongToCompactString(1_234_567L, 6));
        assertEquals(TextFormattingUtil.formatNumbers(1_234_567L),
                TextFormattingUtil.formatLongToCompactString(1_234_567L, 20));
        assertEquals("1k", TextFormattingUtil.formatLongToCompactString(1_200L, 1));
    }

    @Test
    void formatBigIntToCompactStringHandlesSmallNegativeAndHugeDigits() {
        assertEquals("0", TextFormattingUtil.formatBigIntToCompactString(BigInteger.ZERO, 3));
        assertEquals("42", TextFormattingUtil.formatBigIntToCompactString(BigInteger.valueOf(42), 1));
        assertEquals("-42", TextFormattingUtil.formatBigIntToCompactString(BigInteger.valueOf(-42), -2));
        assertEquals("1k", TextFormattingUtil.formatBigIntToCompactString(BigInteger.valueOf(1_000), 3));
        assertEquals("1.05M", TextFormattingUtil.formatBigIntToCompactString(BigInteger.valueOf(1_050_000), 5));
        assertEquals("-1.000M", TextFormattingUtil.formatBigIntToCompactString(BigInteger.valueOf(-1_000_001), 6));
        assertEquals("-1000001", TextFormattingUtil.formatBigIntToCompactString(BigInteger.valueOf(-1_000_001), 9));
        BigInteger huge = new BigInteger("123456789012345678901234567890123");
        assertEquals("123.45678901234567890123456789012Q", TextFormattingUtil.formatBigIntToCompactString(huge, 32));
    }

    @Test
    void formatBigIntToScientificStringRoundsCarriesAndTrimsZeros() {
        assertEquals("0", TextFormattingUtil.formatBigIntToScientificString(BigInteger.ZERO, 3));
        assertEquals("1E3", TextFormattingUtil.formatBigIntToScientificString(BigInteger.valueOf(1_000), 0));
        assertEquals("-1.23E5", TextFormattingUtil.formatBigIntToScientificString(BigInteger.valueOf(-123_400), 3));
        assertEquals("1E3", TextFormattingUtil.formatBigIntToScientificString(BigInteger.valueOf(999), 2));
        assertEquals("1.2E2", TextFormattingUtil.formatBigIntToScientificString(BigInteger.valueOf(120), 4));
    }

    @Test
    void formatNumbersAndNewlinesAvoidLeadingBreakAndResetLineLength() {
        assertEquals(TextFormattingUtil.formatNumbers(1234L), TextFormattingUtil.formatNumbers((Object) 1234L));
        assertEquals(TextFormattingUtil.formatNumbers(1.5), TextFormattingUtil.formatNumbers((Object) 1.5));
        String wrappedLongFirst = TextFormattingUtil.formatStringWithNewlines("supercalifragilistic ok", 5);
        assertFalse(wrappedLongFirst.startsWith("\n"));
        assertEquals("supercalifragilistic\nok", wrappedLongFirst);
        assertEquals("aa bb\ncc dd", TextFormattingUtil.formatStringWithNewlines("aa bb cc dd", 5));
        assertEquals("hi", TextFormattingUtil.formatStringWithNewlines("hi", 10));
    }
}
