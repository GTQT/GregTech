package gregtech.api.pattern;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Pure Java 8 logic helper for {@link PieceRuntimeState}.
 *
 * <p>Deliberately zero-{@code <clinit>} and zero-{@code $SwitchMap}: holds only compile-time
 * constants and pure arithmetic/algorithmic functions with no Minecraft/Forge world dependencies.
 */
public final class PieceRuntimeStateHelper {

    public static final int MIN_RANDOM_SAMPLE_CACHE_SIZE = 512;

    private PieceRuntimeStateHelper() {}

    /**
     * Compute how many cached entries to sample for a randomized cache probe.
     * Non-positive or NaN sample rates fall back to checking the full cache ({@code cacheSize}).
     */
    public static int computeSampleCount(int cacheSize, double sampleRate) {
        if (cacheSize <= 0) {
            return 0;
        }
        if (Double.isNaN(sampleRate) || Double.isInfinite(sampleRate) || sampleRate <= 0.0 || sampleRate >= 1.0) {
            return cacheSize;
        }
        long ceil = (long) Math.ceil(cacheSize * sampleRate);
        if (ceil <= 1L) {
            return 1;
        }
        return (int) Math.min(cacheSize, ceil);
    }

    /** Compute iterator stride step ensuring at least 1 and no division by zero. */
    public static int computeSampleStep(int cacheSize, int sampleCount) {
        if (cacheSize <= 0 || sampleCount <= 0) {
            return 1;
        }
        return Math.max(1, cacheSize / sampleCount);
    }

    /** Resolve the far boundary index along {@code axis} (0=X, 1=Y, 2=Z), or -1 if invalid. */
    public static int resolveAxisBoundaryIndex(int axis, int xLength, int yLength, int zLength) {
        if (axis == 0) {
            return xLength - 1;
        }
        if (axis == 1) {
            return yLength - 1;
        }
        if (axis == 2) {
            return zLength - 1;
        }
        return -1;
    }

