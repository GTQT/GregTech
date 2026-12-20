package gregtech.api.pattern;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

/**
 * Pure, bootstrap-free preview selection, repetition, and bounds helpers extracted from
 * {@link MultiPiecePreviewAssembler} and {@link PiecePreviewBuilder}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class StructurePreviewHelper {

    public static final int ALL_TOOLING_PIECES = 0;
    public static final int DEFAULT_TOOLING_PIECES = -1;

    private StructurePreviewHelper() {}

    public static boolean shouldSkipToolingPiece(boolean toolingVisible,
                                                 int toolingPieceIndex,
                                                 int forcedToolingPieceIndex,
                                                 boolean cumulativeSelection,
                                                 boolean excluded) {
        if (!toolingVisible) {
            return false;
        }
        if (excluded) {
            return true;
        }
        boolean defaultSelection = forcedToolingPieceIndex == DEFAULT_TOOLING_PIECES;
        boolean explicitSelection = forcedToolingPieceIndex > ALL_TOOLING_PIECES;
        return (defaultSelection && toolingPieceIndex > 2)
                || (cumulativeSelection && explicitSelection && toolingPieceIndex > forcedToolingPieceIndex);
    }

    public static boolean isForcedActiveToolingPiece(boolean toolingVisible,
                                                     int toolingPieceIndex,
                                                     int forcedToolingPieceIndex,
                                                     boolean cumulativeSelection) {
        if (!toolingVisible) {
            return false;
        }
        boolean defaultSelection = forcedToolingPieceIndex == DEFAULT_TOOLING_PIECES;
        boolean explicitSelection = forcedToolingPieceIndex > ALL_TOOLING_PIECES;
        return (cumulativeSelection && explicitSelection && toolingPieceIndex <= forcedToolingPieceIndex)
                || (!cumulativeSelection && toolingPieceIndex == forcedToolingPieceIndex)
                || (defaultSelection && toolingPieceIndex <= 2);
    }

    @NotNull
    public static int[] resolveInternalRepetitions(@NotNull int[] mins,
                                                   @NotNull int[] maxs,
                                                   @Nullable String[] channelNames,
                                                   @Nullable Map<String, Integer> channelValues) {
        int[] repetitions = new int[mins.length];
        for (int i = 0; i < mins.length; i++) {
            Integer value = (channelNames == null || i >= channelNames.length
                    || channelNames[i] == null || channelValues == null)
                    ? null
                    : channelValues.get(channelNames[i]);
            repetitions[i] = value == null
                    ? maxs[i]
                    : clampRepetition(value, mins[i], maxs[i]);
        }
        return repetitions;
    }

    @NotNull
    public static int[] resolveExternalRepetitions(@NotNull int[][] ranges,
                                                   @Nullable String[] channelNames,
                                                   @Nullable Map<String, Integer> channelValues) {
        int[] repetitions = new int[ranges.length];
        for (int i = 0; i < ranges.length; i++) {
            Integer value = (channelNames == null || i >= channelNames.length
                    || channelNames[i] == null || channelValues == null)
                    ? null
                    : channelValues.get(channelNames[i]);
            repetitions[i] = value == null
                    ? ranges[i][1]
                    : clampRepetition(value, ranges[i][0], ranges[i][1]);
        }
        return repetitions;
    }

    private static int clampRepetition(int value, int min, int max) {
        if (value <= 0) {
            return max;
        }
        if (value == 1) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    public static void forEachExternalRepeatOffsets(@NotNull int[] axes,
                                                    @NotNull int[] steps,
                                                    @NotNull int[] repetitions,
                                                    @NotNull Consumer<int[]> consumer) {
        if (axes.length == 0) {
            consumer.accept(new int[]{0, 0, 0});
            return;
        }
        for (int repetition : repetitions) {
            if (repetition <= 0) {
                return;
            }
        }
        int[] indices = new int[repetitions.length];
        boolean more = true;
        while (more) {
            int[] local = {0, 0, 0};
            for (int i = 0; i < indices.length; i++) {
                local[axes[i]] += steps[i] * indices[i];
            }
            consumer.accept(local);
            more = false;
            for (int i = 0; i < indices.length; i++) {
                indices[i]++;
                if (indices[i] < repetitions[i]) {
                    more = true;
                    break;
                }
                indices[i] = 0;
            }
        }
    }

    public static int calculatePreviewCenterFinger(int centerZ, int maxZ, @NotNull int[] repetitions) {
        int finger = -maxZ;
        int limit = Math.min(centerZ, repetitions.length);
        for (int i = 0; i < limit; i++) {
            finger += repetitions[i];
        }
        return finger;
    }

    public static void expandBounds(@NotNull int[] bounds, int x, int y, int z) {
        if (x < bounds[0]) bounds[0] = x;
        if (y < bounds[1]) bounds[1] = y;
        if (z < bounds[2]) bounds[2] = z;
        if (x > bounds[3]) bounds[3] = x;
        if (y > bounds[4]) bounds[4] = y;
        if (z > bounds[5]) bounds[5] = z;
    }

    public static int computeSourceBudget(int remainingWork, int repeats) {
        if (remainingWork <= 0 || repeats <= 0) {
            return 0;
        }
        return Math.max(1, remainingWork / repeats);
    }

    public static int saturateWorkUnits(int sourceProcessed, int repeats) {
        if (sourceProcessed <= 0 || repeats <= 0) {
            return 0;
        }
        long product = (long) sourceProcessed * repeats;
        return product > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) product;
    }

    public static float computeIncrementalProgress(boolean complete,
                                                   int pieceCount,
                                                   int nextPieceIndex,
                                                   boolean hasActivePiece,
                                                   float activeTaskProgress) {
        if (complete || pieceCount <= 0) {
            return 1.0F;
        }
        float completedPieces = hasActivePiece
                ? (nextPieceIndex - 1) + activeTaskProgress
                : nextPieceIndex;
        return Math.min(1.0F, Math.max(0.0F, completedPieces / pieceCount));
    }

    /**
     * Resolve the facing ordinal/index for a previewed controller:
     * in canonical previews ({@code useControllerPreviewFacing == true}) without a live world,
     * use the controller's declared preview facing; with a live world inside a canonical frame,
     * STILL use the declared preview facing rather than leaking world rotation.
     */
    public static int resolveControllerPreviewFacing(boolean useControllerPreviewFacing,
                                                       int controllerPreviewFacing,
                                                       int orientationFacing) {
        return useControllerPreviewFacing ? controllerPreviewFacing : orientationFacing;
    }

    /**
     * Five-pass candidate group selector for {@link PiecePreviewBuilder}.
     * Encodes chosen limited groups as {@code 0..limitedCount-1} and common groups as
     * {@code limitedCount..limitedCount+commonCount-1}, or {@code -1} if none qualifies.
     */
    public static int pickPreviewGroup(int limitedCount,
                                       int commonCount,
                                       @NotNull int[] limitedMinLayer,
                                       @NotNull int[] limitedMaxLayer,
                                       @NotNull int[] limitedMinGlobal,
                                       @NotNull int[] limitedMaxGlobal,
                                       @NotNull int[] limitedPreviewCount,
                                       @NotNull int[] limitedLayerUsed,
                                       @NotNull int[] limitedGlobalUsed,
                                       @NotNull int[] commonPreviewCount,
                                       @NotNull int[] commonGlobalUsed,
                                       @NotNull IntPredicate limitedHasCandidate,
                                       @NotNull IntPredicate commonHasCandidate) {
        // Pass 1: limited groups with positive minLayerCount not yet met (respecting max caps)
        for (int i = 0; i < limitedCount; i++) {
            if (limitedMinLayer[i] <= 0 || limitedLayerUsed[i] >= limitedMinLayer[i]) continue;
            if (!underMaxCaps(limitedGlobalUsed[i], limitedMaxGlobal[i], limitedLayerUsed[i], limitedMaxLayer[i])) continue;
            if (!limitedHasCandidate.test(i)) continue;
            limitedLayerUsed[i]++;
            limitedGlobalUsed[i]++;
            return i;
        }
        // Pass 2: limited groups with minGlobalCount or previewCount quota remaining (respecting max caps)
        for (int i = 0; i < limitedCount; i++) {
            if (limitedMinGlobal[i] == -1 && limitedPreviewCount[i] == -1) continue;
            boolean needPreview = limitedPreviewCount[i] >= 0 && limitedGlobalUsed[i] < limitedPreviewCount[i];
            boolean needMin = limitedMinGlobal[i] > 0 && limitedGlobalUsed[i] < limitedMinGlobal[i];
            if (!needPreview && !needMin) continue;
            if (!underMaxCaps(limitedGlobalUsed[i], limitedMaxGlobal[i], limitedLayerUsed[i], limitedMaxLayer[i])) continue;
            if (!limitedHasCandidate.test(i)) continue;
            limitedGlobalUsed[i]++;
            limitedLayerUsed[i]++;
            return i;
        }
        // Pass 3: common groups with explicit positive previewCount quota remaining
        for (int i = 0; i < commonCount; i++) {
            if (commonPreviewCount[i] <= 0 || commonGlobalUsed[i] >= commonPreviewCount[i]) continue;
            if (!commonHasCandidate.test(i)) continue;
            commonGlobalUsed[i]++;
            return limitedCount + i;
        }
        // Pass 4: unconstrained common groups (previewCount == -1)
        for (int i = 0; i < commonCount; i++) {
            if (commonPreviewCount[i] != -1) continue;
            if (!commonHasCandidate.test(i)) continue;
            return limitedCount + i;
        }
        // Pass 5: limited groups with previewCount == -1, enforcing BOTH maxGlobal AND maxLayer when set
        for (int i = 0; i < limitedCount; i++) {
            if (limitedPreviewCount[i] != -1) continue;
            if (!underMaxCaps(limitedGlobalUsed[i], limitedMaxGlobal[i], limitedLayerUsed[i], limitedMaxLayer[i])) continue;
            if (!limitedHasCandidate.test(i)) continue;
            if (limitedMaxGlobal[i] != -1) limitedGlobalUsed[i]++;
            if (limitedMaxLayer[i] != -1) limitedLayerUsed[i]++;
            return i;
        }
        return -1;
    }

    private static boolean underMaxCaps(int globalUsed, int maxGlobal, int layerUsed, int maxLayer) {
        if (maxGlobal != -1 && globalUsed >= maxGlobal) {
            return false;
        }
        return maxLayer == -1 || layerUsed < maxLayer;
    }
}
