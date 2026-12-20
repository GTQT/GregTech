package gregtech.api.pattern;

import gregtech.api.util.RelativeDirection;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntPredicate;

/**
 * Pure, bootstrap-free geometry helpers extracted from {@link MultiblockShapeInfo},
 * {@link PreviewFacingResolver}, and {@link PieceTemplateCompiler}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class StructureShapeGeometryHelper {

    private StructureShapeGeometryHelper() {}

    public static int directionAxisBit(@Nullable RelativeDirection direction) {
        if (direction == null) {
            throw new IllegalArgumentException("Direction must not be null");
        }
        if (direction == RelativeDirection.UP || direction == RelativeDirection.DOWN) {
            return 0x1;
        }
        if (direction == RelativeDirection.LEFT || direction == RelativeDirection.RIGHT) {
            return 0x2;
        }
        if (direction == RelativeDirection.FRONT || direction == RelativeDirection.BACK) {
            return 0x4;
        }
        throw new IllegalArgumentException("Unsupported direction: " + direction);
    }

    public static void validateOrthogonalDirections(@Nullable RelativeDirection one,
                                                    @Nullable RelativeDirection two,
                                                    @Nullable RelativeDirection three) {
        int flags = directionAxisBit(one) | directionAxisBit(two) | directionAxisBit(three);
        if (flags != 0x7) {
            throw new IllegalArgumentException("The directions must be on different axes!");
        }
    }

    @NotNull
    public static int[] validateRectangularShape(@Nullable String[][] shape) {
        if (shape == null || shape.length == 0) {
            throw new IllegalArgumentException("Shape must contain at least one aisle");
        }
        int maxZ = shape.length;
        String[] firstAisle = shape[0];
        if (firstAisle == null || firstAisle.length == 0) {
            throw new IllegalArgumentException("Shape aisle must contain at least one row");
        }
        int maxY = firstAisle.length;
        if (firstAisle[0] == null || firstAisle[0].isEmpty()) {
            throw new IllegalArgumentException("Shape row must not be null or empty");
        }
        int maxX = firstAisle[0].length();
        for (int z = 0; z < maxZ; z++) {
            String[] aisle = shape[z];
            if (aisle == null || aisle.length != maxY) {
                throw new IllegalArgumentException(
                        "Expected aisle height " + maxY + " at z=" + z);
            }
            for (int y = 0; y < maxY; y++) {
                String row = aisle[y];
                if (row == null || row.length() != maxX) {
                    throw new IllegalArgumentException(
                            "Expected row width " + maxX + " at z=" + z + ", y=" + y);
                }
            }
        }
        return new int[]{maxX, maxY, maxZ};
    }

    public static int computeAxisAddition(int endCoord) {
        return endCoord < 0 ? -endCoord - 1 : 0;
    }

    public static int computeAxisBound(int endCoord) {
        return Math.abs(endCoord);
    }

    @NotNull
    public static int[] computeAdditionOffset(int endX, int endY, int endZ) {
        return new int[]{
                computeAxisAddition(endX),
                computeAxisAddition(endY),
                computeAxisAddition(endZ)
        };
    }

    @NotNull
    public static int[] computeBoundExtents(int endX, int endY, int endZ) {
        return new int[]{
                computeAxisBound(endX),
                computeAxisBound(endY),
                computeAxisBound(endZ)
        };
    }

    /**
     * Pick the first facing index {@code 0..facingCount-1} that is both valid and exposed (unoccupied).
     * Returns {@code -1} if no facing qualifies.
     */
    public static int findExposedFacing(int facingCount,
                                        @NotNull IntPredicate isValidFacing,
                                        @NotNull IntPredicate isNeighborOccupied) {
        for (int i = 0; i < facingCount; i++) {
            if (isValidFacing.test(i) && !isNeighborOccupied.test(i)) {
                return i;
            }
        }
        return -1;
    }
}
