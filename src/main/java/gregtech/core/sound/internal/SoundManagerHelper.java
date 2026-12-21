package gregtech.core.sound.internal;

import gregtech.api.GTValues;

import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Pure Java 8 helper for {@link SoundManager} with zero static initialization and no client-only type references.
 */
public final class SoundManagerHelper {

    public static final float DEFAULT_TILE_SOUND_PITCH = 1.0F;
    public static final float PITCH_RESTART_TOLERANCE = 0.05F;
    public static final float BLOCK_CENTER_OFFSET = 0.5F;

    public static final int TILE_SOUND_ACTION_START = 0;
    public static final int TILE_SOUND_ACTION_KEEP = 1;
    public static final int TILE_SOUND_ACTION_RESTART = 2;

    private SoundManagerHelper() {}

    @NotNull
    public static String resolveSoundDomain(@Nullable String containerId) {
        return (containerId == null || containerId.isEmpty()) ? GTValues.MODID : containerId;
    }

    public static int resolveTileSoundAction(boolean hasExistingSound, boolean isSoundPlaying,
                                             boolean isPositionedRecord, float currentPitch, float requestedPitch) {
        if (!hasExistingSound || !isSoundPlaying) {
            return TILE_SOUND_ACTION_START;
        }
        if (!isPositionedRecord) {
            return TILE_SOUND_ACTION_KEEP;
        }
        if (Math.abs(currentPitch - requestedPitch) > PITCH_RESTART_TOLERANCE) {
            return TILE_SOUND_ACTION_RESTART;
        }
        return TILE_SOUND_ACTION_KEEP;
    }

    public static float blockCenterCoordinate(int blockCoord) {
        return blockCoord + BLOCK_CENTER_OFFSET;
    }

    @NotNull
    public static BlockPos toImmutableKey(@NotNull BlockPos pos) {
        return pos.toImmutable();
    }

    @Nullable
    public static <T> T putTrackedSound(@NotNull Map<BlockPos, T> soundMap, @NotNull BlockPos pos, @NotNull T sound) {
        return soundMap.put(toImmutableKey(pos), sound);
    }

    @Nullable
    public static <T> T removeTrackedSound(@NotNull Map<BlockPos, T> soundMap, @NotNull BlockPos pos) {
        return soundMap.remove(pos);
    }
}
