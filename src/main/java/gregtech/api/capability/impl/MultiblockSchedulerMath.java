package gregtech.api.capability.impl;

/**
 * Pure, class-initializer-free scheduler math helpers for {@link MultiblockRecipeLogic}.
 */
public final class MultiblockSchedulerMath {

    private MultiblockSchedulerMath() {}

    public static int saturatingOperationCount(long operations) {
        if (operations <= 0L) {
            return 0;
        }
        return operations > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) operations;
    }

    public static long saturatingMultiply(long value, int multiplier) {
        return RecipeLogicMath.saturatedMul(value, multiplier);
    }

    public static long totalPowerBudget(long voltage, long amperage) {
        if (voltage <= 0L || amperage <= 0L) {
            return 0L;
        }
        return RecipeLogicMath.saturatedMul(voltage, amperage);
    }

    public static int allocateInputParallel(int maxParallelBudget, int effectiveParallelLimit,
                                            int perSlotParallelCap, long remainingBasePower,
                                            long baseEUt, boolean multiplyPower) {
        int boundedBudget = Math.min(maxParallelBudget, effectiveParallelLimit);
        if (boundedBudget <= 0) {
            return 0;
        }
        int maxInputParallel;
        if (multiplyPower) {
            if (remainingBasePower < baseEUt) {
                return 0;
            }
            maxInputParallel = baseEUt > 0L
                    ? (int) Math.min(boundedBudget, remainingBasePower / baseEUt)
                    : boundedBudget;
        } else {
            maxInputParallel = boundedBudget;
        }
        if (perSlotParallelCap > 0) {
            maxInputParallel = Math.min(maxInputParallel, perSlotParallelCap);
        }
        return Math.max(0, maxInputParallel);
    }

    public static int shrinkParallelForPowerBudget(int currentParallel, long perParallelEUt, long ocPowerBudget) {
        if (currentParallel <= 0 || ocPowerBudget <= 0L) {
            return 0;
        }
        long safePerParallel = Math.max(1L, perParallelEUt);
        long fit = ocPowerBudget / safePerParallel;
        if (fit <= 0L) {
            return 0;
        }
        return fit >= currentParallel ? currentParallel : (int) fit;
    }

    public static long recomputeOverclockedEUt(long overclockedEUt, int oldParallel, int newParallel,
                                               int subTickParallel, long ocPowerBudget) {
        if (newParallel <= 0 || oldParallel <= 0 || ocPowerBudget <= 0L || overclockedEUt <= 0L) {
            return 0L;
        }
        long maxPerSubTick = ocPowerBudget / Math.max(1, subTickParallel);
        if (newParallel >= oldParallel) {
            return Math.min(overclockedEUt, maxPerSubTick);
        }
        long perUnit = overclockedEUt / oldParallel;
        long rem = overclockedEUt % oldParallel;
        long remCeil = rem == 0L ? 0L : (rem * newParallel - 1L) / oldParallel + 1L;
        long scaled = Math.max(1L, RecipeLogicMath.saturatedAdd(
                RecipeLogicMath.saturatedMul(perUnit, newParallel), remCeil));
        return Math.min(scaled, maxPerSubTick);
    }

    public static int checkedParallelAmount(int unit, int parallel) {
        if (unit < 0 || parallel < 0) {
            throw new IllegalArgumentException(
                    "Parallel amount operands must be non-negative: unit=" + unit + ", parallel=" + parallel);
        }
        return Math.multiplyExact(unit, parallel);
    }

    public static int clampPostOverclockDuration(int duration, int maintenanceProblems) {
        if (duration <= 0) {
            return 1;
        }
        if (maintenanceProblems <= 0) {
            return duration;
        }
        long extra = ((long) duration * maintenanceProblems) / 10L;
        long result = (long) duration + extra;
        return result > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) result;
    }
}
