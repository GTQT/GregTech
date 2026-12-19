package gregtech.api.capability.impl;

/**
 * Pure, side-independent math helpers shared by specialized recipe logics.
 * Kept free of class initialization side effects and Minecraft/GregTech references.
 */
public final class SpecializedRecipeLogicMath {

    private static final int DEFAULT_VENTING_FACING_INDEX = 3;
    private static final int MIN_FACING_INDEX = 0;
    private static final int MAX_FACING_INDEX = 5;
    private static final int HEAT_BASE_TEMP = 273;
    private static final int HEAT_MIN_BONUS_TEMP = 473;
    private static final int HEAT_STEP_TEMP = 200;
    private static final int MIN_RECIPE_HEAT = 7;

    private SpecializedRecipeLogicMath() {}

    /**
     * Adds a positive tank capacity to a running total with saturation at {@link Integer#MAX_VALUE}.
     */
    public static int addTankCapacity(int total, int capacity) {
        long base = Math.max(0L, total);
        if (capacity <= 0) {
            return base >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) base;
        }
        long sum = base + capacity;
        return sum >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    /**
     * Computes non-negative projected burn energy as a {@code long} without {@code int} multiplication overflow.
     */
    public static long saturatedBurnEnergy(int rawBurn, int eut) {
        if (rawBurn <= 0 || eut <= 0) {
            return 0L;
        }
        return (long) rawBurn * (long) eut;
    }

    /**
     * Returns whether a periodic cleanroom operation should execute on {@code timer} for {@code maxProgress}.
     */
    public static boolean shouldTickCleanroom(long timer, int maxProgress) {
        return maxProgress > 0 && timer % maxProgress == 0L;
    }

    /**
     * Adds {@code delta} to {@code current} clamped to {@code [0, Integer.MAX_VALUE]}.
     */
    public static int saturatedProgressAdd(int current, int delta) {
        long sum = (long) current + (long) delta;
        if (sum <= 0L) {
            return 0;
        }
        return sum >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    /**
     * Maps a heat hatch temperature (in K) to a voltage tier index clamped to {@code [0, maxTierIndex]}.
     */
    public static int clampHeatBonusTier(int temp, int maxTierIndex) {
        if (maxTierIndex <= 0 || temp < HEAT_MIN_BONUS_TEMP) {
            return 0;
        }
        int rawTier = ((temp - HEAT_BASE_TEMP) / HEAT_STEP_TEMP) - 1;
        if (rawTier <= 0) {
            return 0;
        }
        return Math.min(rawTier, maxTierIndex);
    }

    /**
     * Clamps a recipe EU/t value to a valid recipe heat rate in {@code [7, Integer.MAX_VALUE]}.
     */
    public static int clampRecipeHeat(long eut) {
        if (eut <= MIN_RECIPE_HEAT) {
            return MIN_RECIPE_HEAT;
        }
        return eut >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) eut;
    }

    /**
     * Returns whether applying {@code delta} to {@code stored} stays within {@code [0, capacity]} without overflow.
     */
    public static boolean canApplyHeatDelta(long stored, long capacity, long delta) {
        if (capacity < 0L || stored < 0L || stored > capacity) {
            return false;
        }
        if (delta == Long.MIN_VALUE) {
            return false;
        }
        if (delta < 0L) {
            return stored >= -delta;
        }
        return delta <= capacity - stored;
    }

    /**
     * Computes scaled fluid drill yield per cycle without {@code int} multiplication overflow.
     */
    public static int computeFluidDrillYield(int regularYield, int remainingOps, int maxOps) {
        if (maxOps <= 0 || regularYield <= 0 || remainingOps <= 0) {
            return 0;
        }
        long scaled = ((long) regularYield * (long) remainingOps) / maxOps;
        return scaled > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) scaled;
    }

    /**
     * Computes displayed fuel consumption rate without divide-by-zero or {@code int} multiplication overflow.
     */
    public static int computeFuelFluidRate(int amount, int ocAmount, long eut, int efficiency) {
        if (eut == 0L || amount <= 0 || ocAmount <= 0 || efficiency <= 0) {
            return 0;
        }
        long needed = (long) amount * (long) ocAmount;
        double scaled = needed / (efficiency / 100.0D);
        if (scaled >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(0, (int) scaled);
    }

    /**
     * Bounds-checks a serialized {@code EnumFacing} index, falling back to SOUTH (index 3).
     */
    public static int safeFacingIndex(int raw) {
        return raw >= MIN_FACING_INDEX && raw <= MAX_FACING_INDEX ? raw : DEFAULT_VENTING_FACING_INDEX;
    }

    /**
     * Divides a non-negative duration or value by {@code parallel} without divide-by-zero or sign inversion.
     */
    public static int safeParallelDivide(int value, int parallel) {
        if (value <= 0) {
            return 0;
        }
        return parallel <= 1 ? value : value / parallel;
    }

    /**
     * Computes {@code eut * duration / conversionRate} with saturation to avoid signed {@code long} wraparound.
     */
    public static long saturatedSteamCost(long eut, int duration, double conversionRate) {
        if (eut <= 0L || duration <= 0) {
            return 0L;
        }
        if (conversionRate <= 0.0D || !Double.isFinite(conversionRate)) {
            return Long.MAX_VALUE;
        }
        long totalEu = eut > Long.MAX_VALUE / duration ? Long.MAX_VALUE : eut * duration;
        double steam = totalEu / conversionRate;
        if (!Double.isFinite(steam) || steam >= Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        return (long) steam;
    }
}
