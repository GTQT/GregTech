package gregtech.common;

import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;

/**
 * Pure Java 8 state-machine, tool-repair, grid-decision, and color helper for {@link ToolEventHandlers}.
 */
public final class ToolEventHandlersHelper {

    public static final int ACTION_NONE = 0;
    public static final int ACTION_INSTANT_BREAK = 1;
    public static final int ACTION_SESSION_STARTED = 2;
    public static final int ACTION_SESSION_KEPT = 3;
    public static final int ACTION_CANCELLED = 4;
    public static final int ACTION_STAGE_UPDATED = 5;
    public static final int ACTION_COMPLETED = 6;

    private ToolEventHandlersHelper() {}

    public static long computeBrokenToolTransferCharge(long remainingCharge, long maxCharge) {
        if (remainingCharge <= 0L || maxCharge <= 0L) {
            return 0L;
        }
        return Math.min(remainingCharge, maxCharge);
    }

    public static boolean shouldCancelAnvilCombine(boolean bothGtTools, boolean sameMaterial,
                                                   boolean leftElectric, boolean rightElectric) {
        if (!bothGtTools) {
            return false;
        }
        return !sameMaterial || leftElectric || rightElectric;
    }

    public static int computeVajraBreakStage(int progress, int neededTicks) {
        if (neededTicks <= 0) {
            return 9;
        }
        long scaled = ((long) progress * 9L) / neededTicks;
        if (scaled < 1L) {
            return 1;
        }
        return scaled > 9L ? 9 : (int) scaled;
    }

    @NotNull
    public static VajraAction handleVajraClick(@NotNull Map<UUID, VajraMiningSession> sessions,
                                               @NotNull UUID playerId, @NotNull BlockPos pos,
                                               int dimension, int neededTicks) {
        BlockPos immutablePos = pos.toImmutable();
        if (neededTicks <= 0) {
            VajraMiningSession old = sessions.remove(playerId);
            return new VajraAction(ACTION_INSTANT_BREAK, immutablePos, old == null ? null : old.pos, -1);
        }
        VajraMiningSession existing = sessions.get(playerId);
        if (existing != null && existing.pos.equals(immutablePos) && existing.dimension == dimension) {
            return new VajraAction(ACTION_SESSION_KEPT, immutablePos, null, existing.lastStage);
        }
        BlockPos previousPos = existing == null ? null : existing.pos;
        sessions.put(playerId, new VajraMiningSession(immutablePos, dimension, neededTicks));
        return new VajraAction(ACTION_SESSION_STARTED, immutablePos, previousPos, -1);
    }

    @NotNull
    public static VajraAction tickVajraSession(@NotNull Map<UUID, VajraMiningSession> sessions,
                                               @NotNull UUID playerId, int currentDimension,
                                               boolean blockLoaded, boolean targetIsAir, boolean holdingVajra) {
        VajraMiningSession session = sessions.get(playerId);
        if (session == null) {
            return new VajraAction(ACTION_NONE, null, null, -1);
        }
        if (currentDimension != session.dimension || !blockLoaded || targetIsAir || !holdingVajra) {
            sessions.remove(playerId);
            return new VajraAction(ACTION_CANCELLED, session.pos, null, -1);
        }
        session.progress++;
        if (session.progress >= session.neededTicks) {
            sessions.remove(playerId);
            return new VajraAction(ACTION_COMPLETED, session.pos, null, -1);
        }
        int stage = computeVajraBreakStage(session.progress, session.neededTicks);
        if (stage != session.lastStage) {
            session.lastStage = stage;
            return new VajraAction(ACTION_STAGE_UPDATED, session.pos, null, stage);
        }
        return new VajraAction(ACTION_NONE, session.pos, null, stage);
    }

    @Nullable
    public static VajraMiningSession clearVajraSession(@NotNull Map<UUID, VajraMiningSession> sessions,
                                                       @NotNull UUID playerId) {
        return sessions.remove(playerId);
    }

    public static boolean shouldRenderPipeSneakGrid(boolean isSneaking, boolean mainHandEmpty,
                                                    boolean samePipeItemClass, boolean sprayCanHeld) {
        return isSneaking && (mainHandEmpty || samePipeItemClass || sprayCanHeld);
    }

    public static boolean shouldRenderPipeScrewdriverGrid(boolean hasAnyCover, boolean screwdriverHeld) {
        return hasAnyCover && screwdriverHeld;
    }

    public static boolean shouldRenderMteSneakCoverGrid(boolean mainHandEmpty, boolean isSneaking,
                                                        boolean hasAnyCover) {
        return mainHandEmpty && isSneaking && hasAnyCover;
    }

    public static float rgbChannelFloat(int color, int shift) {
        return ((color >> shift) & 0xFF) / 255.0f;
    }

    public static float computePulseColor(float baseChannel, float pulse) {
        return Math.min(1.0f, baseChannel * pulse * 2.5f);
    }

    public static final class VajraMiningSession {

        public final BlockPos pos;
        public final int dimension;
        public int progress;
        public final int neededTicks;
        public int lastStage = -1;

        public VajraMiningSession(@NotNull BlockPos pos, int dimension, int neededTicks) {
            this.pos = pos.toImmutable();
            this.dimension = dimension;
            this.neededTicks = neededTicks;
        }
    }

    public static final class VajraAction {

        public final int type;
        @Nullable
        public final BlockPos pos;
        @Nullable
        public final BlockPos previousPos;
        public final int stage;

        public VajraAction(int type, @Nullable BlockPos pos, @Nullable BlockPos previousPos, int stage) {
            this.type = type;
            this.pos = pos;
            this.previousPos = previousPos;
            this.stage = stage;
        }
    }
}
