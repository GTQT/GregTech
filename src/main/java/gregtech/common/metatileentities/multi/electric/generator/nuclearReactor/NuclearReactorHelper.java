package gregtech.common.metatileentities.multi.electric.generator.nuclearReactor;

import com.google.common.math.LongMath;

public final class NuclearReactorHelper {

    public static final int BASE_REACTOR_WIDTH = 3;
    public static final int MAX_REACTOR_WIDTH = 9;
    public static final int REACTOR_HEIGHT = 6;
    public static final int MIN_REACTOR_DIAMETER = 5;
    public static final int MAX_REACTOR_DIAMETER = 15;

    private static final double POWER_LOG_RANGE = 9.0;
    private static final float BASE_IC_EXPLOSION_POWER = 20.0f;
    private static final float BASE_SECONDARY_EXPLOSION_POWER = 5.0f;

    private NuclearReactorHelper() {}

    public static int clampWidth(int width) {
        return Math.max(BASE_REACTOR_WIDTH, Math.min(width, MAX_REACTOR_WIDTH));
    }

    public static int widthFromSlotCount(int slotCount) {
        return clampWidth(slotCount <= 0 ? BASE_REACTOR_WIDTH : slotCount / REACTOR_HEIGHT);
    }

    public static float computeIcExplosionPower(int heat, int fuelRods, float explosionResistance) {
        float clampedHeat = Math.max(0, heat);
        float clampedRods = Math.max(0, fuelRods);
        float clampedResistance = Float.isFinite(explosionResistance) ?
                Math.max(0.0f, Math.min(1.0f, explosionResistance)) : 0.0f;
        float heatFactor = Math.min(clampedHeat / 10000.0f, 2.0f);
        float fuelFactor = Math.min(clampedRods / 5.0f, 2.0f);
        return BASE_IC_EXPLOSION_POWER * (1.0f + heatFactor + fuelFactor) * (1.0f - clampedResistance);
    }

    public static long computeOutputPerSecond(long currentOutput, int ticksPerStep) {
        if (currentOutput <= 0 || ticksPerStep <= 0) {
            return 0L;
        }
        return LongMath.saturatedMultiply(currentOutput, ticksPerStep);
    }

    public static double computeFissionBarFill(int index, double temperature, double maxTemperature,
                                               double pressure, double maxPressure,
                                               double power, double maxPower) {
        if (index == 0) {
            return maxTemperature > 0.0 && Double.isFinite(temperature) && Double.isFinite(maxTemperature) ?
                    temperature / maxTemperature : 0.0;
        } else if (index == 1) {
            return maxPressure > 0.0 && Double.isFinite(pressure) && Double.isFinite(maxPressure) ?
                    pressure / maxPressure : 0.0;
        } else {
            if (!(power > 0.0) || !(maxPower > 0.0) || !Double.isFinite(power) || !Double.isFinite(maxPower)) {
                return 0.0;
            }
            double value = (Math.log(power / maxPower) + POWER_LOG_RANGE) / POWER_LOG_RANGE;
            return Double.isFinite(value) && value > 0.0 ? value : 0.0;
        }
    }

    public static float computeSecondaryExplosionPower(double accumulatedHydrogen) {
        if (!(accumulatedHydrogen > 1.0) || !Double.isFinite(accumulatedHydrogen)) {
            return BASE_SECONDARY_EXPLOSION_POWER;
        }
        return BASE_SECONDARY_EXPLOSION_POWER + (float) Math.log(accumulatedHydrogen);
    }

    public static int normalizeFissionDiameter(int rawDiameter) {
        int clamped = Math.max(MIN_REACTOR_DIAMETER, Math.min(rawDiameter, MAX_REACTOR_DIAMETER));
        return (clamped & 1) == 0 ? clamped - 1 : clamped;
    }

    public static long packColumnXZ(int x, int z) {
        return (((long) x) << 32) | (z & 0xFFFFFFFFL);
    }
}
