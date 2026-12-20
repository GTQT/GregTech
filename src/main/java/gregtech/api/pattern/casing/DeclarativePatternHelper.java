package gregtech.api.pattern.casing;

import gregtech.api.util.RelativeDirection;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure, bootstrap-free helpers extracted from {@link DeclarativePatternBuilder}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class DeclarativePatternHelper {

    private DeclarativePatternHelper() {}

    public static int countSymbolInPattern(@Nullable String[][] pattern, char symbol) {
        if (pattern == null) {
            return 0;
        }
        int count = 0;
        for (String[] aisle : pattern) {
            count += countSymbolInAisle(aisle, 1, symbol);
        }
        return count;
    }

    public static int countSymbolInAisle(@Nullable String[] aisle, int repeatCount, char symbol) {
        if (aisle == null || repeatCount <= 0) {
            return 0;
        }
        int perSlice = 0;
        for (String row : aisle) {
            if (row == null) {
                continue;
            }
            for (int i = 0; i < row.length(); i++) {
                if (row.charAt(i) == symbol) {
                    perSlice++;
                }
            }
        }
        long expanded = (long) perSlice * repeatCount;
        return expanded > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) expanded;
    }

    public static int computeExpandedDepth(@NotNull int[] repeatCounts) {
        long total = 0L;
        for (int repeatCount : repeatCounts) {
            if (repeatCount > 0) {
                total += repeatCount;
            }
        }
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    @NotNull
    public static int[] aisleUnitVector(@Nullable RelativeDirection dir) {
        if (dir == null) {
            throw new IllegalArgumentException("Aisle direction must not be null");
        }
        if (dir == RelativeDirection.UP) {
            return new int[]{0, 1, 0};
        }
        if (dir == RelativeDirection.DOWN) {
            return new int[]{0, -1, 0};
        }
        if (dir == RelativeDirection.RIGHT) {
            return new int[]{1, 0, 0};
        }
        if (dir == RelativeDirection.LEFT) {
            return new int[]{-1, 0, 0};
        }
        if (dir == RelativeDirection.BACK) {
            return new int[]{0, 0, 1};
        }
        if (dir == RelativeDirection.FRONT) {
            return new int[]{0, 0, -1};
        }
        throw new IllegalArgumentException("Unsupported aisle direction: " + dir);
    }

    @NotNull
    public static int[] computeTraversalStep(@NotNull RelativeDirection dir, int expandedDepth, int direction) {
        int[] unit = aisleUnitVector(dir);
        int delta = expandedDepth * direction;
        return new int[]{unit[0] * delta, unit[1] * delta, unit[2] * delta};
    }

    public static int computeBackwardBaseOffset(int anchorOffset, int pieceExpandedDepth) {
        return anchorOffset - pieceExpandedDepth;
    }

    public static int computeMinCasings(int totalSlots, int explicitMinCasings, @NotNull int[] maxCounts) {
        int floor = Math.max(0, explicitMinCasings);
        long maxSum = 0L;
        for (int maxCount : maxCounts) {
            if (maxCount < 0) {
                return floor;
            }
            maxSum += maxCount;
        }
        long clampedTotal = Math.max(0L, totalSlots);
        long cappedSum = Math.min(clampedTotal, maxSum);
        int autoMin = (int) (clampedTotal - cappedSum);
        return Math.max(floor, autoMin);
    }

    public static int computeEnergyIoMaxTotal(int maxPerType) {
        if (maxPerType < 0) {
            return -1;
        }
        return (int) Math.min(Integer.MAX_VALUE, maxPerType * 2L);
    }

    @Nullable
    public static String resolveUniformAisleChannel(@Nullable String[] channelNames) {
        if (channelNames == null || channelNames.length == 0) {
            return null;
        }
        String resolved = null;
        for (String name : channelNames) {
            if (name == null) {
                continue;
            }
            if (resolved == null) {
                resolved = name;
            } else if (!resolved.equals(name)) {
                throw new IllegalArgumentException(
                        "Conflicting aisle channel names in repeatable piece: " + resolved + " vs " + name);
            }
        }
        return resolved;
    }

    @NotNull
    public static int[][] unpackFlatRepeatRanges(@NotNull int[] flatRanges) {
        if ((flatRanges.length & 1) != 0) {
            throw new IllegalArgumentException(
                    "repeatRange expects an even number of bounds, got " + flatRanges.length);
        }
        int count = flatRanges.length / 2;
        int[][] unpacked = new int[count][2];
        for (int i = 0; i < count; i++) {
            int min = flatRanges[i * 2];
            int max = flatRanges[i * 2 + 1];
            if (min < 0 || max < min) {
                throw new IllegalArgumentException(
                        "Invalid repeat range [" + min + ", " + max + "] at axis " + i);
            }
            unpacked[i][0] = min;
            unpacked[i][1] = max;
        }
        return unpacked;
    }

    public static void validateExactRepeatCount(int exactCount) {
        if (exactCount < 1) {
            throw new IllegalArgumentException("Exact repeat count must be at least 1!");
        }
    }

    /**
     * Validate hatch count bounds. Returns {@code false} when the hatch is explicitly disabled
     * ({@code minCount == 0 && maxCount == 0}), or {@code true} when it should be registered.
     */
    public static boolean validateHatchCounts(int minCount, int maxCount) {
        if (minCount < 0) {
            throw new IllegalArgumentException("Hatch minCount must be >= 0, got " + minCount);
        }
        if (maxCount < -1) {
            throw new IllegalArgumentException("Hatch maxCount must be >= -1, got " + maxCount);
        }
        if (maxCount == 0) {
            if (minCount > 0) {
                throw new IllegalArgumentException(
                        "Hatch minCount (" + minCount + ") cannot exceed maxCount (0)");
            }
            return false;
        }
        if (maxCount > 0 && maxCount < minCount) {
            throw new IllegalArgumentException(
                    "Hatch minCount (" + minCount + ") cannot exceed maxCount (" + maxCount + ")");
        }
        return true;
    }

    public static boolean hasCustomCenterOffset(@Nullable int[] centerOffset) {
        if (centerOffset == null) {
            return false;
        }
        for (int value : centerOffset) {
            if (value != 0) {
                return true;
            }
        }
        return false;
    }
}
