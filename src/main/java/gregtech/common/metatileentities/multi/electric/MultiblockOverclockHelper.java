package gregtech.common.metatileentities.multi.electric;

import gregtech.api.GTValues;
import gregtech.api.recipes.machines.RecipeMapFurnace;

/**
 * Pure, zero-{@code <clinit>} arithmetic and state helpers for coil, cracking, pyrolyse,
 * processing array, mining, drilling, and active transformer multiblocks.
 */
public final class MultiblockOverclockHelper {

    static final int MAX_COIL_DISCOUNT_TIER = GTValues.UV;

    private MultiblockOverclockHelper() {}

    public static int computeBlastTemperature(int coilTemperature, int floorVoltageTier) {
        int base = Math.max(0, coilTemperature);
        int bonusTiers = floorVoltageTier > GTValues.MV ? floorVoltageTier - GTValues.MV : 0;
        long total = base + 100L * bonusTiers;
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    public static boolean isBlastTemperatureSufficient(int currentTemperature, int recipeTemperature) {
        return currentTemperature >= recipeTemperature;
    }

    public static int getSmelterEUtForParallel(int parallel, int discount) {
        int safeDiscount = discount <= 0 ? 1 : discount;
        return RecipeMapFurnace.RECIPE_EUT * Math.max(1, (parallel / 8) / safeDiscount);
    }

    public static int getSmelterMaxParallel(int heatingCoilLevel, int perCoilLevel) {
        if (heatingCoilLevel <= 0 || perCoilLevel <= 0) {
            return 0;
        }
        long result = (long) heatingCoilLevel * perCoilLevel;
        return result > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) result;
    }

    public static int getSmelterDurationForParallel(int parallel, int parallelLimit) {
        if (parallel <= 0) {
            return 1;
        }
        double limit = Math.max(1.0, (double) parallelLimit);
        double raw = (RecipeMapFurnace.RECIPE_DURATION * 2.0) * parallel / limit;
        if (raw >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) raw);
    }

    public static int computePyrolyseSpeed(int coilTier) {
        if (coilTier < 0) {
            return 0;
        }
        if (coilTier == 0) {
            return 75;
        }
        long speed = 50L * (coilTier + 1L);
        return speed > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) speed;
    }

    public static int scalePyrolyseDuration(int duration, int coilTier) {
        if (coilTier < 0) {
            return duration;
        }
        double scaled = coilTier == 0 ? duration * 4.0 / 3.0 : duration * 2.0 / (coilTier + 1.0);
        if (scaled >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) scaled);
    }

    public static long scaleLargePyrolyserEUt(long eut, int length) {
        if (length <= 1 || eut <= 0L) {
            return eut;
        }
        return Math.max(1L, (long) (eut * (1.0 - (length - 1) * 0.05)));
    }

    public static long computeCrackingEnergyPercent(int coilTier) {
        return 100L - 10L * Math.max(0, Math.min(coilTier, MAX_COIL_DISCOUNT_TIER));
    }

    public static long scaleCrackingEUt(long eut, int coilTier) {
        if (coilTier <= 0 || eut <= 0L) {
            return eut;
        }
        long percent = computeCrackingEnergyPercent(coilTier);
        // Split the product to avoid overflow and round the 20% minimum up to a whole EU.
        long scaled = (eut / 100L) * percent + (eut % 100L) * percent / 100L;
        long minimum = eut / 5L + (eut % 5L == 0L ? 0L : 1L);
        return Math.max(scaled, minimum);
    }

    public static int computeProcessingArrayOCs(boolean allowOverclocking, int recipeTier,
                                                int machineTier, int maxVoltageTier) {
        if (!allowOverclocking) {
            return 0;
        }
        int safeRecipeTier = Math.max(0, recipeTier);
        int maximumTier = Math.min(machineTier, maxVoltageTier);
        if (maximumTier <= safeRecipeTier) {
            return 0;
        }
        int numberOfOCs = maximumTier - safeRecipeTier;
        if (safeRecipeTier == GTValues.ULV) {
            numberOfOCs--;
        }
        return numberOfOCs;
    }

    public static int computeProcessingArrayParallel(int stackCount, int machineLimit) {
        if (stackCount <= 0) {
            return machineLimit;
        }
        return Math.min(stackCount, machineLimit);
    }

    public static int computeOverclockedMinerTier(int baseTier, int inputVoltageFloorTier) {
        return Math.min(baseTier + 1, Math.max(baseTier, inputVoltageFloorTier));
    }

    public static int computeMinerModeCode(boolean chunkMode, boolean silkTouchMode) {
        return (chunkMode ? 1 : 0) | (silkTouchMode ? 2 : 0);
    }

    public static int computeNextLargeMinerRadius(int currentRadius, int maximumRadius,
                                                  boolean chunkMode, int chunkLength) {
        int step = chunkMode ? chunkLength : chunkLength / 2;
        if (step <= 0) {
            return currentRadius;
        }
        return currentRadius <= step ? maximumRadius : currentRadius - step;
    }

    public static int computeDrillBoostMultiplier(long worldTime, long expiresAt, int boostMultiplier) {
        return worldTime < expiresAt && boostMultiplier >= 1 ? boostMultiplier : 1;
    }

    public static long computeMaxTransferRate(long voltage, long amperage) {
        if (voltage <= 0L || amperage <= 0L) {
            return 0L;
        }
        if (voltage > Long.MAX_VALUE / amperage) {
            return Long.MAX_VALUE;
        }
        return voltage * amperage;
    }

    public static long accumulateNetIO(long currentNet, long transferred) {
        long safeCurrent = Math.max(0L, currentNet);
        if (transferred <= 0L) {
            return safeCurrent;
        }
        if (safeCurrent > Long.MAX_VALUE - transferred) {
            return Long.MAX_VALUE;
        }
        return safeCurrent + transferred;
    }

    public static long computeAverageIO(long netIOLastSec) {
        return netIOLastSec <= 0L ? 0L : netIOLastSec / 20L;
    }
}
