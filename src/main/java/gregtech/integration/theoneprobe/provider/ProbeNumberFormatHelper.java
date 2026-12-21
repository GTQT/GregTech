package gregtech.integration.theoneprobe.provider;

import gregtech.api.util.TextFormattingUtil;

import mcjty.theoneprobe.api.NumberFormat;
import mcjty.theoneprobe.apiimpl.elements.ElementProgress;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Pure formatting and numeric calculation helper for TheOneProbe energy, fluid, heat,
 * optical, pollution, boiler, and tick-time displays.
 */
public final class ProbeNumberFormatHelper {

    public static final long COMPACT_THRESHOLD = 10_000L;
    public static final double POLLUTION_TO_FLUX_DIVISOR = 400.0D;

    private ProbeNumberFormatHelper() {}

    public static boolean shouldUseCompact(long value, boolean exact) {
        if (exact) {
            return false;
        }
        return value >= COMPACT_THRESHOLD || value <= -COMPACT_THRESHOLD;
    }

    public static @NotNull NumberFormat selectProgressFormat(long value, boolean exact,
                                                             @NotNull NumberFormat exactFormat) {
        return shouldUseCompact(value, exact) ? NumberFormat.COMPACT : exactFormat;
    }

    public static @NotNull String formatProgressSuffix(long maxValue, boolean exact,
                                                       @NotNull NumberFormat exactFormat,
                                                       @NotNull String exactUnit,
                                                       @NotNull String compactUnit) {
        if (shouldUseCompact(maxValue, exact)) {
            return " / " + ElementProgress.format(maxValue, NumberFormat.COMPACT, compactUnit);
        }
        return " / " + ElementProgress.format(maxValue, exactFormat, exactUnit);
    }

    public static @NotNull String formatCompactOrExact(long value, boolean exact,
                                                       @NotNull String exactUnit,
                                                       @NotNull String compactUnit) {
        if (shouldUseCompact(value, exact)) {
            return ElementProgress.format(value, NumberFormat.COMPACT, compactUnit);
        }
        return TextFormattingUtil.formatNumbers(value) + exactUnit;
    }

    public static @NotNull String formatFluidAmount(long amount, boolean exact) {
        return formatCompactOrExact(amount, exact, " L", "L");
    }

    public static @NotNull String formatEuPerTick(long euPerTick, boolean exact) {
        return formatCompactOrExact(euPerTick, exact, " EU/t", "EU/t");
    }

    public static long averagePerTickFromPerSec(long perSecond) {
        return perSecond / 20L;
    }

    public static boolean hasValidCapacity(long capacity) {
        return capacity > 0L;
    }

    /**
     * Overflow-safe FE display conversion for {@code voltage * amperage * ratio}.
     * Avoids 32-bit {@code int} truncation on high-voltage (UIV+) converters.
     */
    public static long toFeDisplay(long voltage, long amperage, int ratio) {
        if (voltage <= 0L || amperage <= 0L || ratio <= 0) {
            return 0L;
        }
        long euPerTick = saturatingMultiply(voltage, amperage);
        return saturatingMultiply(euPerTick, ratio);
    }

    public static long saturatingMultiply(long a, long b) {
        if (a <= 0L || b <= 0L) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }

    public static long totalPipeCapacity(int capacityPerTank, int tankCount) {
        if (capacityPerTank <= 0 || tankCount <= 0) {
            return 0L;
        }
        return (long) capacityPerTank * tankCount;
    }

    public static long sumFluidAmounts(@Nullable int[] amounts) {
        if (amounts == null) {
            return 0L;
        }
        long total = 0L;
        for (int amount : amounts) {
            if (amount > 0) {
                total += amount;
            }
        }
        return total;
    }

    public static int computeTemperaturePercent(int currentTemp, int maxTemp) {
        if (maxTemp <= 0 || currentTemp <= 0) {
            return 0;
        }
        if (currentTemp >= maxTemp) {
            return 100;
        }
        return (int) ((currentTemp * 100L) / maxTemp);
    }

    public static @NotNull String formatHeatLossPercent(float heatLossPerBlock) {
        return String.format(Locale.ROOT, "%.2f%%", heatLossPerBlock * 100.0F);
    }

    public static int toOpticalSignalPercent(double signalStrength) {
        if (Double.isNaN(signalStrength) || signalStrength <= 0.0D) {
            return 0;
        }
        if (signalStrength >= 1.0D) {
            return 100;
        }
        return (int) Math.round(signalStrength * 100.0D);
    }

    public static int toSteamPerTick(int totalSteamOutput) {
        return totalSteamOutput <= 0 ? 0 : totalSteamOutput / 10;
    }

    public static int toFuelPercent(double fuelLeftFraction) {
        if (Double.isNaN(fuelLeftFraction) || fuelLeftFraction <= 0.0D) {
            return 0;
        }
        if (fuelLeftFraction >= 1.0D) {
            return 100;
        }
        return (int) (fuelLeftFraction * 100.0D);
    }

    public static @NotNull String formatPollutionLine(double amountPerSecond) {
        return "{*gregtech.top.pollution*} " +
                String.format(Locale.ROOT, "%.2f", amountPerSecond) + "/s (" +
                String.format(Locale.ROOT, "%.3f", amountPerSecond / POLLUTION_TO_FLUX_DIVISOR) + " flux/s)";
    }

    public static double computeAverageTickNanos(@Nullable double[] stats, int trackedTicks) {
        if (stats == null || stats.length < 2 || trackedTicks <= 0) {
            return Double.NaN;
        }
        return stats[0] / trackedTicks;
    }
}
