package gregtech.api.pattern;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Predicate;

/**
 * Pure, bootstrap-free repetition math extracted from {@link RepeatGroupPiece}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class RepeatGroupMathHelper {

    private RepeatGroupMathHelper() {}

    public static void validateRepeatSpec(@NotNull int[] axes,
                                          @NotNull int[][] ranges,
                                          @NotNull int[] steps,
                                          @NotNull int[] centerOffset) {
        if (axes.length != ranges.length || axes.length != steps.length) {
            throw new IllegalArgumentException(
                    "RepeatGroupPiece axes, ranges, and steps must have equal lengths");
        }
        if (centerOffset.length != 3 && centerOffset.length != 5) {
            throw new IllegalArgumentException(
                    "RepeatGroupPiece centerOffset must have length 3 or 5, got " + centerOffset.length);
        }
        for (int i = 0; i < axes.length; i++) {
            if (axes[i] < 0 || axes[i] > 2) {
                throw new IllegalArgumentException("Invalid repeat axis " + axes[i]);
            }
            if (ranges[i] == null || ranges[i].length != 2
                    || ranges[i][0] < 0 || ranges[i][1] < ranges[i][0]) {
                throw new IllegalArgumentException("Invalid repeat range at index " + i);
            }
        }
    }

    public static boolean sameReps(@NotNull int[] left, @Nullable int[] right) {
        if (right == null || left.length != right.length) {
            return false;
        }
        for (int i = 0; i < left.length; i++) {
            if (left[i] != right[i]) {
                return false;
            }
        }
        return true;
    }

    public static boolean isUsablePreferredReps(@Nullable int[] reps, @NotNull int[][] repeatRanges) {
        if (reps == null || reps.length != repeatRanges.length) {
            return false;
        }
        for (int i = 0; i < reps.length; i++) {
            if (reps[i] < repeatRanges[i][0] || reps[i] > repeatRanges[i][1]) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    public static int[] selectPreferredReps(@Nullable int[] priorReps,
                                            @Nullable int[] lastReps,
                                            @NotNull int[][] repeatRanges) {
        if (isUsablePreferredReps(priorReps, repeatRanges)) {
            return priorReps.clone();
        }
        return isUsablePreferredReps(lastReps, repeatRanges) ? lastReps.clone() : null;
    }

    @NotNull
    public static int[] buildRepeatCandidates(int min, int max, @Nullable Integer preferred) {
        if (max < min) {
            throw new IllegalArgumentException("Repeat max (" + max + ") < min (" + min + ")");
        }
        int[] candidates = new int[max - min + 1];
        boolean[] added = new boolean[candidates.length];
        int count = 0;
        if (preferred != null && preferred >= min && preferred <= max) {
            int limit = Math.max(preferred - min, max - preferred);
            for (int delta = 0; delta <= limit; delta++) {
                if (delta == 0) {
                    count = addCandidate(candidates, added, count, min, max, preferred);
                } else {
                    count = addCandidate(candidates, added, count, min, max, preferred + delta);
                    count = addCandidate(candidates, added, count, min, max, preferred - delta);
                }
            }
        }
        for (int r = max; r >= min; r--) {
            count = addCandidate(candidates, added, count, min, max, r);
        }
        return candidates;
    }

    private static int addCandidate(int[] candidates, boolean[] added, int count,
                                    int min, int max, int value) {
        if (value < min || value > max) {
            return count;
        }
        int idx = value - min;
        if (added[idx]) {
            return count;
        }
        added[idx] = true;
        candidates[count] = value;
        return count + 1;
    }

    public static boolean visitRepeatOffsets(@NotNull int[] repeatAxes,
                                             @NotNull int[] stepSizes,
                                             @NotNull int[] reps,
                                             @NotNull Predicate<int[]> visitor) {
        if (repeatAxes.length == 0) {
            return visitor.test(new int[]{0, 0, 0});
        }
        for (int i = 0; i < repeatAxes.length; i++) {
            if (reps[i] <= 0) {
                return true;
            }
        }
        int[] currentIndices = new int[repeatAxes.length];
        boolean hasMore = true;
        while (hasMore) {
            int[] local = {0, 0, 0};
            for (int i = 0; i < repeatAxes.length; i++) {
                local[repeatAxes[i]] += stepSizes[i] * currentIndices[i];
            }
            if (!visitor.test(local)) {
                return false;
            }
            hasMore = false;
            for (int i = 0; i < repeatAxes.length; i++) {
                currentIndices[i]++;
                if (currentIndices[i] < reps[i]) {
                    hasMore = true;
                    break;
                }
                currentIndices[i] = 0;
            }
        }
        return true;
    }

    @NotNull
    public static int[] computeAxisBoundaryLocalOffset(int axis, int stepSize, int repeatCount) {
        int[] local = {0, 0, 0};
        if (repeatCount <= 0) {
            return local;
        }
        local[axis] = stepSize * (repeatCount - 1);
        return local;
    }

    @NotNull
    public static int[] resolveRepetitions(@NotNull int[][] repeatRanges,
                                           @Nullable String[] repeatChannelNames,
                                           @Nullable Map<String, Integer> channelValues) {
        int[] reps = new int[repeatRanges.length];
        for (int i = 0; i < repeatRanges.length; i++) {
            reps[i] = repeatRanges[i][1];
        }
        if (channelValues != null && repeatChannelNames != null) {
            for (int i = 0; i < repeatChannelNames.length && i < repeatRanges.length; i++) {
                String name = repeatChannelNames[i];
                if (name == null) {
                    continue;
                }
                Integer val = channelValues.get(name);
                if (val == null) {
                    continue;
                }
                int min = repeatRanges[i][0];
                int max = repeatRanges[i][1];
                reps[i] = val <= 0 ? max : (val == 1 ? min : Math.max(min, Math.min(max, val)));
            }
        }
        return reps;
    }
}
