package gregtech.api.wireless;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure, side-independent math and formatting helpers for wireless energy and
 * computation HUDs. Must stay free of Minecraft, Forge, LWJGL, and static
 * initializer blocks so it can run safely on both sides and in headless tests.
 */
public final class WirelessHudMath {

    private static final int MAX_ENERGY_UNIT_INDEX = 8;
    private static final int GAP = 2;
    private static final int FONT_HEIGHT = 9;
    private static final int LINE_HEIGHT = 10;
    private static final int BAR_HEIGHT = 8;
    private static final int SUB_LINE_HEIGHT = 5;

    private WirelessHudMath() {}

    public static <T> List<T> tailWindow(List<T> samples, int maxCount) {
        int size = samples.size();
        int count = Math.max(0, Math.min(maxCount, size));
        return new ArrayList<>(samples.subList(size - count, size));
    }

    public static BigInteger bigDelta(BigInteger oldest, BigInteger newest) {
        return newest.subtract(oldest);
    }

    public static int intDelta(int oldest, int newest) {
        return newest - oldest;
    }

    public static String formatEnergy(BigInteger energy) {
        if (energy.signum() == 0) {
            return "0 EU";
        }
        return scaleEnergy(new BigDecimal(energy));
    }

    public static String formatRate(BigDecimal rate) {
        if (rate.signum() == 0) {
            return "0 EU/s";
        }
        String sign = rate.signum() > 0 ? "+" : "-";
        return sign + scaleEnergy(rate.abs()) + "/s";
    }

    public static String formatSignedEnergy(BigInteger energy) {
        if (energy.signum() == 0) {
            return "0 EU";
        }
        return (energy.signum() > 0 ? "+" : "-") + formatEnergy(energy.abs());
    }

    public static String formatTimedEnergyDiff(String prefix, BigInteger difference, int tickCount) {
        String formattedDifference = formatSignedEnergy(difference);
        String formattedTickDifference = formatSignedEnergy(difference.divide(BigInteger.valueOf(tickCount)));
        return String.format("%s%s (%s/t)", prefix, formattedDifference, formattedTickDifference);
    }

    public static String formatTimedComputationDiff(String prefix, int difference) {
        String formatted = difference > 0 ? "+" + difference : Integer.toString(difference);
        return String.format("%s%s CWU", prefix, formatted);
    }

