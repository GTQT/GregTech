package gregtech.common.metatileentities.multi.electric;

import gregtech.api.GTValues;

import net.minecraft.util.EnumFacing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure layout, door and cleanliness math for {@link MetaTileEntityCleanroom}.
 * Cell kinds are encoded as {@code int} codes so no enum switch map is generated.
 */
public final class CleanroomLayoutHelper {

    public static final int CELL_CONTROLLER = 0;
    public static final int CELL_BASE_BOUNDARY = 1;
    public static final int CELL_WALL_SLOT = 2;
    public static final int CELL_FOUNDATION = 3;
    public static final int CELL_FILTER = 4;
    public static final int CELL_INTERIOR = 5;

    public static final int MIN_MAX_PROGRESS = 100;
    public static final int MAX_CLEAN_AMOUNT = 100;
    public static final long CLEAN_ENERGY_DRAIN = 4L;

    private CleanroomLayoutHelper() {}

    /**
     * Max progress is {@code (w * l * h) - (w * l)}, at least {@value #MIN_MAX_PROGRESS}; saturates at
     * {@link Integer#MAX_VALUE}. {@code height} is the controller-to-floor distance.
     */
    public static int computeMaxProgress(int width, int length, int height) {
        long footprint = (long) width * (long) length;
        long progress = footprint * (long) height - footprint;
        if (progress > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        return (int) Math.max(MIN_MAX_PROGRESS, progress);
    }

    /**
     * Resolves a preview channel value: missing or non-positive means {@code max}, {@code 1} means {@code min},
     * otherwise clamped into {@code [min, max]}.
     */
    public static int resolveChannelSize(@Nullable Integer value, int min, int max) {
        if (value == null || value <= 0) return max;
        if (value == 1) return min;
        return Math.max(min, Math.min(max, value));
    }

    /** Distance from the centre to the negative edge of a centered span of {@code size} blocks. */
    public static int centeredNegBound(int size) {
        return (size - 1) / 2;
    }

    /** Distance from the centre to the positive edge of a centered span of {@code size} blocks. */
    public static int centeredPosBound(int size) {
        return size - 1 - centeredNegBound(size);
    }

    /** Classifies one cell of the cleanroom box into a {@code CELL_*} code. */
    public static int classifyCell(int lateral, int forward, int depth,
                                   int left, int right, int back, int front, int height) {
        boolean lateralBoundary = lateral == -left || lateral == right;
        boolean forwardBoundary = forward == -back || forward == front;
        boolean center = lateral == 0 && forward == 0;
        if (depth == 0) {
            if (center) return CELL_CONTROLLER;
            return lateralBoundary || forwardBoundary ? CELL_BASE_BOUNDARY : CELL_FILTER;
        }
        if (depth == height) {
            if (lateralBoundary || forwardBoundary) return CELL_BASE_BOUNDARY;
            return center ? CELL_FOUNDATION : CELL_WALL_SLOT;
        }
        if (lateralBoundary && forwardBoundary) return CELL_BASE_BOUNDARY;
        if (lateralBoundary || forwardBoundary) return CELL_WALL_SLOT;
        return CELL_INTERIOR;
    }

    /** Facing of a door leaf after taking hinge side and open state into account. */
    @NotNull
    public static EnumFacing getActualDoorFacing(@NotNull EnumFacing facing, boolean hingeLeft, boolean open) {
        if (!open) return facing;
        return hingeLeft ? facing.rotateY() : facing.rotateYCCW();
    }

    /** {@code 1} if the door neighbours must be checked along X, otherwise {@code 0}. */
    public static int computeDoorCheckX(@NotNull EnumFacing doorFacing, boolean open) {
        int xOffset = Math.abs(doorFacing.getXOffset());
        return open ? xOffset : 1 - xOffset;
    }

    /** Doors face horizontally, so the Z check is the inversion of the X check. */
    public static int computeDoorCheckZ(int checkX) {
        return 1 - checkX;
    }

    /** Whether a neighbouring structure door with {@code otherActual} facing seals {@code ownActual}. */
    public static boolean isDoorPairCompatible(@NotNull EnumFacing ownActual, @NotNull EnumFacing otherActual) {
        return ownActual == otherActual || ownActual.rotateY() == otherActual ||
                ownActual.rotateYCCW() == otherActual;
    }

    /** Clamps a cleanliness value into {@code [0, MAX_CLEAN_AMOUNT]}. */
    public static int clampCleanAmount(int amount) {
        return Math.max(MetaTileEntityCleanroom.MIN_CLEAN_AMOUNT, Math.min(MAX_CLEAN_AMOUNT, amount));
    }

    /** Adds {@code delta} to {@code current} without int overflow and clamps the result. */
    public static int adjustCleanAmount(int current, int delta) {
        long sum = (long) current + (long) delta;
        if (sum <= MetaTileEntityCleanroom.MIN_CLEAN_AMOUNT) return MetaTileEntityCleanroom.MIN_CLEAN_AMOUNT;
        return sum >= MAX_CLEAN_AMOUNT ? MAX_CLEAN_AMOUNT : (int) sum;
    }

    /** Clamps a floor voltage tier into {@code [LV, MAX]}. */
    public static int computeCleanEnergyTier(int floorTier) {
        return Math.min(GTValues.MAX, Math.max(GTValues.LV, floorTier));
    }

    /** EU drained per cycle: a trickle when clean, otherwise the full amperage of the (clamped) tier. */
    public static long computeEnergyDrain(boolean clean, int tier) {
        if (clean) return CLEAN_ENERGY_DRAIN;
        return GTValues.VA[computeCleanEnergyTier(tier)];
    }
}
