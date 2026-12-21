package gregtech.common.event;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;

import java.util.function.Predicate;

/**
 * Pure Java 8 zero-allocation event filtering and dispatch helper for {@link BlockChangeListener}.
 */
public final class BlockChangeEventHelper {

    public static final int TICK_ACTION_NONE = 0;
    public static final int TICK_ACTION_PREPARE = 1;
    public static final int TICK_ACTION_PROCESS = 2;

    private BlockChangeEventHelper() {}

    public static boolean shouldProcessServerWorld(boolean isRemote) {
        return !isRemote;
    }

    public static boolean shouldStartAsyncChecker(boolean isRemote, boolean enableAsyncStructureCheck) {
        return !isRemote && enableAsyncStructureCheck;
    }

    public static int dispatchNeighborNotify(@NotNull BlockPos sourcePos,
                                             @NotNull Iterable<EnumFacing> notifiedSides,
                                             @NotNull Predicate<BlockPos> onBlockChanged) {
        if (!onBlockChanged.test(sourcePos)) {
            return 0;
        }
        int notified = 1;
        for (EnumFacing facing : notifiedSides) {
            onBlockChanged.test(sourcePos.offset(facing));
            notified++;
        }
        return notified;
    }

    public static int selectServerTickAction(boolean checkerRunning, boolean startPhase) {
        if (!checkerRunning) {
            return TICK_ACTION_NONE;
        }
        return startPhase ? TICK_ACTION_PREPARE : TICK_ACTION_PROCESS;
    }
}
