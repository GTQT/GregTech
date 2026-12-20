package gregtech.api.pattern.element;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * Pure, bootstrap-free validation and geometry helpers extracted from {@link StructureDefinition}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class StructureDefinitionMathHelper {

    private StructureDefinitionMathHelper() {}

    public static void validateAbilityRange(int min, int max) {
        if (min < 0 || max < -1 || (max >= 0 && max < min)) {
            throw new IllegalArgumentException("Invalid ability range [" + min + ", " + max + "]");
        }
    }

    @NotNull
    public static int[] addAbilityLimits(@NotNull int[] left, @NotNull int[] right) {
        long minSum = (long) left[0] + right[0];
        int mergedMin = minSum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) minSum;
        int mergedMax;
        if (left[1] < 0 || right[1] < 0) {
            mergedMax = -1;
        } else {
            long maxSum = (long) left[1] + right[1];
            mergedMax = maxSum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) maxSum;
        }
        return new int[]{mergedMin, mergedMax};
    }

    @NotNull
    public static int[][] unpackFlatRanges(@NotNull int[] flatRanges) {
        if ((flatRanges.length & 1) != 0) {
            throw new IllegalArgumentException(
                    "repeatRange expects an even number of bounds, got " + flatRanges.length);
        }
        int count = flatRanges.length / 2;
        int[][] ranges = new int[count][2];
        for (int i = 0; i < count; i++) {
            int min = flatRanges[i * 2];
            int max = flatRanges[i * 2 + 1];
            if (min < 0 || max < min) {
                throw new IllegalArgumentException(
                        "Invalid repeat range [" + min + ", " + max + "] at index " + i);
            }
            ranges[i][0] = min;
            ranges[i][1] = max;
        }
        return ranges;
    }

    @NotNull
    public static int[] validateAnchorStep(@Nullable int[] anchorStep) {
        if (anchorStep == null || anchorStep.length != 3) {
            throw new IllegalArgumentException("anchorStep must contain right, up and back components");
        }
        return anchorStep.clone();
    }

    public static void validateRepeatSpec(@NotNull String name,
                                          @NotNull int[] axes,
                                          @NotNull int[][] ranges,
                                          @NotNull int[] steps) {
        if (axes.length != ranges.length || axes.length != steps.length) {
            throw new IllegalStateException("Piece '" + name
                    + "' repeat axes, ranges and steps must have equal lengths");
        }
        Set<Integer> seenAxes = new HashSet<>();
        for (int i = 0; i < axes.length; i++) {
            if (axes[i] < 0 || axes[i] > 2 || !seenAxes.add(axes[i])) {
                throw new IllegalStateException("Piece '" + name + "' has invalid repeat axis " + axes[i]);
            }
            if (ranges[i] == null || ranges[i].length != 2
                    || ranges[i][0] < 0 || ranges[i][1] < ranges[i][0]) {
                throw new IllegalStateException("Piece '" + name + "' has invalid repeat range at index " + i);
            }
            if (steps[i] == 0 && ranges[i][1] > 1) {
                throw new IllegalStateException("Piece '" + name + "' repeats with a zero step at index " + i);
            }
        }
    }

    public static void validatePieceRegistration(@NotNull String name,
                                                 boolean duplicate,
                                                 @Nullable String anchorName,
                                                 boolean anchorResolved,
                                                 boolean optional,
                                                 boolean repeatable,
                                                 boolean hasVariableTemplateRepeats) {
        if (name.isEmpty() || duplicate) {
            throw new IllegalStateException("Piece names must be non-empty and unique: '" + name + "'");
        }
        if (anchorName != null && !anchorResolved) {
            throw new IllegalStateException("Piece '" + name + "' references unresolved anchor '"
                    + anchorName + "'");
        }
        if (optional && (repeatable || anchorName != null || hasVariableTemplateRepeats)) {
            throw new IllegalStateException("Optional piece '" + name
                    + "' must be fixed and use a static placement");
        }
    }

    @NotNull
    public static int[] computePieceSizeExtents(@NotNull String pieceName,
                                                int xLength,
                                                int yLength,
                                                @NotNull int[] aisleMins,
                                                @NotNull int[] aisleMaxs,
                                                @Nullable int[] axes,
                                                @Nullable int[][] ranges,
                                                @Nullable int[] steps) {
        long palmMin = xLength;
        long palmMax = xLength;
        long thumbMin = yLength;
        long thumbMax = yLength;
        long fingerMin = 0L;
        long fingerMax = 0L;
        for (int i = 0; i < aisleMins.length; i++) {
            fingerMin += Math.max(0, aisleMins[i]);
            fingerMax += Math.max(0, aisleMaxs[i]);
        }
        if (axes != null && ranges != null && steps != null) {
            boolean alwaysZero = false;
            boolean canBeZero = false;
            for (int i = 0; i < axes.length; i++) {
                if (ranges[i][1] == 0) {
                    alwaysZero = true;
                }
                if (ranges[i][0] == 0) {
                    canBeZero = true;
                }
            }
            if (alwaysZero) {
                return new int[]{0, 0, 0, 0, 0, 0};
            }
            if (canBeZero) {
                palmMin = 0L;
                thumbMin = 0L;
                fingerMin = 0L;
            }
            for (int i = 0; i < axes.length; i++) {
                long absStep = Math.abs((long) steps[i]);
                long minExtra = Math.max(0L, ranges[i][0] - 1L);
                long maxExtra = Math.max(0L, ranges[i][1] - 1L);
                long minGrowth = saturatingMul(absStep, minExtra);
                long maxGrowth = saturatingMul(absStep, maxExtra);
                if (axes[i] == 0) {
                    if (!canBeZero) palmMin = saturatingAdd(palmMin, minGrowth);
                    palmMax = saturatingAdd(palmMax, maxGrowth);
                } else if (axes[i] == 1) {
                    if (!canBeZero) thumbMin = saturatingAdd(thumbMin, minGrowth);
                    thumbMax = saturatingAdd(thumbMax, maxGrowth);
                } else if (axes[i] == 2) {
                    if (!canBeZero) fingerMin = saturatingAdd(fingerMin, minGrowth);
                    fingerMax = saturatingAdd(fingerMax, maxGrowth);
                } else {
                    throw new IllegalStateException(
                            "Invalid repeat axis " + axes[i] + " in piece '" + pieceName + "'");
                }
            }
        }
        return new int[]{
                clampInt(palmMin), clampInt(palmMax),
                clampInt(thumbMin), clampInt(thumbMax),
                clampInt(fingerMin), clampInt(fingerMax)
        };
    }

    @NotNull
    public static int[][] enumerateRepeatCornerOffsets(@NotNull int[] axes,
                                                       @NotNull int[][] ranges,
                                                       @NotNull int[] steps) {
        for (int i = 0; i < axes.length; i++) {
            if (ranges[i][1] <= 0) {
                return new int[0][3];
            }
        }
        int cornerCount = 1 << axes.length;
        int[][] corners = new int[cornerCount][3];
        for (int mask = 0; mask < cornerCount; mask++) {
            for (int i = 0; i < axes.length; i++) {
                int repeatIndex = (mask & (1 << i)) == 0 ? 0 : ranges[i][1] - 1;
                corners[mask][axes[i]] += steps[i] * repeatIndex;
            }
        }
        return corners;
    }

    private static long saturatingMul(long a, long b) {
        if (a == 0L || b == 0L) {
            return 0L;
        }
        return a > Integer.MAX_VALUE / b ? Integer.MAX_VALUE : a * b;
    }

    private static long saturatingAdd(long a, long b) {
        long sum = a + b;
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : sum;
    }

    private static int clampInt(long value) {
        if (value <= 0L) {
            return 0;
        }
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }
}
