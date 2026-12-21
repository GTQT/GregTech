package gregtech.common.metatileentities.multi.electric.generator;

import com.google.common.math.LongMath;

import java.util.function.IntSupplier;

public final class LargeTurbineMath {

    private LargeTurbineMath() {}

    public static int effectiveEfficiency(int holderPercent, boolean steam) {
        return steam ? Math.min(holderPercent, 250) : holderPercent;
    }

    public static SteamBudget steamBudget(long carry, long fuelLimit, long recipeEUt, int duration, int parallel,
                                          int holderPercent, long voltage) {
        long paid = Math.max(0L, carry);
        if (parallel > 0 && duration > 0 && fuelLimit > 0L) {
            long nominal = recipeEUt == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(recipeEUt);
            nominal = LongMath.saturatedMultiply(nominal, (long) duration * parallel);
            long earned = scaleRotorPower(nominal, effectiveEfficiency(holderPercent, true));
            paid = LongMath.saturatedAdd(paid, Math.min(fuelLimit, earned));
        }
        // Reserve the original cycle once. Maintenance and rotor changes only affect the rate of withdrawal.
        long excess = consumeRedemptionExcess(paid, duration, voltage);
        return new SteamBudget(paid - excess, excess);
    }

    public static final class SteamBudget {

        private long remaining;
        private final long excess;

        public SteamBudget(long remaining, long excess) {
            this.remaining = Math.max(0L, remaining);
            this.excess = Math.max(0L, excess);
        }

        public long remaining() {
            return remaining;
        }

        public long excess() {
            return excess;
        }

        public long limit(long requested) {
            return Math.min(remaining, Math.max(0L, requested));
        }

        public void debit(long delivered) {
            remaining -= limit(delivered);
        }
    }

    public static long scaleRotorPower(long baseOutput, int percent) {
        if (baseOutput <= 0L || percent <= 0) {
            return 0L;
        }
        long whole = LongMath.saturatedMultiply(baseOutput / 100L, percent);
        return LongMath.saturatedAdd(whole, baseOutput % 100L * percent / 100L);
    }

    public static long productionAtSpeed(long production, int speed, int maxSpeed) {
        if (maxSpeed <= 0 || speed >= maxSpeed) {
            return production;
        }
        double ratio = Math.max(0, speed) / (double) maxSpeed;
        return (long) (production * ratio * ratio);
    }

    public static int parallelToReachVoltage(long recipeEUt, double efficiency, long voltage, long excess) {
        if (recipeEUt == 0L || !(efficiency > 0.0D) || !Double.isFinite(efficiency) || voltage <= excess) {
            return 0;
        }
        return (int) Math.ceil((voltage - excess) / (Math.abs((double) recipeEUt) * efficiency));
    }

    public static int parallelForCycle(long recipeEUt, int recipeDuration, double efficiency, long turbineMaxVoltage,
                                       long excessEnergy) {
        if (recipeEUt == 0L || !(efficiency > 0.0D) || !Double.isFinite(efficiency) || turbineMaxVoltage <= 0L) {
            return 0;
        }
        int duration = Math.max(1, recipeDuration);
        double totalNeeded = (double) turbineMaxVoltage * duration - excessEnergy;
        if (totalNeeded <= 0.0D) {
            return 0;
        }
        return (int) Math.ceil(totalNeeded / (Math.abs((double) recipeEUt) * efficiency * duration));
    }

    public static int redemptionTicks(int recipeDuration, long turbineMaxVoltage, long excessEnergy) {
        if (turbineMaxVoltage <= 0L || excessEnergy < turbineMaxVoltage) {
            return 0;
        }
        int baseDuration = Math.max(1, recipeDuration);
        long affordableTicks = excessEnergy / turbineMaxVoltage;
        return (int) Math.max(1L, Math.min(baseDuration, affordableTicks));
    }

    public static long consumeRedemptionExcess(long excessEnergy, int duration, long turbineMaxVoltage) {
        if (excessEnergy <= 0L || duration <= 0 || turbineMaxVoltage <= 0L) {
            return Math.max(0L, excessEnergy);
        }
        long consumed = LongMath.saturatedMultiply(duration, turbineMaxVoltage);
        return consumed >= excessEnergy ? 0L : excessEnergy - consumed;
    }

    public static long accumulateExcessEnergy(long excessEnergy, long recipeEUt, int recipeDuration, double efficiency,
                                              int parallel, long turbineMaxVoltage) {
        int duration = Math.max(1, recipeDuration);
        double produced = parallel * Math.abs((double) recipeEUt) * efficiency * duration;
        double consumed = (double) turbineMaxVoltage * duration;
        return Math.max(0L, (long) (excessEnergy + produced - consumed));
    }

    public static boolean hasFuel(int available, int perRecipe, int parallel) {
        return perRecipe > 0 && parallel > 0 && available >= (long) perRecipe * parallel;
    }

    public static boolean canDoRecipeWithParallel(long recipeEUt, int recipeDuration, double efficiency,
                                                  long turbineMaxVoltage, long excessEnergy,
                                                  IntSupplier availableFuelSupplier, int fuelPerRecipe) {
        if (turbineMaxVoltage > 0L && excessEnergy >= turbineMaxVoltage) {
            return true;
        }
        int parallel = parallelForCycle(recipeEUt, recipeDuration, efficiency, turbineMaxVoltage, excessEnergy);
        return parallel > 0 && hasFuel(availableFuelSupplier.getAsInt(), fuelPerRecipe, parallel);
    }
}
