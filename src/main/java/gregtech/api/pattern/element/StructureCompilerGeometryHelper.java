package gregtech.api.pattern.element;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntPredicate;

/**
 * Pure, bootstrap-free geometry and strategy helpers extracted from {@link StructureCompiler}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class StructureCompilerGeometryHelper {

    public static final int MASK_TENSOR_PRODUCT = 1;
    public static final int MASK_AXIS_SEPARABLE = 2;

    public static final int STRATEGY_SLIDING_1D = 0;
    public static final int STRATEGY_INDEPENDENT_1D = 1;
    public static final int STRATEGY_NESTED_BACKTRACKING = 2;

    private StructureCompilerGeometryHelper() {}

    @NotNull
    public static int[] dimensions(@Nullable String[][] pattern) {
        if (pattern == null || pattern.length == 0 || pattern[0] == null) {
            return new int[]{0, 0, 0};
        }
        int z = pattern.length;
        int y = pattern[0].length;
        int x = (y == 0 || pattern[0][0] == null) ? 0 : pattern[0][0].length();
        return new int[]{x, y, z};
    }

    public static boolean isRectangular(@Nullable String[][] pattern) {
        int[] dims = dimensions(pattern);
        if (pattern == null || dims[0] == 0 || dims[1] == 0 || dims[2] == 0) {
            return false;
        }
        for (String[] aisle : pattern) {
            if (aisle == null || aisle.length != dims[1]) {
                return false;
            }
            for (String row : aisle) {
                if (row == null || row.length() != dims[0]) {
                    return false;
                }
            }
        }
        return true;
    }

    public static int analyzeShapeFlags(@Nullable String[][] pattern,
                                        @NotNull int[] repeatAxes,
                                        @NotNull IntPredicate symbolProbeable) {
        if (pattern == null || pattern.length == 0) {
            return MASK_TENSOR_PRODUCT | MASK_AXIS_SEPARABLE;
        }
        if (!isRectangular(pattern)) {
            return 0;
        }
        int marker = findFirstNonSpace(pattern);
        if (marker < 0) {
            return 0;
        }
        int flags = 0;
        if (isUniformSolid(pattern, (char) marker) && symbolProbeable.test(marker)) {
            flags |= MASK_TENSOR_PRODUCT;
        }
        boolean axisSeparable = allNonSpaceProbeable(pattern, symbolProbeable)
                && repeatAxesHaveBoundaryCells(pattern, repeatAxes)
                && isAxisSeparableMask(pattern, repeatAxes);
        if (axisSeparable) {
            flags |= MASK_AXIS_SEPARABLE;
        }
        return flags;
    }

    public static boolean isTensorProductFlag(int flags) {
        return (flags & MASK_TENSOR_PRODUCT) != 0;
    }

    public static boolean isAxisSeparableFlag(int flags) {
        return (flags & MASK_AXIS_SEPARABLE) != 0;
    }

    private static int findFirstNonSpace(@NotNull String[][] pattern) {
        for (String[] aisle : pattern) {
            for (String row : aisle) {
                for (int i = 0; i < row.length(); i++) {
                    char c = row.charAt(i);
                    if (c != ' ') {
                        return c;
                    }
                }
            }
        }
        return -1;
    }

    public static boolean isUniformSolid(@NotNull String[][] pattern, char marker) {
        for (String[] aisle : pattern) {
            for (String row : aisle) {
                for (int i = 0; i < row.length(); i++) {
                    if (row.charAt(i) != marker) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean allNonSpaceProbeable(@NotNull String[][] pattern,
                                                @NotNull IntPredicate symbolProbeable) {
        for (String[] aisle : pattern) {
            for (String row : aisle) {
                for (int i = 0; i < row.length(); i++) {
                    char c = row.charAt(i);
                    if (c != ' ' && !symbolProbeable.test(c)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public static boolean repeatAxesHaveBoundaryCells(@NotNull String[][] pattern, @NotNull int[] repeatAxes) {
        int[] dims = dimensions(pattern);
        for (int axis : repeatAxes) {
            if (axis < 0 || axis >= dims.length || dims[axis] <= 0
                    || !sliceHasNonSpace(pattern, axis, dims[axis] - 1)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isAxisSeparableMask(@NotNull String[][] pattern, @NotNull int[] repeatAxes) {
        return isUniformFilledMask(pattern)
                || isBoundaryShellMask(pattern)
                || isLayeredMask(pattern)
                || repeatAxesShareSliceMasks(pattern, repeatAxes);
    }

    public static boolean isUniformFilledMask(@NotNull String[][] pattern) {
        int[] dims = dimensions(pattern);
        for (int z = 0; z < dims[2]; z++) {
            for (int y = 0; y < dims[1]; y++) {
                for (int x = 0; x < dims[0]; x++) {
                    if (pattern[z][y].charAt(x) == ' ') {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public static boolean isBoundaryShellMask(@NotNull String[][] pattern) {
        int[] dims = dimensions(pattern);
        int activeDimensions = 0;
        for (int dim : dims) {
            if (dim > 1) {
                activeDimensions++;
            }
        }
        if (activeDimensions == 0) {
            return false;
        }
        for (int z = 0; z < dims[2]; z++) {
            for (int y = 0; y < dims[1]; y++) {
                for (int x = 0; x < dims[0]; x++) {
                    boolean expected = isBoundaryCoordinate(x, dims[0])
                            || isBoundaryCoordinate(y, dims[1])
                            || isBoundaryCoordinate(z, dims[2]);
                    if (expected != (pattern[z][y].charAt(x) != ' ')) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public static boolean isBoundaryCoordinate(int coordinate, int length) {
        return length > 1 && (coordinate == 0 || coordinate == length - 1);
    }

    public static boolean isLayeredMask(@NotNull String[][] pattern) {
        for (int axis = 0; axis < 3; axis++) {
            if (hasOnlyFullOrEmptySlices(pattern, axis)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasOnlyFullOrEmptySlices(@NotNull String[][] pattern, int axis) {
        int[] dims = dimensions(pattern);
        int length = dims[axis];
        if (length <= 1) {
            return false;
        }
        boolean hasFilled = false;
        boolean hasEmpty = false;
        int area = sliceArea(dims, axis);
        for (int slice = 0; slice < length; slice++) {
            int filled = countFilledInSlice(pattern, axis, slice);
            if (filled == 0) {
                hasEmpty = true;
            } else if (filled == area) {
                hasFilled = true;
            } else {
                return false;
            }
        }
        return hasFilled && hasEmpty;
    }

    public static int countFilledInSlice(@NotNull String[][] pattern, int axis, int slice) {
        int[] dims = dimensions(pattern);
        int filled = 0;
        for (int z = 0; z < dims[2]; z++) {
            for (int y = 0; y < dims[1]; y++) {
                for (int x = 0; x < dims[0]; x++) {
                    if (coordinateForAxis(axis, x, y, z) == slice
                            && pattern[z][y].charAt(x) != ' ') {
                        filled++;
                    }
                }
            }
        }
        return filled;
    }

    public static int sliceArea(@NotNull int[] dims, int axis) {
        int area = 1;
        for (int i = 0; i < dims.length; i++) {
            if (i != axis) {
                area *= dims[i];
            }
        }
        return area;
    }

    public static boolean repeatAxesShareSliceMasks(@NotNull String[][] pattern, @NotNull int[] repeatAxes) {
        for (int axis : repeatAxes) {
            if (!axisSharesSliceMask(pattern, axis)) {
                return false;
            }
        }
        return true;
    }

    public static boolean axisSharesSliceMask(@NotNull String[][] pattern, int axis) {
        int[] dims = dimensions(pattern);
        int length = dims[axis];
        if (length <= 0) {
            return false;
        }
        int referenceSlice = firstNonEmptySlice(pattern, axis, length);
        if (referenceSlice < 0) {
            return false;
        }
        for (int slice = 0; slice < length; slice++) {
            if (sliceHasNonSpace(pattern, axis, slice)
                    && !sameSliceMask(pattern, axis, referenceSlice, slice)) {
                return false;
            }
        }
        return true;
    }

    public static int firstNonEmptySlice(@NotNull String[][] pattern, int axis, int length) {
        for (int slice = 0; slice < length; slice++) {
            if (sliceHasNonSpace(pattern, axis, slice)) {
                return slice;
            }
        }
        return -1;
    }

    public static boolean sliceHasNonSpace(@NotNull String[][] pattern, int axis, int slice) {
        int[] dims = dimensions(pattern);
        for (int z = 0; z < dims[2]; z++) {
            for (int y = 0; y < dims[1]; y++) {
                for (int x = 0; x < dims[0]; x++) {
                    if (coordinateForAxis(axis, x, y, z) == slice
                            && pattern[z][y].charAt(x) != ' ') {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static boolean sameSliceMask(@NotNull String[][] pattern, int axis,
                                        int referenceSlice, int candidateSlice) {
        int[] dims = dimensions(pattern);
        for (int z = 0; z < dims[2]; z++) {
            for (int y = 0; y < dims[1]; y++) {
                for (int x = 0; x < dims[0]; x++) {
                    if (coordinateForAxis(axis, x, y, z) != referenceSlice) {
                        continue;
                    }
                    int cx = axis == 0 ? candidateSlice : x;
                    int cy = axis == 1 ? candidateSlice : y;
                    int cz = axis == 2 ? candidateSlice : z;
                    if ((pattern[z][y].charAt(x) != ' ') != (pattern[cz][cy].charAt(cx) != ' ')) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public static int coordinateForAxis(int axis, int x, int y, int z) {
        if (axis == 0) {
            return x;
        }
        if (axis == 1) {
            return y;
        }
        if (axis == 2) {
            return z;
        }
        return -1;
    }

    public static int pickStrategyCode(int repeatAxisCount, boolean axisSeparable) {
        if (repeatAxisCount == 1) {
            return STRATEGY_SLIDING_1D;
        }
        return axisSeparable ? STRATEGY_INDEPENDENT_1D : STRATEGY_NESTED_BACKTRACKING;
    }

    @NotNull
    public static int[] mergeAbilityLimit(@Nullable int[] existing, int min, int max) {
        int safeMin = Math.max(0, min);
        if (existing == null) {
            return new int[]{safeMin, max};
        }
        int mergedMin = Math.max(existing[0], safeMin);
        int mergedMax;
        if (existing[1] >= 0 && max < 0) {
            mergedMax = existing[1];
        } else if (existing[1] < 0) {
            mergedMax = max;
        } else {
            mergedMax = Math.max(existing[1], max);
        }
        return new int[]{mergedMin, mergedMax};
    }

    @NotNull
    public static int[] resolveEffectiveCenterOffset(boolean hasCenter,
                                                     @NotNull int[] pieceCenterOffset,
                                                     @Nullable int[] referenceCenterOffset) {
        if (!hasCenter && referenceCenterOffset != null
                && pieceCenterOffset[0] == 0
                && pieceCenterOffset[1] == 0
                && pieceCenterOffset[2] == 0) {
            return referenceCenterOffset.clone();
        }
        return pieceCenterOffset.clone();
    }

    @NotNull
    public static int[] expandLocalPieceBounds(int ox, int oy, int oz,
                                               int palm, int thumb, int finger,
                                               int cx, int cy, int cMinZ, int cMaxZ,
                                               @NotNull int[] axes,
                                               @NotNull int[][] ranges,
                                               @NotNull int[] steps) {
        int minShiftX = 0, minShiftY = 0, minShiftZ = 0;
        int maxShiftX = 0, maxShiftY = 0, maxShiftZ = 0;
        for (int i = 0; i < axes.length; i++) {
            int maxRepeat = ranges[i][1];
            if (maxRepeat <= 1) {
                continue;
            }
            int span = steps[i] * (maxRepeat - 1);
            int low = Math.min(0, span);
            int high = Math.max(0, span);
            if (axes[i] == 0) {
                minShiftX += low;
                maxShiftX += high;
            } else if (axes[i] == 1) {
                minShiftY += low;
                maxShiftY += high;
            } else if (axes[i] == 2) {
                minShiftZ += low;
                maxShiftZ += high;
            }
        }
        int minX = ox - cx + minShiftX;
        int minY = oy - cy + minShiftY;
        int minZ = oz - cMaxZ + minShiftZ;
        int maxX = ox + palm - 1 - cx + maxShiftX;
        int maxY = oy + thumb - 1 - cy + maxShiftY;
        int maxZ = oz + finger - 1 - cMinZ + maxShiftZ;
        return new int[]{minX, minY, minZ, maxX, maxY, maxZ};
    }
}
