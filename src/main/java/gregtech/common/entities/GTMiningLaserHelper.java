package gregtech.common.entities;

import net.minecraft.nbt.NBTTagCompound;

import org.jetbrains.annotations.NotNull;

/**
 * Pure Java 8 heading, range, power, entity hit, block-break, smelt, trail, and NBT helper for
 * {@link GTMiningLaserEntity}.
 */
final class GTMiningLaserHelper {

    static final float EXPLOSION_POWER = 5.0F;
    static final float DROP_CHANCE = 0.9F;
    static final double MIN_HEADING_LENGTH = 1.0E-7D;
    static final float AIR_POWER_DECAY = 0.5F;
    static final float HARDNESS_POWER_DIVISOR = 1.5F;
    static final int OWNER_IMMUNITY_TICKS = 5;
    static final double ENTITY_HITBOX_GROW = 0.3D;
    static final int TRAIL_PARTICLE_STEPS = 4;
    static final int IGNITE_CHANCE_DENOMINATOR = 10;

    static final int DROP_MODE_EXPLODE_TNT = 0;
    static final int DROP_MODE_VAPORIZE_ICE = 1;
    static final int DROP_MODE_SMELT = 2;
    static final int DROP_MODE_NORMAL = 3;

    static final String NBT_RANGE_KEY = "Range";
    static final String NBT_POWER_KEY = "Power";
    static final String NBT_BLOCK_BREAKS_KEY = "BlockBreaks";
    static final String NBT_EXPLOSIVE_KEY = "Explosive";
    static final String NBT_SMELT_KEY = "Smelt";

    private GTMiningLaserHelper() {}

    static double computeHeadingLength(double x, double y, double z) {
        return Math.sqrt(x * x + y * y + z * z);
    }

    static boolean isValidHeadingLength(double length) {
        return Double.isFinite(length) && length >= MIN_HEADING_LENGTH;
    }

    static float computeYawDegrees(double motionX, double motionZ) {
        return (float) Math.toDegrees(Math.atan2(motionX, motionZ));
    }

    static float computePitchDegrees(double motionX, double motionY, double motionZ) {
        return (float) Math.toDegrees(Math.atan2(motionY, Math.sqrt(motionX * motionX + motionZ * motionZ)));
    }

    static boolean isLaserExpired(float range, float power, int blockBreaks) {
        return !(range >= 1.0F) || !(power > 0.0F) || blockBreaks <= 0;
    }

    static float decayPowerInAir(float power) {
        return power - AIR_POWER_DECAY;
    }

    static float decrementRange(float range, double motionX, double motionY, double motionZ) {
        return (float) ((double) range - computeHeadingLength(motionX, motionY, motionZ));
    }

    static boolean canHitEntity(boolean canBeCollidedWith, boolean isOwner, int ticksInAir) {
        return canBeCollidedWith && (!isOwner || ticksInAir >= OWNER_IMMUNITY_TICKS);
    }

    static boolean isCloserEntityHit(boolean hasCurrentHit, double candidateDistance, double currentBestDistance) {
        return !hasCurrentHit || candidateDistance < currentBestDistance;
    }

    static int computeEntityDamage(float power) {
        return power > 0.0F ? (int) power : 0;
    }

    static int computeFireDurationSeconds(int damage, boolean smelt) {
        if (damage <= 0) {
            return 0;
        }
        return smelt ? (int) Math.min((long) damage * 2L, Integer.MAX_VALUE) : damage;
    }

    static boolean isUnbreakableHardness(float hardness) {
        return hardness < 0.0F || Float.isNaN(hardness);
    }

    static float computeRemainingPowerAfterBlock(float currentPower, float hardness) {
        return currentPower - hardness / HARDNESS_POWER_DIVISOR;
    }

    static boolean hasEnoughPowerToBreak(float remainingPower) {
        return remainingPower >= 0.0F;
    }

    static int resolveBlockDropMode(boolean isTnt, boolean smelt, boolean isIce) {
        if (isTnt) {
            return DROP_MODE_EXPLODE_TNT;
        }
        if (smelt) {
            return isIce ? DROP_MODE_VAPORIZE_ICE : DROP_MODE_SMELT;
        }
        return DROP_MODE_NORMAL;
    }

    static int computeSmeltedDropCount(int smeltResultCount, int rawDropCount) {
        if (smeltResultCount <= 0 || rawDropCount <= 0) {
            return 0;
        }
        return (int) Math.min((long) smeltResultCount * (long) rawDropCount, Integer.MAX_VALUE);
    }

    static boolean shouldSpawnNormalBlockDrops(int dropMode, boolean hasSmeltReplacements) {
        if (dropMode == DROP_MODE_NORMAL) {
            return true;
        }
        if (dropMode == DROP_MODE_SMELT) {
            return !hasSmeltReplacements;
        }
        return false;
    }

    static boolean shouldIgniteBlock(int randomRoll, boolean materialCanBurn) {
        return randomRoll == 0 && materialCanBurn;
    }

    static double computeTrailCoord(double pos, double motion, int step) {
        return pos - motion * (step / (double) TRAIL_PARTICLE_STEPS);
    }

    static void writeLaserNbt(@NotNull NBTTagCompound compound, float range, float power, int blockBreaks,
                              boolean explosive, boolean smelt) {
        compound.setFloat(NBT_RANGE_KEY, range);
        compound.setFloat(NBT_POWER_KEY, power);
        compound.setInteger(NBT_BLOCK_BREAKS_KEY, blockBreaks);
        compound.setBoolean(NBT_EXPLOSIVE_KEY, explosive);
        compound.setBoolean(NBT_SMELT_KEY, smelt);
    }

    static float readRange(@NotNull NBTTagCompound compound) {
        return compound.getFloat(NBT_RANGE_KEY);
    }

    static float readPower(@NotNull NBTTagCompound compound) {
        return compound.getFloat(NBT_POWER_KEY);
    }

    static int readBlockBreaks(@NotNull NBTTagCompound compound) {
        return compound.getInteger(NBT_BLOCK_BREAKS_KEY);
    }

    static boolean readExplosive(@NotNull NBTTagCompound compound) {
        return compound.getBoolean(NBT_EXPLOSIVE_KEY);
    }

    static boolean readSmelt(@NotNull NBTTagCompound compound) {
        return compound.getBoolean(NBT_SMELT_KEY);
    }
}
