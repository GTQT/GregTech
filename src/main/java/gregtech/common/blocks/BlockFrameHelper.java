package gregtech.common.blocks;

import org.jetbrains.annotations.NotNull;

import java.util.function.IntUnaryOperator;

/**
 * Pure Java 8 climbing-physics, pipe-framing, and vertical-stacking helper for {@link BlockFrame}
 * with zero static initialization.
 */
public final class BlockFrameHelper {

    public static final int MAX_STACK_SEARCH_HEIGHT = 32;
    public static final double MAX_HORIZONTAL_MOTION = 0.15D;
    public static final double MIN_FALL_MOTION_Y = -0.15D;
    public static final double CLIMB_MOTION_Y = 0.3D;

    public static final int CELL_FRAME = 0;
    public static final int CELL_FRAMED_PIPE = 1;
    public static final int CELL_PLACEABLE = 2;
    public static final int CELL_UNFRAMED_PIPE = 3;
    public static final int CELL_BLOCKED = 4;

    public static final int STACK_NONE = 0;
    public static final int STACK_PLACE_BLOCK = 1;
    public static final int STACK_ATTACH_PIPE = 2;

    private static final int ACTION_MASK = 0x3;

    private BlockFrameHelper() {}

    public static boolean canReplaceFrameWithPipe(float pipeThickness) {
        return pipeThickness < 1.0F;
    }

    public static float computePlaceSoundVolume(float baseVolume) {
        return (baseVolume + 1.0F) / 2.0F;
    }

    public static float computePlaceSoundPitch(float basePitch) {
        return basePitch * 0.8F;
    }

    public static double clampHorizontalMotion(double motion) {
        if (motion < -MAX_HORIZONTAL_MOTION) {
            return -MAX_HORIZONTAL_MOTION;
        }
        if (motion > MAX_HORIZONTAL_MOTION) {
            return MAX_HORIZONTAL_MOTION;
        }
        return motion;
    }

    public static double computeCollisionMotionY(double motionY, boolean sneaking, boolean collidedHorizontally) {
        double result = motionY < MIN_FALL_MOTION_Y ? MIN_FALL_MOTION_Y : motionY;
        if (sneaking && result < 0.0D) {
            result = 0.0D;
        }
        if (collidedHorizontally) {
            result = CLIMB_MOTION_Y;
        }
        return result;
    }

    public static int findStackPlacement(@NotNull IntUnaryOperator cellClassifier) {
        for (int offsetY = 0; offsetY < MAX_STACK_SEARCH_HEIGHT; offsetY++) {
            int cell = cellClassifier.applyAsInt(offsetY);
            if (cell == CELL_FRAME || cell == CELL_FRAMED_PIPE) {
                continue;
            }
            if (cell == CELL_PLACEABLE) {
                return encodeStackResult(STACK_PLACE_BLOCK, offsetY);
            }
            if (cell == CELL_UNFRAMED_PIPE) {
                return encodeStackResult(STACK_ATTACH_PIPE, offsetY);
            }
            return STACK_NONE;
        }
        return STACK_NONE;
    }

    public static int decodeStackAction(int result) {
        return result & ACTION_MASK;
    }

    public static int decodeStackOffsetY(int result) {
        return result >>> 2;
    }

    private static int encodeStackResult(int action, int offsetY) {
        return (offsetY << 2) | (action & ACTION_MASK);
    }
}
