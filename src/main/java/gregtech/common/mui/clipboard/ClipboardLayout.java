package gregtech.common.mui.clipboard;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;

public final class ClipboardLayout {

    public static final int WIDTH = 170, HEIGHT = 238;
    public static final int TITLE_X = 18, TITLE_Y = 8, TITLE_WIDTH = 130, TITLE_HEIGHT = 14;
    public static final int TASK_X = 22, TASK_WIDTH = 140, TASK_HEIGHT = 12;
    public static final int ROWS = ClipboardData.TASK_COUNT, CHECK_X = 6, CHECK_SIZE = 15;
    public static final int PREV_X = 30, NEXT_X = 124, ARROW_Y = 200, ARROW_SIZE = 16;
    public static final int MISS = -1, PREVIOUS = ROWS, NEXT = ROWS + 1;
    public static final double LEFT = 3.0 / 16, TOP = 14.25 / 16;
    public static final double PIXEL_X = (10.0 / 16) / WIDTH, PIXEL_Y = (14.0 / 16) / HEIGHT;

    public static final double BOTTOM = 0.25 / 16, DEPTH = 0.3 / 16;

    private ClipboardLayout() {}

    public static AxisAlignedBB paper(EnumFacing support) {
        double back = 0.25 / 16;
        return switch (support) {
            case NORTH -> new AxisAlignedBB(LEFT, BOTTOM, back, 1 - LEFT, TOP, DEPTH);
            case SOUTH -> new AxisAlignedBB(LEFT, BOTTOM, 1 - DEPTH, 1 - LEFT, TOP, 1 - back);
            case WEST -> new AxisAlignedBB(back, BOTTOM, LEFT, DEPTH, TOP, 1 - LEFT);
            case EAST -> new AxisAlignedBB(1 - DEPTH, BOTTOM, LEFT, 1 - back, TOP, 1 - LEFT);
            default -> throw new IllegalArgumentException("Clipboard support must be horizontal");
        };
    }

    public static int checkY(int row) {
        return 37 + row * 20;
    }

    public static int taskY(int row) {
        return checkY(row) + 1;
    }

    public static int hit(EnumFacing exposedFace, double localX, double localY, double localZ) {
        double u = switch (exposedFace) {
            case SOUTH -> localX;
            case NORTH -> 1 - localX;
            case EAST -> 1 - localZ;
            case WEST -> localZ;
            default -> Double.NaN;
        };
        // Stabilize half-open pixel edges after the block-local projection.
        double x = Math.floor((u - LEFT) / PIXEL_X + 1e-9);
        double y = Math.floor((TOP - localY) / PIXEL_Y + 1e-9);
        if (x >= CHECK_X && x < CHECK_X + CHECK_SIZE) {
            for (int row = 0; row < ROWS; row++) {
                if (y >= checkY(row) && y < checkY(row) + CHECK_SIZE) return row;
            }
        }
        if (y >= ARROW_Y && y < ARROW_Y + ARROW_SIZE) {
            if (x >= PREV_X && x < PREV_X + ARROW_SIZE) return PREVIOUS;
            if (x >= NEXT_X && x < NEXT_X + ARROW_SIZE) return NEXT;
        }
        return MISS;
    }
}
