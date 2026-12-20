package gregtech.api.util;

import java.math.BigInteger;
import java.text.NumberFormat;

public class TextFormattingUtil {

    private static final long[] metricSuffixValues = {
            1_000L,
            1_000_000L,
            1_000_000_000L,
            1_000_000_000_000L,
            1_000_000_000_000_000L,
            1_000_000_000_000_000_000L
    };

    private static final BigInteger[] metricBigSuffixValues = {
            BigInteger.TEN.pow(3),
            BigInteger.TEN.pow(6),
            BigInteger.TEN.pow(9),
            BigInteger.TEN.pow(12),
            BigInteger.TEN.pow(15),
            BigInteger.TEN.pow(18),
            BigInteger.TEN.pow(21),
            BigInteger.TEN.pow(24),
            BigInteger.TEN.pow(27),
            BigInteger.TEN.pow(30)
    };

    private static final char[] metricSuffixChars = {
            'k', 'M', 'G', 'T', 'P', 'E', 'Z', 'Y', 'R', 'Q'
    };

    private static final NumberFormat NUMBER_FORMAT = NumberFormat.getInstance();

    public static String formatLongToCompactString(long value, int precision) {
        if (value == 0 || (value != Long.MIN_VALUE && Math.abs(value) < Math.pow(10, precision))) {
            return formatNumbers(value); // deal with easy case
        }

        StringBuilder stb = new StringBuilder();
        if (value < 0) {
            stb.append('-');
            // Long.MIN_VALUE == -Long.MIN_VALUE so we need an adjustment here
            value = value == Long.MIN_VALUE ? Long.MAX_VALUE : -value;
        }

        int i = GTUtility.nearestLesserOrEqual(metricSuffixValues, value);
        if (i == -1) return stb.append(value).toString();

        long suffixValue = metricSuffixValues[i];
        stb.append(value / suffixValue);

        int suffixExponent = (i + 1) * 3;
        int digits = Math.max(0, Math.min(precision - 3, suffixExponent));
        if (digits > 0) {
            long divisor = 1L;
            for (int d = digits; d < suffixExponent; d++) {
                divisor *= 10L;
            }
            long truncatedDigit = (value % suffixValue) / divisor;
            if (truncatedDigit > 0) {
                String frac = Long.toString(truncatedDigit);
                int end = frac.length();
                while (end > 1 && frac.charAt(end - 1) == '0') {
                    end--;
                }
                stb.append('.');
                for (int pad = frac.length(); pad < digits; pad++) {
                    stb.append('0');
                }
                stb.append(frac, 0, end);
            }
        }
        return stb.append(metricSuffixChars[i]).toString();
    }

    public static String formatBigIntToCompactString(BigInteger value, int precision) {
        precision = Math.max(0, precision);
        if (BigInteger.ZERO.equals(value) || value.abs().compareTo(BigInteger.TEN.pow(precision)) < 0) {
            return value.toString(); // deal with easy case
        }

        StringBuilder stb = new StringBuilder();
        if (value.signum() == -1) {
            stb.append('-');
            value = value.abs();
        }

        int c = 0;
        while (c < metricBigSuffixValues.length && value.compareTo(metricBigSuffixValues[c]) >= 0) {
            c++;
        }
        if (c == 0) {
            return stb.append(value).toString();
        }

        // The metric suffix system guarantees 1-3 integer digits, so the decimal part
        // is computed from the remainder instead of extracting a fixed offset substring
        BigInteger suffix = metricBigSuffixValues[c - 1];
        BigInteger integerPart = value.divide(suffix);
        BigInteger remainder = value.remainder(suffix);
        int digits = Math.max(0, Math.min(precision - 3, c * 3));

        stb.append(integerPart);
        if (digits > 0) {
            BigInteger decimalDivisor = suffix.divide(BigInteger.TEN.pow(digits));
            String frac = remainder.divide(decimalDivisor).toString();
            stb.append('.');
            for (int pad = frac.length(); pad < digits; pad++) {
                stb.append('0');
            }
            stb.append(frac);
        }
        return stb.append(metricSuffixChars[c - 1]).toString();
    }

    public static String formatBigIntToScientificString(BigInteger value, int precision) {
        if (BigInteger.ZERO.equals(value)) {
            return "0";
        }
        if (precision < 1) {
            precision = 1;
        }

        StringBuilder stb = new StringBuilder();
        if (value.signum() < 0) {
            stb.append('-');
            value = value.abs();
        }

        String digits = value.toString();
        int exponent = digits.length() - 1;
        int digitCount = Math.min(precision, digits.length());
        String significant = digits.substring(0, digitCount);

        if (digits.length() > digitCount && digits.charAt(digitCount) >= '5') {
            significant = new BigInteger(significant).add(BigInteger.ONE).toString();
            if (significant.length() > digitCount) {
                exponent++;
                significant = significant.substring(0, digitCount);
            }
        }

        int end = significant.length();
        while (end > 1 && significant.charAt(end - 1) == '0') {
            end--;
        }
        significant = significant.substring(0, end);

        stb.append(significant.charAt(0));
        if (significant.length() > 1) {
            stb.append('.').append(significant, 1, significant.length());
        }
        return stb.append('E').append(exponent).toString();
    }

    public static String formatLongToCompactString(long value) {
        return formatLongToCompactString(value, 3);
    }

    public static String formatNumbers(long number) {
        return NUMBER_FORMAT.format(number);
    }

    public static String formatNumbers(double number) {
        return NUMBER_FORMAT.format(number);
    }

    /** Allows for formatting Long, Integer, Short, Byte, Number, AtomicInteger, AtomicLong, and BigInteger. */
    public static String formatNumbers(Object number) {
        return NUMBER_FORMAT.format(number);
    }

    /**
     * Formats a string to multiple lines, attempting to place a new line at the closest space from "maxLength"
     * characters away.
     *
     * @param toFormat  the string to be formatted to multiple lines.
     * @param maxLength the length where a newline should be placed in the nearest space.
     * @return a string formatted with newlines.
     */
    public static String formatStringWithNewlines(String toFormat, int maxLength) {
        String[] name = toFormat.split(" ");
        StringBuilder builder = new StringBuilder();
        int length = 0;
        for (String s : name) {
            length += s.length();

            if (length > maxLength) {
                if (builder.length() > 0) {
                    builder.append("\n");
                }
                builder.append(s);
                length = s.length();
                continue;
            }

            if (builder.length() != 0)
                builder.append(" ");

            builder.append(s);
        }
        return builder.toString();
    }
}
