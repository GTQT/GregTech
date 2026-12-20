package gregtech.api.util;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextFormattingPropertyTest {

    @Property
    void compactLongNeverProducesDoubleDotOrNegativeZero(@ForAll long value,
                                                         @ForAll @IntRange(min = 0, max = 12) int precision) {
        String out = TextFormattingUtil.formatLongToCompactString(value, precision);
        assertFalse(out.isEmpty());
        assertFalse(out.contains(".."));
        if (value < 0) {
            assertTrue(out.startsWith("-"));
        }
        if (value == 0) {
            assertEquals("0", out);
        }
    }

    @Property
    void compactBigIntSignMatchesInput(@ForAll long raw, @ForAll @IntRange(min = 0, max = 10) int precision) {
        BigInteger value = BigInteger.valueOf(raw);
        String out = TextFormattingUtil.formatBigIntToCompactString(value, precision);
        assertFalse(out.isEmpty());
        if (raw < 0) {
            assertTrue(out.startsWith("-"));
        } else {
            assertFalse(out.startsWith("-"));
        }
    }

    @Property
    void scientificFormatMatchesNormalizedExponent(@ForAll long raw,
                                                   @ForAll @IntRange(min = 1, max = 10) int precision) {
        if (raw == 0) {
            assertEquals("0", TextFormattingUtil.formatBigIntToScientificString(BigInteger.ZERO, precision));
            return;
        }
        String out = TextFormattingUtil.formatBigIntToScientificString(BigInteger.valueOf(raw), precision);
        int eIdx = out.indexOf('E');
        assertTrue(eIdx > 0);
        int exp = Integer.parseInt(out.substring(eIdx + 1));
        assertTrue(exp >= 0);
        assertEquals(raw < 0, out.startsWith("-"));
    }

    @Property
    void smallDigitsPreservesStringLengthForAsciiInput(@ForAll @IntRange(min = 0, max = 999999) int number) {
        String s = Integer.toString(number);
        assertEquals(s.length(), SmallDigits.toSmallDownNumbers(s).length());
        assertEquals(s.length(), SmallDigits.toSmallUpNumbers(s).length());
    }

    @Property
    void dateHelperTicksAgreeWithSeconds(@ForAll @LongRange(min = 0, max = 10_000_000L) long ticks) {
        int seconds = (int) (ticks / 20L);
        assertEquals(GTQTDateHelper.getTimeFromSecond(seconds), GTQTDateHelper.getTimeFromTicks(ticks));
    }
}
