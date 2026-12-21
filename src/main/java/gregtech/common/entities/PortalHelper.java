package gregtech.common.entities;

import net.minecraft.nbt.NBTTagCompound;

import org.jetbrains.annotations.NotNull;

/**
 * Pure Java 8 lifecycle, sound cue, targeting, render-pass, and NBT helper for {@link PortalEntity}.
 */
final class PortalHelper {

    static final int DEFAULT_LIFETIME_TICKS = 200;
    static final int OPENING_THRESHOLD_TICKS = 190;
    static final int CLOSING_THRESHOLD_TICKS = 10;
    static final int SOUND_OPENING_TICK = 200;
    static final int SOUND_CLOSING_TICK = 10;
    static final float SOUND_VOLUME = 0.7F;
    static final float SOUND_PITCH = 1.0F;
    static final int RENDER_PASS_TRANSLUCENT = 1;
    static final int FULL_BRIGHTNESS = 15728880;

    static final int SOUND_NONE = 0;
    static final int SOUND_OPENING = 1;
    static final int SOUND_CLOSING = 2;

    static final String NBT_TARGET_X = "targetX";
    static final String NBT_TARGET_Y = "targetY";
    static final String NBT_TARGET_Z = "targetZ";
    static final String NBT_TARGET_DIM = "targetDim";

    private PortalHelper() {}

    static boolean shouldDespawn(int timeToDespawn) {
        return timeToDespawn <= 0;
    }

    static int nextTimeToDespawn(int timeToDespawn) {
        return timeToDespawn - 1;
    }

    static int resolveSoundCue(int timeToDespawn) {
        if (timeToDespawn == SOUND_OPENING_TICK) {
            return SOUND_OPENING;
        }
        if (timeToDespawn == SOUND_CLOSING_TICK) {
            return SOUND_CLOSING;
        }
        return SOUND_NONE;
    }

    static boolean isOpening(int timeToDespawn) {
        return timeToDespawn >= OPENING_THRESHOLD_TICKS;
    }

    static boolean isClosing(int timeToDespawn) {
        return timeToDespawn <= CLOSING_THRESHOLD_TICKS;
    }

    static boolean shouldRenderInPass(int pass) {
        return pass == RENDER_PASS_TRANSLUCENT;
    }

    static boolean shouldTeleportEntity(boolean isPortalEntity) {
        return !isPortalEntity;
    }

    static double computeTeleportDestCoord(double targetCoord, double lookComponent) {
        return targetCoord + lookComponent;
    }

    static void writeTargetToNbt(@NotNull NBTTagCompound nbt, int targetDim, double targetX, double targetY,
                                 double targetZ) {
        nbt.setDouble(NBT_TARGET_X, targetX);
        nbt.setDouble(NBT_TARGET_Y, targetY);
        nbt.setDouble(NBT_TARGET_Z, targetZ);
        nbt.setInteger(NBT_TARGET_DIM, targetDim);
    }

    static double readTargetX(@NotNull NBTTagCompound nbt) {
        return nbt.getDouble(NBT_TARGET_X);
    }

    static double readTargetY(@NotNull NBTTagCompound nbt) {
        return nbt.getDouble(NBT_TARGET_Y);
    }

    static double readTargetZ(@NotNull NBTTagCompound nbt) {
        return nbt.getDouble(NBT_TARGET_Z);
    }

    static int readTargetDim(@NotNull NBTTagCompound nbt) {
        return nbt.getInteger(NBT_TARGET_DIM);
    }
}
