package gregtech.integration.theoneprobe.provider;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Pure BigInteger/long formatting and fill-percentage calculations for Power Substation TOP displays.
 */
public final class PssDisplayHelper {

    private static final int MAX_LONG_SUFFIX_INDEX = 6;
    private static final int MAX_BIGINT_SUFFIX_INDEX = 7;

    private PssDisplayHelper() {}

    /**
     * Exact fill percentage in {@code [0.0, 100.0]} computed directly from {@link BigInteger}s,
     * preventing division-by-zero {@code NaN} and {@code Long.MAX_VALUE} saturation errors.
     */
    public static double computeFillPercentage(@Nullable BigInteger stored, @Nullable BigInteger capacity) {
        if (stored == null || capacity == null || capacity.signum() <= 0 || stored.signum() <= 0) {
            return 0.0D;
        }
        if (stored.compareTo(capacity) >= 0) {
            return 100.0D;
        }
        BigDecimal numerator = new BigDecimal(stored).multiply(BigDecimal.valueOf(100L));
        BigDecimal denominator = new BigDecimal(capacity);
        return numerator.divide(denominator, 6, RoundingMode.HALF_UP).doubleValue();
    }

    public static int computeProgressPercent(@Nullable BigInteger stored, @Nullable BigInteger capacity) {
        if (stored == null || capacity == null || capacity.signum() <= 0 || stored.signum() <= 0) {
            return 0;
        }
        if (stored.compareTo(capacity) >= 0) {
            return 100;
        }
        BigDecimal numerator = new BigDecimal(stored);
        BigDecimal denominator = new BigDecimal(capacity);
        return numerator.divide(denominator, 2, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100L))
                .intValue();
    }

    public static @NotNull String formatFillPercentage(double percent) {
        return String.format(Locale.ROOT, "%.3f%%", percent);
    }

    public static long computeNetIo(long averageIn, long averageOut) {
        long diff = averageIn - averageOut;
        if (((averageIn ^ averageOut) & (averageIn ^ diff)) < 0L) {
            return averageIn < 0L ? Long.MIN_VALUE : Long.MAX_VALUE;
        }
        return diff;
    }

    public static @NotNull String formatCompactLong(long value) {
        boolean negative = value < 0L;
        double displayValue = value == Long.MIN_VALUE
                ? 9223372036854775808.0D
                : (double) Math.abs(value);
        int suffixIndex = 0;
        if (displayValue > 10000.0D) {
            while (displayValue >= 1000.0D && suffixIndex < MAX_LONG_SUFFIX_INDEX) {
                displayValue /= 1000.0D;
                suffixIndex++;
            }
        }
        DecimalFormat df = new DecimalFormat("#.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
        String prefix = negative ? "-" : "";
        return prefix + df.format(displayValue) + " " + suffixForIndex(suffixIndex);
    }

    public static @NotNull String formatCompactBigInteger(@Nullable BigInteger value) {
        if (value == null) {
            return "0 ";
        }
        boolean negative = value.signum() < 0;
        BigInteger magnitude = negative ? value.abs() : value;
        BigInteger thousand = BigInteger.valueOf(1000L);
        int suffixIndex = 0;
        while (magnitude.compareTo(thousand) >= 0 && suffixIndex < MAX_BIGINT_SUFFIX_INDEX) {
            magnitude = magnitude.divide(thousand);
            suffixIndex++;
        }
        String prefix = negative ? "-" : "";
        return prefix + magnitude + " " + suffixForIndex(suffixIndex);
    }

    private static @NotNull String suffixForIndex(int index) {
        switch (index) {
            case 1:
                return "k";
            case 2:
                return "M";
            case 3:
                return "G";
            case 4:
                return "T";
            case 5:
                return "P";
            case 6:
                return "E";
            case 7:
                return "Z";
            default:
                return "";
        }
    }
}
