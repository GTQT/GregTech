package gregtech.common.blocks.wood;

import net.minecraft.util.EnumFacing;

import org.jetbrains.annotations.NotNull;

/**
 * Pure Java 8 metadata, placement, drop, regeneration, and interaction decision helper for {@link BlockRubberLog}
 * with zero static initialization.
 */
public final class RubberLogHelper {

    public static final int DROP_RESIN_CHANCE_BOUND = 6;
    public static final int REGEN_CHANCE_BOUND = 7;

    private RubberLogHelper() {}

    @NotNull
    public static BlockRubberLog.RubberWoodState stateFromMeta(int meta) {
        switch (meta) {
            case 1:
                return BlockRubberLog.RubberWoodState.PLAIN_X;
            case 2:
                return BlockRubberLog.RubberWoodState.PLAIN_Z;
            case 3:
                return BlockRubberLog.RubberWoodState.DRY_NORTH;
            case 4:
                return BlockRubberLog.RubberWoodState.DRY_SOUTH;
            case 5:
                return BlockRubberLog.RubberWoodState.DRY_WEST;
            case 6:
                return BlockRubberLog.RubberWoodState.DRY_EAST;
            case 7:
                return BlockRubberLog.RubberWoodState.WET_NORTH;
            case 8:
                return BlockRubberLog.RubberWoodState.WET_SOUTH;
            case 9:
                return BlockRubberLog.RubberWoodState.WET_WEST;
            case 10:
                return BlockRubberLog.RubberWoodState.WET_EAST;
            default:
                return BlockRubberLog.RubberWoodState.PLAIN_Y;
        }
    }

    public static int metaFromState(@NotNull BlockRubberLog.RubberWoodState state) {
        return state.ordinal();
    }

    @NotNull
    public static BlockRubberLog.RubberWoodState placementStateForFacing(@NotNull EnumFacing facing) {
        return BlockRubberLog.RubberWoodState.getPlainState(facing.getAxis());
    }

    public static boolean passesResinDropRoll(int roll) {
        return roll == 0;
    }

    public static boolean passesRegenRoll(int roll) {
        return roll == 0;
    }

    public static boolean shouldAttemptTapPlacement(boolean isSneaking, boolean isTreeTap) {
        return isSneaking && isTreeTap;
    }

    public static boolean shouldAttemptResinHarvest(boolean isTreeTap, boolean isWet) {
        return isTreeTap && isWet;
    }

    public static boolean shouldConsumeOrDamageTool(boolean isCreative) {
        return !isCreative;
    }
}
