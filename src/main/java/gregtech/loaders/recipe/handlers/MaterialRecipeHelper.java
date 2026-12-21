package gregtech.loaders.recipe.handlers;

import org.jetbrains.annotations.Nullable;

final class MaterialRecipeHelper {

    static final int VOLTAGE_BLAST_TEMP_THRESHOLD = 2800;
    static final int LIQUID_HELIUM_BLAST_TEMP_THRESHOLD = 5000;
    static final int LARGE_MIXER_COMPONENT_THRESHOLD = 6;
    static final int MIXER_CIRCUIT_MODULO = 10;

    private MaterialRecipeHelper() {}

    static long getVoltageMultiplier(int blastTemperature, long ulvVoltage, long lvVoltage) {
        return blastTemperature >= VOLTAGE_BLAST_TEMP_THRESHOLD ? lvVoltage : ulvVoltage;
    }

    static int computeMassDuration(long mass, int multiplier) {
        if (mass <= 0L || multiplier <= 0) {
            return 1;
        }
        if (mass > Integer.MAX_VALUE / multiplier) {
            return Integer.MAX_VALUE;
        }
        return (int) (mass * multiplier);
    }

    static int computeMixerTotalAmount(@Nullable long[] componentAmounts) {
        if (componentAmounts == null || componentAmounts.length == 0) {
            return 0;
        }
        long sum = 0L;
        for (long amount : componentAmounts) {
            if (amount <= 0L) {
                continue;
            }
            sum += amount;
            if (sum >= Integer.MAX_VALUE) {
                return Integer.MAX_VALUE;
            }
        }
        return (int) sum;
    }

    static boolean useLargeMixer(int componentTypes) {
        return componentTypes > LARGE_MIXER_COMPONENT_THRESHOLD;
    }

    static int computeMixerCircuit(int circuitOverride, int totalAmount) {
        if (circuitOverride > 0) {
            return circuitOverride;
        }
        if (totalAmount <= 0) {
            return MIXER_CIRCUIT_MODULO;
        }
        int mod = totalAmount % MIXER_CIRCUIT_MODULO;
        return mod == 0 ? MIXER_CIRCUIT_MODULO : mod;
    }

    static int computeMixerDuration(int durationOverride, int totalAmount) {
        if (durationOverride > 0) {
            return durationOverride;
        }
        return computeMassDuration(totalAmount, 20);
    }

    static int computeMixerEUt(int eutOverride, int defaultMvVoltage) {
        return eutOverride > 0 ? eutOverride : defaultMvVoltage;
    }

    static int computeEbfDuration(int durationOverride, long mass, int blastTemp) {
        if (durationOverride > 0) {
            return durationOverride;
        }
        if (mass <= 0L || blastTemp <= 0) {
            return 1;
        }
        double approx = (double) mass * (double) blastTemp / 50.0D;
        if (approx >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        long exact = (mass * (long) blastTemp) / 50L;
        return Math.max(1, (int) exact);
    }

    static int computeEbfGasDuration(int baseDuration, int tierDiff) {
        int safeBase = Math.max(1, baseDuration);
        int baseGasDuration = (int) (safeBase * 0.75D);
        int safeDiff = Math.max(0, tierDiff);
        int scaled = (int) (baseGasDuration * (1.0D - 0.1D * safeDiff));
        return Math.max(1, scaled);
    }

    static int computeVacuumDuration(int overrideDuration, long mass) {
        if (overrideDuration != -1) {
            return Math.max(1, overrideDuration);
        }
        return computeMassDuration(mass, 3);
    }

    static int computeVacuumEUt(int overrideEUt, int defaultMvVoltage) {
        return overrideEUt != -1 ? overrideEUt : defaultMvVoltage;
    }

    static boolean requiresLiquidHelium(int blastTemp) {
        return blastTemp >= LIQUID_HELIUM_BLAST_TEMP_THRESHOLD;
    }

    static int computeBlockItemCount(long materialAmount, long unitM) {
        if (materialAmount <= 0L || unitM <= 0L) {
            return 0;
        }
        long count = materialAmount / unitM;
        return count > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) count;
    }

    static int computeBlockFluidAmount(long materialAmount, long unitL, long unitM) {
        if (materialAmount <= 0L || unitL <= 0L || unitM <= 0L) {
            return 0;
        }
        long whole = materialAmount / unitM;
        long rem = materialAmount % unitM;
        if (whole > Integer.MAX_VALUE / unitL) {
            return Integer.MAX_VALUE;
        }
        long remFluid = rem <= Long.MAX_VALUE / unitL ? (rem * unitL) / unitM : (long) ((double) rem * unitL / unitM);
        long total = whole * unitL + remFluid;
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    static boolean allowHandCrafting(int workingTier, int hvTier, boolean disableManualCompression, boolean excluded) {
        return !excluded && !disableManualCompression && workingTier <= hvTier;
    }
}
