package gregtech.loaders.recipe.handlers;

import org.jetbrains.annotations.Nullable;

final class WireRecipeHelper {

    static final int VOLTAGE_BLAST_TEMP_THRESHOLD = 2800;

    private WireRecipeHelper() {}

    static boolean canDouble(int wireIndex, int orderLength) {
        return wireIndex >= 0 && wireIndex < orderLength - 1;
    }

    static boolean canSplit(int wireIndex, int orderLength) {
        return wireIndex > 0 && wireIndex < orderLength;
    }

    static boolean canQuadruple(int wireIndex, int orderLength) {
        return wireIndex >= 0 && wireIndex < orderLength - 2;
    }

    static int compressionCountAndCircuit(int step) {
        if (step < 1 || step > 4) {
            throw new IllegalArgumentException("Wire compression step out of range [1, 4]: " + step);
        }
        return 1 << step;
    }

    static int computeRubberPlateCount(long secondaryAmount, long unitM) {
        if (secondaryAmount <= 0L || unitM <= 0L) {
            return 0;
        }
        long count = secondaryAmount / unitM;
        return count > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) count;
    }

    static long getVoltageMultiplier(int blastTemp, long ulvVoltage, long lvVoltage) {
        return blastTemp >= VOLTAGE_BLAST_TEMP_THRESHOLD ? lvVoltage : ulvVoltage;
    }

    static int computeWireDuration(long mass, int multiplier) {
        if (mass <= 0L || multiplier <= 0) {
            return 1;
        }
        if (mass > Integer.MAX_VALUE / multiplier) {
            return Integer.MAX_VALUE;
        }
        return (int) (mass * multiplier);
    }

    static int computeLoomFluidAmount(int multiplier, int unitL) {
        if (multiplier <= 0 || unitL <= 0) {
            return 0;
        }
        if (multiplier > Integer.MAX_VALUE / unitL) {
            return Integer.MAX_VALUE;
        }
        return multiplier * unitL;
    }

    static @Nullable String deriveCablePrefixName(@Nullable String wirePrefixName) {
        if (wirePrefixName == null || !wirePrefixName.startsWith("wire") || wirePrefixName.length() <= 4) {
            return null;
        }
        return "cable" + wirePrefixName.substring(4);
    }

    static int getInsulationAmount(@Nullable String cablePrefixName) {
        if ("cableGtSingle".equals(cablePrefixName)) return 1;
        if ("cableGtDouble".equals(cablePrefixName)) return 1;
        if ("cableGtQuadruple".equals(cablePrefixName)) return 2;
        if ("cableGtOctal".equals(cablePrefixName)) return 3;
        if ("cableGtHex".equals(cablePrefixName)) return 5;
        return -1;
    }

    static int computeCableAmount(long materialAmount, long unitM) {
        if (materialAmount <= 0L || unitM <= 0L) {
            return 0;
        }
        long whole = materialAmount / unitM;
        long rem = materialAmount % unitM;
        if (whole > Integer.MAX_VALUE / 2L) {
            return Integer.MAX_VALUE;
        }
        long extra = rem <= Long.MAX_VALUE / 2L ? (rem * 2L) / unitM : 1L;
        return (int) (whole * 2L + extra);
    }

    static boolean needsManualCableRecipe(int voltageTier, int lvTier) {
        return voltageTier <= lvTier;
    }

    static boolean allowsRubberCovering(int voltageTier, int evTier) {
        return voltageTier <= evTier;
    }

    static boolean needsPvcFoilForRubber(int voltageTier, int evTier) {
        return voltageTier == evTier;
    }

    static boolean needsPvcFoilForSynthetic(int voltageTier, int evTier) {
        return voltageTier >= evTier;
    }

    static boolean needsPpsFoil(int voltageTier, int luvTier) {
        return voltageTier >= luvTier;
    }

    static int computeRubberFluid(int insulationAmount, int unitL) {
        return computeLoomFluidAmount(insulationAmount, unitL);
    }

    static int computeSiliconeFluid(int insulationAmount, int unitL) {
        return computeRubberFluid(insulationAmount, unitL) / 2;
    }

    static int computeSbrFluid(int insulationAmount, int unitL) {
        return computeRubberFluid(insulationAmount, unitL) / 4;
    }
}
