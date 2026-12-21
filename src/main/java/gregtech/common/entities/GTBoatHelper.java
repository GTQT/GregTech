package gregtech.common.entities;

import gregtech.common.entities.GTBoatEntity.GTBoatType;

import net.minecraft.nbt.NBTTagCompound;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure Java 8 buoyancy, energy, speed-boost, combat, fall, drop, and NBT helper for {@link GTBoatEntity}.
 */
final class GTBoatHelper {

    static final long ELECTRIC_BOAT_CAPACITY = 100_000L;
    static final long ELECTRIC_DRAIN_PER_TICK = 32L;

    static final double LAVA_SURFACE_OFFSET = 0.12D;
    static final double MAX_LAVA_ASCENT_SPEED = 0.12D;
    static final double LAVA_BUOYANCY_GAIN = 0.25D;
    static final double LAVA_SINK_DAMPING_THRESHOLD = -0.08D;
    static final double LAVA_SINK_DAMPING_FACTOR = 0.5D;
    static final double MIN_BOOST_SPEED_SQ = 1.0E-8D;

    static final float ATTACK_DAMAGE_MULTIPLIER = 10.0F;
    static final float BREAK_DAMAGE_THRESHOLD = 40.0F;
    static final float CRASH_FALL_DISTANCE_THRESHOLD = 3.0F;

    static final int DESTROYED_RUBBER_PLANK_COUNT = 3;
    static final int DESTROYED_STICK_COUNT = 2;

    static final String NBT_TYPE_KEY = "GTType";
    static final String NBT_ENERGY_KEY = "Energy";

    private GTBoatHelper() {}

    static double computeLavaBuoyancyMotionY(double posY, double currentMotionY, double lavaSurface) {
        if (Double.isNaN(lavaSurface)) {
            return currentMotionY;
        }
        double targetMinY = lavaSurface - LAVA_SURFACE_OFFSET;
        double delta = targetMinY - posY;
        if (delta > 0.0D) {
            return Math.min(MAX_LAVA_ASCENT_SPEED, currentMotionY + delta * LAVA_BUOYANCY_GAIN);
        }
        if (currentMotionY < LAVA_SINK_DAMPING_THRESHOLD) {
            return currentMotionY * LAVA_SINK_DAMPING_FACTOR;
        }
        return currentMotionY;
    }

    static double accumulateLavaSurface(double currentMax, int blockY, float liquidHeight) {
        return Math.max(currentMax, (double) blockY + liquidHeight);
    }

    static double finalizeLavaSurface(double maxSurface) {
        return maxSurface == Double.NEGATIVE_INFINITY ? Double.NaN : maxSurface;
    }

    static boolean isPaddledForward(boolean leftPaddle, boolean rightPaddle) {
        return leftPaddle && rightPaddle;
    }

    static boolean shouldUpdateElectricPower(@Nullable GTBoatType type, boolean isRemote) {
        return type == GTBoatType.ELECTRIC_BOAT && !isRemote;
    }

    static long clampStoredEnergy(long energy) {
        return Math.max(0L, Math.min(energy, ELECTRIC_BOAT_CAPACITY));
    }

    static long consumeElectricTick(long storedEnergy, boolean paddledForward) {
        if (storedEnergy > 0L && paddledForward) {
            return Math.max(0L, storedEnergy - ELECTRIC_DRAIN_PER_TICK);
        }
        return storedEnergy;
    }

    static boolean isElectricPowered(long storedEnergy) {
        return storedEnergy > 0L;
    }

    static double computeSpeedBoostScale(boolean paddledForward, @Nullable GTBoatType type, boolean electricPowered,
                                         double motionX, double motionZ) {
        if (type == null) {
            return 1.0D;
        }
        return computeSpeedBoostScale(paddledForward, type.getMaxSpeed(electricPowered), type.getSpeedBoostFactor(),
                motionX, motionZ);
    }

    static double computeSpeedBoostScale(boolean paddledForward, double maxSpeed, double boostFactor,
                                         double motionX, double motionZ) {
        if (!paddledForward || maxSpeed <= 0.0D || boostFactor <= 1.0D) {
            return 1.0D;
        }
        double speedSq = motionX * motionX + motionZ * motionZ;
        if (!(speedSq > MIN_BOOST_SPEED_SQ) || !Double.isFinite(speedSq)) {
            return 1.0D;
        }
        double speed = Math.sqrt(speedSq);
        if (speed >= maxSpeed) {
            return 1.0D;
        }
        double targetSpeed = Math.min(maxSpeed, speed * boostFactor);
        return targetSpeed / speed;
    }

    static boolean shouldDropDestroyedWoodParts(@Nullable GTBoatType type, boolean destroyed) {
        return type == GTBoatType.RUBBER_WOOD_BOAT && destroyed;
    }

    static boolean shouldChargeElectricDrop(long storedEnergy) {
        return storedEnergy > 0L;
    }

    static boolean isIndirectSelfPassengerHit(boolean indirectSource, boolean hasTrueSource, boolean isPassenger) {
        return indirectSource && hasTrueSource && isPassenger;
    }

    static float computeNextDamageTaken(float currentDamage, float attackAmount) {
        return currentDamage + attackAmount * ATTACK_DAMAGE_MULTIPLIER;
    }

    static boolean shouldBreakOnAttack(boolean creativeAttacker, float totalDamageTaken) {
        return creativeAttacker || totalDamageTaken > BREAK_DAMAGE_THRESHOLD;
    }

    static boolean shouldDropOnAttackBreak(boolean creativeAttacker, boolean doEntityDrops) {
        return !creativeAttacker && doEntityDrops;
    }

    static boolean shouldCrashOnLanding(float fallDistance, boolean onLandStatus) {
        return fallDistance > CRASH_FALL_DISTANCE_THRESHOLD && onLandStatus;
    }

    static float accumulateFallDistance(float currentFallDistance, double deltaY, boolean waterBelow,
                                        boolean lavaBelow, boolean canSailOnLava) {
        if (!waterBelow && !(canSailOnLava && lavaBelow) && deltaY < 0.0D) {
            return (float) ((double) currentFallDistance - deltaY);
        }
        return currentFallDistance;
    }

    static void writeBoatNbt(@NotNull NBTTagCompound tag, @NotNull GTBoatType type, long storedEnergy) {
        tag.setString(NBT_TYPE_KEY, type.toString());
        tag.setLong(NBT_ENERGY_KEY, storedEnergy);
    }

    static @NotNull String readBoatTypeName(@NotNull NBTTagCompound tag) {
        return tag.getString(NBT_TYPE_KEY);
    }

    static long readBoatEnergy(@NotNull NBTTagCompound tag) {
        return clampStoredEnergy(tag.getLong(NBT_ENERGY_KEY));
    }
}