    public static String formatPercentage(double ratio) {
        double clamped = Math.max(0.0, Math.min(1.0, ratio));
        return new DecimalFormat("0.00%", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(clamped);
    }

    public static String formatEnergyPercentage(BigInteger stored, BigInteger maxStored) {
        if (maxStored.signum() <= 0) {
            return "0.00%";
        }
        double ratio = new BigDecimal(stored)
                .divide(new BigDecimal(maxStored), 8, RoundingMode.HALF_EVEN)
                .doubleValue();
        return formatPercentage(ratio);
    }

    public static double computeDifferenceRatio(BigInteger lastStored, BigInteger diff5m, BigInteger maxStored) {
        if (lastStored.signum() == 0) {
            return maxStored.signum() > 0 ? -1.0 : 0.0;
        }
        return new BigDecimal(diff5m)
                .divide(new BigDecimal(lastStored), 8, RoundingMode.HALF_EVEN)
                .doubleValue();
    }

    public static int[] computeGradient(double ratio, double factor, int leftColor, int rightColor) {
        int diffRed = red(leftColor) - red(rightColor);
        int diffGreen = green(leftColor) - green(rightColor);
        int diffBlue = blue(leftColor) - blue(rightColor);

        int newLeftRed = gradientChannel(factor, red(rightColor), diffRed, ratio);
        int newLeftGreen = gradientChannel(factor, green(rightColor), diffGreen, ratio);
        int newLeftBlue = gradientChannel(factor, blue(rightColor), diffBlue, ratio);

        int newRightRed = gradientChannel(factor, red(rightColor), diffRed, ratio * 0.75);
        int newRightGreen = gradientChannel(factor, green(rightColor), diffGreen, ratio * 0.75);
        int newRightBlue = gradientChannel(factor, blue(rightColor), diffBlue, ratio * 0.75);

        return new int[] {
            argbOpaque(newLeftRed, newLeftGreen, newLeftBlue),
            argbOpaque(newRightRed, newRightGreen, newRightBlue)
        };
    }

    public static int gradientChannel(double factor, int base, int diff, double ratio) {
        double applied = Math.min(1.0, ratio * factor);
        int value = base + (int) (diff * applied);
        return Math.min(255, Math.max(0, value));
    }

    public static int argbOpaque(int r, int g, int b) {
        return 0xFF000000 | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public static int red(int color) {
        return (color >> 16) & 0xFF;
    }

    public static int green(int color) {
        return (color >> 8) & 0xFF;
    }

    public static int blue(int color) {
        return color & 0xFF;
    }

    public static int alpha(int color) {
        return (color >> 24) & 0xFF;
    }

    public static int trendColor(int signum, int good, int bad, int ok) {
        return signum < 0 ? bad : signum > 0 ? good : ok;
    }

    public static int throughputColor(String throughput, int good, int bad, int ok) {
        if (throughput.startsWith("+")) {
            return good;
        }
        if (throughput.startsWith("-")) {
            return bad;
        }
        return ok;
    }

    public static int utilizationColor(int allocated, int max, int good, int warn, int bad, int ok) {
        if (max <= 0) {
            return ok;
        }
        double utilization = (double) allocated / max;
        if (utilization > 0.8) {
            return bad;
        }
        if (utilization > 0.5) {
            return warn;
        }
        return good;
    }

    public static BigInteger[] adjustEnergyChartBounds(BigInteger min, BigInteger max, boolean storedOnly) {
        BigInteger adjustedMin = min;
        if (storedOnly && min.signum() > 0) {
            int exponent = min.toString().length() - 1;
            adjustedMin = BigInteger.TEN.pow(exponent);
        }
        return new BigInteger[] { adjustedMin, max };
    }

    public static int[] adjustComputationChartBounds(int min, int max) {
        return new int[] { min == max ? 0 : min, max };
    }

    public static double pointY(int chartTop, int chartBottom, BigInteger min, BigInteger max, BigInteger value) {
        if (max.compareTo(min) <= 0) {
            return ((double) chartTop + chartBottom) / 2.0;
        }
        BigInteger clamped = value.max(min).min(max);
        BigDecimal range = new BigDecimal(max.subtract(min));
        BigDecimal offset = new BigDecimal(clamped.subtract(min));
        double heightPercentage = offset.divide(range, 8, RoundingMode.HALF_EVEN).doubleValue();
        return chartBottom - heightPercentage * ((double) chartBottom - chartTop);
    }

    public static double pointY(int chartTop, int chartBottom, int min, int max, int value) {
        if (max <= min) {
            return ((double) chartTop + chartBottom) / 2.0;
        }
        int clamped = Math.max(min, Math.min(max, value));
        double heightPercentage = ((double) clamped - min) / ((double) max - min);
        return chartBottom - heightPercentage * ((double) chartBottom - chartTop);
    }

    public static int energyHudContentHeight(boolean hasThroughput, boolean showBar, boolean showDiff,
                                             boolean showChart, int chartHeight) {
        return FONT_HEIGHT
                + GAP + FONT_HEIGHT
                + (showBar ? GAP + BAR_HEIGHT : 0)
                + (hasThroughput ? GAP + LINE_HEIGHT : 0)
                + GAP + FONT_HEIGHT
                + (showDiff ? GAP + SUB_LINE_HEIGHT + GAP + SUB_LINE_HEIGHT : 0)
                + (showChart ? GAP + chartHeight : 0);
    }

    private static String scaleEnergy(BigDecimal value) {
        BigDecimal divisor = BigDecimal.valueOf(1000);
        int unitIndex = 0;
        while (value.compareTo(divisor) >= 0 && unitIndex < MAX_ENERGY_UNIT_INDEX) {
            value = value.divide(divisor, 1, RoundingMode.HALF_UP);
            unitIndex++;
        }
        return value.stripTrailingZeros().toPlainString() + energyUnit(unitIndex);
    }

    private static String energyUnit(int index) {
        switch (index) {
            case 0: return " EU";
            case 1: return " KEU";
            case 2: return " MEU";
            case 3: return " GEU";
            case 4: return " TEU";
            case 5: return " PEU";
            case 6: return " EEU";
            case 7: return " ZEU";
            default: return " YEU";
        }
    }
}
