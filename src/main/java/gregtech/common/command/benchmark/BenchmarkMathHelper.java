package gregtech.common.command.benchmark;

import org.jetbrains.annotations.NotNull;

import java.util.Arrays;

/**
 * Pure Java 8 argument parsing, quartile statistics, and CSV formatting helper for {@link CommandBenchmarkLookup}.
 */
public final class BenchmarkMathHelper {

    public static final int DEFAULT_TRIALS = 100;
    public static final int DEFAULT_RATE = 10;

    private BenchmarkMathHelper() {}

    @NotNull
    public static int[] parseLookupArgs(@NotNull String[] args) {
        if (args == null) {
            throw new IllegalArgumentException("Arguments cannot be null");
        }
        if (args.length == 0) {
            return new int[] { DEFAULT_TRIALS, DEFAULT_RATE };
        }
        if (args.length > 2) {
            throw new IllegalArgumentException("Expected at most 2 arguments, got " + args.length);
        }
        int trials = parsePositiveInt(args[0]);
        int rate = args.length == 2 ? parsePositiveInt(args[1]) : DEFAULT_RATE;
        return new int[] { trials, rate };
    }

    private static int parsePositiveInt(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Argument cannot be null");
        }
        int value = Integer.parseInt(raw);
        if (value <= 0) {
            throw new IllegalArgumentException("Value must be positive: " + value);
        }
        return value;
    }

    /**
     * Computes Tukey's five-number summary {@code [min, Q1, median, Q3, max]} without mutating the input array.
     */
    @NotNull
    public static double[] fiveNumberSummary(@NotNull long[] values) {
        if (values == null || values.length == 0) {
            throw new IllegalArgumentException("Cannot compute summary of empty sample");
        }
        long[] sorted = Arrays.copyOf(values, values.length);
        Arrays.sort(sorted);
        int n = sorted.length;
        if (n == 1) {
            double v = sorted[0];
            return new double[] { v, v, v, v, v };
        }
        double[] numbers = new double[5];
        numbers[0] = sorted[0];
        numbers[4] = sorted[n - 1];
        int offset;
        if ((n & 1) == 1) {
            numbers[2] = sorted[n / 2];
            offset = 1;
        } else {
            numbers[2] = midpoint(sorted[n / 2 - 1], sorted[n / 2]);
            offset = 0;
        }
        int half = n / 2;
        if ((half & 1) == 1) {
            numbers[1] = sorted[half / 2];
            numbers[3] = sorted[half + offset + half / 2];
        } else {
            numbers[1] = midpoint(sorted[half / 2 - 1], sorted[half / 2]);
            numbers[3] = midpoint(sorted[half + offset + half / 2 - 1], sorted[half + offset + half / 2]);
        }
        return numbers;
    }

    private static double midpoint(long a, long b) {
        return ((double) a + (double) b) / 2.0D;
    }

    public static boolean isProgressMilestone(int trialsCompleted) {
        return trialsCompleted > 1 && (trialsCompleted & (trialsCompleted - 1)) == 0;
    }

    @NotNull
    public static String formatCsvRow(@NotNull String mapName, @NotNull String trialType, @NotNull double[] stats) {
        StringBuilder sb = new StringBuilder();
        sb.append(mapName).append(',').append(trialType);
        for (double d : stats) {
            sb.append(',').append(d);
        }
        sb.append('\n');
        return sb.toString();
    }
}
