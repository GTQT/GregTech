package gregtech.common.metatileentities.multi.multiblockpart;

import com.google.common.math.LongMath;

/**
 * Pure, zero-{@code <clinit>} math and validation helpers for tiered multiblock hatches and buses.
 */
public final class HatchTierConfigMath {

    private static final int ACCELERATE_BASE = 52;
    private static final int ACCELERATE_STEP = 2;
    private static final int MAX_PERCENTAGE = 100;

    private static final int OVERCLOCK_TIER_OFFSET = 6;
    private static final int MIN_DIVISOR = 2;

    private static final int MIN_PARALLEL = 1;
    private static final int MAX_PARALLEL_TIER = 16;

    private static final int MIN_THREAD = 1;
    private static final int MAX_THREAD_TIER = 31;

    private static final long MIN_VOLTAGE = 1L;
    private static final int MIN_AMPERAGE = 1;
    private static final long EXPORT_ENERGY_MULTIPLIER = 64L;
    private static final long IMPORT_ENERGY_MULTIPLIER = 16L;

    private static final int HEAT_BASE_TEMP = 373;
    private static final int HEAT_STEP = 200;
    private static final int MAX_REDSTONE = 15;

    private static final int HUGE_SLOT_BASE = 64;
    private static final int HUGE_SLOT_MAX_TIER = 13;

    private HatchTierConfigMath() {}

    public static int defaultMinPercentage(int tier) {
        return ACCELERATE_BASE - tier * ACCELERATE_STEP;
    }

    public static int clampPercentage(int value, int minPct) {
        return Math.max(minPct, Math.min(value, MAX_PERCENTAGE));
    }

    public static int loadPercentage(boolean hasKey, int raw, int minPct) {
        return hasKey ? clampPercentage(raw, minPct) : minPct;
    }

    public static int defaultMaxDivisor(int tier) {
        return tier - OVERCLOCK_TIER_OFFSET;
    }

    public static int clampDivisor(int value, int maxDiv) {
        return Math.max(MIN_DIVISOR, Math.min(value, maxDiv));
    }

    public static int loadDivisor(boolean hasKey, int raw, int maxDiv) {
        return hasKey ? clampDivisor(raw, maxDiv) : maxDiv;
    }

    public static int defaultMaxParallel(int tier) {
        if (tier < 0) {
            return MIN_PARALLEL;
        }
        if (tier >= MAX_PARALLEL_TIER) {
            return Integer.MAX_VALUE;
        }
        return (int) (1L << (2 * tier));
    }

    public static int clampParallel(int value, int maxPar) {
        return Math.max(MIN_PARALLEL, Math.min(value, maxPar));
    }

    public static int loadParallel(boolean hasKey, int raw, int maxPar) {
        return hasKey ? clampParallel(raw, maxPar) : maxPar;
    }

    public static int defaultMaxThread(int tier) {
        if (tier < 0) {
            return MIN_THREAD;
        }
        if (tier >= MAX_THREAD_TIER) {
            return Integer.MAX_VALUE;
        }
        return (int) (1L << tier);
    }

    public static int clampThread(int value, int maxThread) {
        return Math.max(MIN_THREAD, Math.min(value, maxThread));
    }

    public static int loadThread(boolean hasKey, int raw, int maxThread) {
        return hasKey ? clampThread(raw, maxThread) : maxThread;
    }

    public static long energyHatchCapacity(long tierVoltage, int amperage, boolean isExport) {
        if (tierVoltage <= 0L || amperage <= 0) {
            return 0L;
        }
        long multiplier = isExport ? EXPORT_ENERGY_MULTIPLIER : IMPORT_ENERGY_MULTIPLIER;
        return LongMath.saturatedMultiply(LongMath.saturatedMultiply(tierVoltage, multiplier), amperage);
    }

    public static long clampVoltage(long voltage, long maxVoltage) {
        return Math.max(MIN_VOLTAGE, Math.min(voltage, maxVoltage));
    }

    public static long loadVoltage(boolean hasKey, long raw, long maxVoltage) {
        return hasKey ? clampVoltage(raw, maxVoltage) : maxVoltage;
    }

    public static int clampAmperage(int amperage, int maxAmperage) {
        return Math.max(MIN_AMPERAGE, Math.min(amperage, maxAmperage));
    }

    public static int loadAmperage(boolean hasKey, int raw, int maxAmperage) {
        return hasKey ? clampAmperage(raw, maxAmperage) : maxAmperage;
    }

    public static int heatSensorSignal(int temperature, boolean reverse) {
        long raw = ((long) temperature - HEAT_BASE_TEMP) / HEAT_STEP;
        int tier = (int) Math.max(0L, Math.min(raw, MAX_REDSTONE));
        return reverse ? tier : MAX_REDSTONE - tier;
    }

    public static double fuelDepletionRatio(double depletionPoint, double duration, boolean reactorLocked,
                                            double totalDepletion, double rodWeight) {
        if (duration <= 0.0D || !Double.isFinite(duration)) {
            return 0.0D;
        }
        double remaining = reactorLocked ? depletionPoint - totalDepletion * rodWeight : depletionPoint;
        return 1.0D - (remaining / duration);
    }

    public static boolean isFuelDepleted(double depletionPoint, double totalDepletion, double rodWeight) {
        return depletionPoint <= totalDepletion * rodWeight;
    }

    public static int squareGridSide(int tier, int maxTierCap) {
        return 1 + Math.max(0, Math.min(maxTierCap, tier));
    }

    public static int squareInventorySlots(int tier, int maxTierCap) {
        int side = squareGridSide(tier, maxTierCap);
        return side * side;
    }

    public static int fluidHatchCapacity(int baseMb, int tier) {
        if (baseMb <= 0) {
            return 0;
        }
        if (tier <= 0) {
            return baseMb;
        }
        if (tier >= 31) {
            return Integer.MAX_VALUE;
        }
        long scaled = LongMath.saturatedMultiply(baseMb, 1L << tier);
        return (int) Math.min(Integer.MAX_VALUE, scaled);
    }

    public static int multiFluidTankCapacity(int baseMb, int tier, int numSlots) {
        if (baseMb <= 0) {
            return 0;
        }
        int divisor;
        if (numSlots == 4) {
            divisor = 4;
        } else if (numSlots == 9) {
            divisor = 8;
        } else if (numSlots == 16) {
            divisor = 16;
        } else {
            divisor = 1;
        }
        if (tier >= 35) {
            return Integer.MAX_VALUE;
        }
        long multiplier = tier <= 0 ? 1L : (1L << tier);
        long scaled = LongMath.saturatedMultiply(baseMb, multiplier) / divisor;
        return (int) Math.min(Integer.MAX_VALUE, scaled);
    }

    public static int hugeSlotCapacity(int tier) {
        if (tier <= 0) {
            return HUGE_SLOT_BASE;
        }
        if (tier >= HUGE_SLOT_MAX_TIER) {
            return Integer.MAX_VALUE;
        }
        return (int) ((long) HUGE_SLOT_BASE << (2 * tier));
    }
}
