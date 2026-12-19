package gregtech.common.metatileentities.multi.electric;

import java.math.BigInteger;

/**
 * Pure, stateless math helpers for {@link MetaTileEntityQuantumComputer}, {@link MetaTileEntityHPCA},
 * and {@link MetaTileEntityDataBank}.
 */
public final class QuantumComputingMath {

    private QuantumComputingMath() {}

    public static int computeMaxUncertaintyMode(int rackCount) {
        int totalLength = Math.max(0, rackCount) / 2 + 2;
        return Math.max(1, Math.min(5, totalLength / 3));
    }

    public static int computeAllocatedCWUt(int maxCWUt, int alreadyAllocated, int requested) {
        if (requested <= 0) {
            return 0;
        }
        long available = (long) maxCWUt - (long) alreadyAllocated;
        if (available <= 0L) {
            return 0;
        }
        return (int) Math.min((long) requested, available);
    }

    public static long computeCurrentEUt(long upkeepEUt, long maxEUt, int allocatedCWUt, int maxCWUt) {
        long safeUpkeep = Math.max(0L, upkeepEUt);
        long safeMax = Math.max(0L, maxEUt);
        if (safeMax <= safeUpkeep) {
            return safeMax;
        }
        if (maxCWUt <= 0 || allocatedCWUt <= 0) {
            return safeUpkeep;
        }
        long delta = safeMax - safeUpkeep;
        long effectiveCWUt = Math.min((long) allocatedCWUt, (long) maxCWUt);
        long added;
        if (delta <= Long.MAX_VALUE / effectiveCWUt) {
            added = (delta * effectiveCWUt) / maxCWUt;
        } else {
            added = BigInteger.valueOf(delta)
                    .multiply(BigInteger.valueOf(effectiveCWUt))
                    .divide(BigInteger.valueOf(maxCWUt))
                    .longValue();
        }
        return safeUpkeep + added;
    }

    public static long computeMaintenanceAdjustedEUt(long baseEUt, boolean hasMaintenance, int maintenanceProblems) {
        if (baseEUt <= 0L) {
            return 0L;
        }
        if (!hasMaintenance || maintenanceProblems <= 0) {
            return baseEUt;
        }
        long extra;
        if (maintenanceProblems <= Long.MAX_VALUE / baseEUt) {
            extra = (baseEUt * maintenanceProblems) / 10L;
        } else {
            extra = BigInteger.valueOf(baseEUt)
                    .multiply(BigInteger.valueOf(maintenanceProblems))
                    .divide(BigInteger.TEN)
                    .longValue();
        }
        if (extra > Long.MAX_VALUE - baseEUt) {
            return Long.MAX_VALUE;
        }
        return baseEUt + extra;
    }

    public static int computeTemperatureIncrease(int maxCoolingDemand, int allocatedCWUt, int maxCWUt) {
        if (maxCoolingDemand <= 0 || allocatedCWUt <= 0) {
            return 0;
        }
        int safeMaxCWUt = Math.max(1, maxCWUt);
        long rounded = Math.round((double) maxCoolingDemand * allocatedCWUt / safeMaxCWUt);
        return (int) Math.min(Integer.MAX_VALUE, rounded);
    }

    public static double computeQcActiveCoolantTempChange(int temperatureIncrease, int maxCoolingAmount,
                                                          int maxCoolantDrain, int coolantDrained) {
        if (coolantDrained <= 0 || maxCoolantDrain <= 0) {
            return temperatureIncrease;
        }
        if (coolantDrained >= maxCoolantDrain) {
            return temperatureIncrease - maxCoolingAmount;
        }
        return temperatureIncrease - maxCoolingAmount * ((double) coolantDrained / maxCoolantDrain);
    }

    public static double computeHpCaTempChange(int temperatureIncrease, int passiveCooling, int maxActiveCooling,
                                               int maxCoolantDrain, int coolantDrained) {
        double baseChange = (double) temperatureIncrease - passiveCooling;
        if (maxActiveCooling <= 0 || maxCoolantDrain <= 0 || coolantDrained <= 0) {
            return baseChange;
        }
        if (coolantDrained >= maxCoolantDrain) {
            return baseChange - maxActiveCooling;
        }
        return baseChange - maxActiveCooling * ((double) coolantDrained / maxCoolantDrain);
    }

    public static int computeHpCaPartialCoolantDrain(double temperatureChange, int maxActiveCooling,
                                                     int maxCoolantDrain) {
        if (temperatureChange <= 0.0 || maxActiveCooling <= 0 || maxCoolantDrain <= 0) {
            return 0;
        }
        double temperatureToDecrease = Math.min(temperatureChange, maxActiveCooling);
        return Math.max(1, (int) (maxCoolantDrain * (temperatureToDecrease / maxActiveCooling)));
    }

    public static double stepTemperature(double currentTemp, double delta, double idleTemp) {
        if (!Double.isFinite(currentTemp)) {
            return idleTemp;
        }
        if (!Double.isFinite(delta)) {
            return Math.max(idleTemp, currentTemp);
        }
        double next = currentTemp + delta;
        return next <= idleTemp ? idleTemp : next;
    }

    public static double computeComputationProgress(int currentCWUt, int maxCWUt) {
        if (maxCWUt <= 0 || currentCWUt <= 0) {
            return 0.0;
        }
        return Math.min(1.0, (double) currentCWUt / maxCWUt);
    }
}
