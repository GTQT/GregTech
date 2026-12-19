package gregtech.common.metatileentities.multi.electric.generator;

import com.google.common.math.LongMath;

public final class CombustionEngineMath {

    private static final int LUBRICANT_DRAIN_INTERVAL = 72;
    private static final int OXYGEN_DRAIN_INTERVAL = 20;
    private static final double STANDARD_POLLUTION_PER_SECOND = 300.0D;
    private static final double EXTREME_POLLUTION_PER_SECOND = 375.0D;

    private CombustionEngineMath() {}

    public static boolean isBoostAllowed(long outputVoltage, int tier, long[] voltages) {
        return voltages != null && tier >= 0 && tier + 1 < voltages.length && outputVoltage >= voltages[tier + 1];
    }

    public static long getMaxVoltage(long baseVoltage, boolean isOxygenBoosted) {
        if (baseVoltage <= 0L) {
            return 0L;
        }
        return isOxygenBoosted ? LongMath.saturatedMultiply(baseVoltage, 2L) : baseVoltage;
    }

    public static long boostProduction(long production, boolean isOxygenBoosted, boolean isExtreme) {
        if (production <= 0L) {
            return 0L;
        }
        if (!isOxygenBoosted) {
            return production;
        }
        if (isExtreme) {
            return LongMath.saturatedMultiply(production, 2L);
        }
        return LongMath.saturatedAdd(production, production / 2L);
    }

    public static boolean shouldDrainLubricant(long totalContinuousRunningTime) {
        return totalContinuousRunningTime >= 0L &&
                (totalContinuousRunningTime == 1L || totalContinuousRunningTime % LUBRICANT_DRAIN_INTERVAL == 0L);
    }

    public static boolean shouldDrainOxygen(boolean isOxygenBoosted, long totalContinuousRunningTime) {
        return isOxygenBoosted && totalContinuousRunningTime >= 0L &&
                totalContinuousRunningTime % OXYGEN_DRAIN_INTERVAL == 0L;
    }

    public static double getPollutionPerSecond(boolean isExtreme) {
        return isExtreme ? EXTREME_POLLUTION_PER_SECOND : STANDARD_POLLUTION_PER_SECOND;
    }

    public static int classifyTurbineSpeedTier(int maxSpeed, int speed) {
        if (maxSpeed <= 0 || speed <= 0) {
            return 0;
        }
        double percent = (double) speed / (double) maxSpeed;
        if (percent < 0.4D) {
            return 0;
        } else if (percent < 0.8D) {
            return 1;
        }
        return 2;
    }

    public static int classifyRotorDurabilityTier(int durability, int warnThreshold) {
        if (durability > 40) {
            return 2;
        } else if (durability > warnThreshold) {
            return 1;
        }
        return 0;
    }
}