    /**
     * Translate a channel integer value into a clamped repetition count in {@code [min, max]}.
     * Values {@code <= 0} select {@code max}; {@code 1} selects {@code min}.
     */
    public static int resolveRepetitionValue(int value, int min, int max) {
        if (value <= 0) {
            return max;
        }
        if (value == 1) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    /**
     * Resolve per-aisle repetitions from channel values. Absent or null channel entries default
     * to {@code maxRepeats[i]} so Auto preview, bill, and build stay aligned (P1-26 / P2-15).
     */
    @NotNull
    public static int[] calculateRepetitionsFromChannels(@NotNull int[] minRepeats,
                                                         @NotNull int[] maxRepeats,
                                                         @NotNull String[] channelNames,
                                                         @Nullable Map<String, Integer> channelValues) {
        int len = minRepeats.length;
        int[] repetitions = new int[len];
        for (int i = 0; i < len; i++) {
            int min = minRepeats[i];
            int max = maxRepeats[i];
            repetitions[i] = max;
            if (min == max || channelValues == null || channelValues.isEmpty()) {
                continue;
            }
            String channelName = i < channelNames.length ? channelNames[i] : null;
            if (channelName != null) {
                Integer raw = channelValues.get(channelName);
                if (raw != null) {
                    repetitions[i] = resolveRepetitionValue(raw, min, max);
                }
            }
        }
        return repetitions;
    }

    /**
     * Resolve fallback per-aisle repetitions for {@code getAllStructureBlocks}: use formed counts
     * when strictly positive (ignoring zeroed pre-formation arrays), else {@code minRepeats[i]}.
     */
    @NotNull
    public static int[] resolveFallbackRepetitions(@Nullable int[] formedRepetitionCount,
                                                     @NotNull int[] minRepeats) {
        int[] repetitions = new int[minRepeats.length];
        for (int i = 0; i < minRepeats.length; i++) {
            if (formedRepetitionCount != null
                    && i < formedRepetitionCount.length
                    && formedRepetitionCount[i] > 0) {
                repetitions[i] = formedRepetitionCount[i];
            } else {
                repetitions[i] = minRepeats[i];
            }
        }
        return repetitions;
    }

    /**
     * Compute the local Z coordinate where aisle 0 starts so the center aisle remains anchored at
     * local Z=0 even when pre-center aisles repeat fewer than {@code maxRepeat} times (P1-31).
     */
    public static int computeWorldAnchoredStartZ(int centerAisleIndex,
                                                 @NotNull int[] repetitions,
                                                 int fallbackMaxZ) {
        if (centerAisleIndex < 0) {
            return -fallbackMaxZ;
        }
        int preCenterDepth = 0;
        int limit = Math.min(centerAisleIndex, repetitions.length);
        for (int i = 0; i < limit; i++) {
            preCenterDepth += Math.max(0, repetitions[i]);
        }
        return -preCenterDepth;
    }

    /** Build a fixed repetition array from {@code minRepeats} or throw if any aisle is repeatable. */
    @NotNull
    public static int[] expandFixedRepetitions(@NotNull int[] minRepeats, @NotNull int[] maxRepeats) {
        int[] repetitions = new int[minRepeats.length];
        for (int i = 0; i < minRepeats.length; i++) {
            if (minRepeats[i] != maxRepeats[i]) {
                throw new IllegalStateException("Cannot expand candidate positions for a repeatable template");
            }
            repetitions[i] = minRepeats[i];
        }
        return repetitions;
    }

    /** Callback contract for {@link #matchSlidingAisles}. */
    public interface SlidingAisleOps {
        /** Return an opaque checkpoint token capturing session + cache state before matching. */
        @Nullable
        Object checkpoint();

        /** Restore session + cache state to a previously captured checkpoint token. */
        void restore(@Nullable Object token);

        /** Check slice {@code (aisleIndex, repetitionIndex)} at local Z {@code z}. */
        boolean matchSlice(int aisleIndex, int repetitionIndex, int z);
    }

    /**
     * Sliding-window aisle matcher with per-slice checkpoints and clean {@code startZ} retries.
     *
     * <p>Fixes P0-10: failing optional slices break out of the current aisle instead of re-probing
     * the same Z slot, failing required slices restore cleanly and retry the next {@code startZ}
     * within {@code [-centerMaxZ, -centerMinZ]}, and {@code formedCounts} only holds committed
     * repetition counts on success.
     *
     * @return {@code true} when every aisle {@code 0..aisleCount-1} satisfied {@code [min, max]}
     */
    public static boolean matchSlidingAisles(int[] minRepeats,
                                             int[] maxRepeats,
                                             int centerMinZ,
                                             int centerMaxZ,
                                             int[] formedCounts,
                                             @NotNull SlidingAisleOps ops) {
        int aisleCount = minRepeats.length;
        if (aisleCount == 0) {
            return true;
        }
        int earliestStartZ = -centerMaxZ;
        int latestStartZ = -centerMinZ;
        boolean canRetryStartZ = earliestStartZ != latestStartZ;
        Object initialCheckpoint = ops.checkpoint();

        for (int startZ = earliestStartZ; startZ <= latestStartZ; startZ++) {
            if (startZ != earliestStartZ) {
                ops.restore(initialCheckpoint);
            }
            clearCounts(formedCounts, aisleCount);
            if (matchFromStartZ(minRepeats, maxRepeats, startZ, formedCounts, canRetryStartZ, ops)) {
                return true;
            }
        }
        ops.restore(initialCheckpoint);
        clearCounts(formedCounts, aisleCount);
        return false;
    }

    private static boolean matchFromStartZ(int[] minRepeats,
                                           int[] maxRepeats,
                                           int startZ,
                                           int[] formedCounts,
                                           boolean canRetryStartZ,
                                           @NotNull SlidingAisleOps ops) {
        int z = startZ;
        int aisleCount = minRepeats.length;
        for (int c = 0; c < aisleCount; c++) {
            int min = minRepeats[c];
            int max = maxRepeats[c];
            int validReps = 0;
            for (int r = 0; r < max; r++) {
                if (r < min) {
                    if (!ops.matchSlice(c, r, z)) {
                        return false;
                    }
                } else {
                    Object sliceCheckpoint = ops.checkpoint();
                    if (!ops.matchSlice(c, r, z)) {
                        ops.restore(sliceCheckpoint);
                        break;
                    }
                }
                z++;
                validReps++;
            }
            if (validReps < min) {
                return false;
            }
            if (c < formedCounts.length) {
                formedCounts[c] = validReps;
            }
        }
        return true;
    }

    private static void clearCounts(int[] counts, int limit) {
        int end = Math.min(counts.length, limit);
        for (int i = 0; i < end; i++) {
            counts[i] = 0;
        }
    }

    /** Compute total preview cell count using 64-bit arithmetic to prevent {@code int} overflow. */
    public static long computeTotalPreviewCells(int palmLength,
                                                int thumbLength,
                                                int fingerLength,
                                                @NotNull int[] repetition) {
        if (palmLength <= 0 || thumbLength <= 0 || fingerLength <= 0) {
            return 0L;
        }
        long total = 0L;
        long cellsPerSlice = (long) palmLength * thumbLength;
        for (int i = 0; i < fingerLength; i++) {
            int reps = i < repetition.length ? repetition[i] : 0;
            if (reps > 0) {
                total += reps * cellsPerSlice;
            }
        }
        return total;
    }

    /** Return {@code true} once processed cells reach or exceed total cells (P2-15 exact latch). */
    public static boolean isPreviewCursorComplete(long processedCells, long totalCells) {
        return totalCells <= 0L || processedCells >= totalCells;
    }

    /** Compute normalized progress in {@code [0.0f, 1.0f]}. */
    public static float computeProgress(long processedCells, long totalCells) {
        if (totalCells <= 0L) {
            return 1.0F;
        }
        if (processedCells <= 0L) {
            return 0.0F;
        }
        return Math.min(1.0F, (float) processedCells / totalCells);
    }
}
