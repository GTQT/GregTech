package gregtech.api.capability.impl;

/**
 * Pure, class-initializer-free math and validation helpers for {@link AbstractRecipeLogic}.
 */
public final class RecipeLogicMath {

    private RecipeLogicMath() {}

    public static long saturatedNegate(long value) {
        return value == Long.MIN_VALUE ? Long.MAX_VALUE : -value;
    }

    public static long saturatedAbs(long value) {
        return value < 0L ? saturatedNegate(value) : value;
    }

    public static long saturatedAdd(long left, long right) {
        if (right > 0L && left > Long.MAX_VALUE - right) {
            return Long.MAX_VALUE;
        }
        if (right < 0L && left < Long.MIN_VALUE - right) {
            return Long.MIN_VALUE;
        }
        return left + right;
    }

    public static long saturatedMul(long left, long right) {
        if (left == 0L || right == 0L) {
            return 0L;
        }
        if (left == -1L) {
            return right == Long.MIN_VALUE ? Long.MAX_VALUE : -right;
        }
        if (right == -1L) {
            return left == Long.MIN_VALUE ? Long.MAX_VALUE : -left;
        }
        if (left > 0L) {
            if (right > 0L) {
                return left > Long.MAX_VALUE / right ? Long.MAX_VALUE : left * right;
            }
            return right < Long.MIN_VALUE / left ? Long.MIN_VALUE : left * right;
        }
        if (right > 0L) {
            return left < Long.MIN_VALUE / right ? Long.MIN_VALUE : left * right;
        }
        return left < Long.MAX_VALUE / right ? Long.MAX_VALUE : left * right;
    }

    /**
     * Returns {@code true} iff {@code 0 <= stored + delta <= capacity} holds without {@code long} overflow.
     */
    public static boolean canApplyEnergyDelta(long stored, long capacity, long delta) {
        if (capacity < 0L) {
            return false;
        }
        if (delta >= 0L) {
            return stored >= 0L && delta <= capacity && stored <= capacity - delta;
        }
        if (delta == Long.MIN_VALUE) {
            return false;
        }
        long drain = -delta;
        return stored >= drain && stored - drain <= capacity;
    }

    /**
     * Overflow-free energy start check for both consuming and generating recipes.
     * Negative {@code eut} is always treated as generation, and positive {@code eut} respects {@code consumesEnergy}.
     */
    public static boolean hasEnoughPower(long stored, long capacity, long eut, boolean consumesEnergy) {
        if (eut >= 0L) {
            return consumesEnergy ? stored >= eut : canFitGeneration(stored, capacity, eut);
        }
        return eut != Long.MIN_VALUE && canFitGeneration(stored, capacity, -eut);
    }

    private static boolean canFitGeneration(long stored, long capacity, long gain) {
        if (capacity < 0L) {
            return false;
        }
        if (stored >= 0L) {
            return gain <= capacity && stored <= capacity - gain;
        }
        return stored + gain <= capacity;
    }

    public static boolean isValidPositiveFinite(double value) {
        return Double.isFinite(value) && value > 0.0D;
    }

    public static long scaleDiscountedEUt(long eut, double discount) {
        if (!isValidPositiveFinite(discount)) {
            return Math.max(1L, eut);
        }
        long scaled = Math.round(eut * discount);
        return scaled <= 0L ? 1L : scaled;
    }

    public static int scaleDuration(int duration, double speedBonus) {
        if (duration <= 0) {
            return 1;
        }
        if (!isValidPositiveFinite(speedBonus)) {
            return duration;
        }
        long scaled = Math.round((double) duration * speedBonus);
        if (scaled <= 1L) {
            return 1;
        }
        return scaled >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) scaled;
    }

    public static long scaleEfficiency(long eut, double efficiency) {
        if (eut == 0L || efficiency == 1.0D) {
            return eut;
        }
        if (!Double.isFinite(efficiency) || efficiency < 0.0D) {
            return eut;
        }
        return (long) (eut * efficiency);
    }

    public static int clampOverclockTier(int tier, int minTier, int maxTier) {
        if (tier < minTier) {
            return minTier;
        }
        return Math.min(tier, maxTier);
    }

    public static boolean shouldPauseZeroEut(long eut, boolean canProgress) {
        return eut == 0L && !canProgress;
    }
}
