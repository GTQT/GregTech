package gregtech.loaders.recipe.handlers;

import org.jetbrains.annotations.Nullable;

final class PipeRecipeHelper {

    static final int SIZE_TINY = 0;
    static final int SIZE_SMALL = 1;
    static final int SIZE_NORMAL = 2;
    static final int SIZE_LARGE = 3;
    static final int SIZE_HUGE = 4;

    static final int VOLTAGE_BLAST_TEMP_THRESHOLD = 2800;

    private PipeRecipeHelper() {}

    static long getVoltageMultiplier(int blastTemp, long ulvVoltage, long lvVoltage) {
        return blastTemp >= VOLTAGE_BLAST_TEMP_THRESHOLD ? lvVoltage : ulvVoltage;
    }

    static @Nullable String resolveUnrestrictivePipeName(@Nullable String restrictivePrefixName) {
        if ("pipeSmallRestrictive".equals(restrictivePrefixName)) {
            return "pipeSmallItem";
        }
        if ("pipeNormalRestrictive".equals(restrictivePrefixName)) {
            return "pipeNormalItem";
        }
        if ("pipeLargeRestrictive".equals(restrictivePrefixName)) {
            return "pipeLargeItem";
        }
        if ("pipeHugeRestrictive".equals(restrictivePrefixName)) {
            return "pipeHugeItem";
        }
        return null;
    }

    static int getIngotCount(int pipeSize) {
        if (pipeSize == SIZE_TINY || pipeSize == SIZE_SMALL) return 1;
        if (pipeSize == SIZE_NORMAL) return 3;
        if (pipeSize == SIZE_LARGE) return 6;
        if (pipeSize == SIZE_HUGE) return 12;
        throw new IllegalArgumentException("Unknown pipe size: " + pipeSize);
    }

    static int getFluidAmount(int pipeSize, int unitL) {
        if (unitL <= 0) {
            throw new IllegalArgumentException("unitL must be positive: " + unitL);
        }
        if (pipeSize == SIZE_TINY) return unitL / 2;
        if (pipeSize == SIZE_SMALL) return unitL;
        if (pipeSize == SIZE_NORMAL) return unitL > Integer.MAX_VALUE / 3 ? Integer.MAX_VALUE : unitL * 3;
        if (pipeSize == SIZE_LARGE) return unitL > Integer.MAX_VALUE / 6 ? Integer.MAX_VALUE : unitL * 6;
        if (pipeSize == SIZE_HUGE) return unitL > Integer.MAX_VALUE / 12 ? Integer.MAX_VALUE : unitL * 12;
        throw new IllegalArgumentException("Unknown pipe size: " + pipeSize);
    }

    static int computeExtruderDuration(long mass, int pipeSize) {
        int mult = getExtruderDurationMultiplier(pipeSize);
        if (mass <= 0L) {
            return 1;
        }
        if (mass > Integer.MAX_VALUE / mult) {
            return Integer.MAX_VALUE;
        }
        return (int) (mass * mult);
    }

    static int computeSolidificationDuration(long mass, int pipeSize) {
        double factor = getSolidificationFactor(pipeSize);
        if (mass <= 0L) {
            return 1;
        }
        double raw = (double) mass * factor * 0.95D;
        if (raw >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) raw);
    }

    static int getWoodGlueAmount(int pipeSize) {
        if (pipeSize == SIZE_TINY || pipeSize == SIZE_SMALL) return 10;
        if (pipeSize == SIZE_NORMAL) return 20;
        if (pipeSize == SIZE_LARGE) return 50;
        if (pipeSize == SIZE_HUGE) return 100;
        throw new IllegalArgumentException("Unknown pipe size: " + pipeSize);
    }

    static int getWoodCircuitMeta(int pipeSize) {
        if (pipeSize == SIZE_TINY) return 18;
        if (pipeSize == SIZE_SMALL) return 12;
        if (pipeSize == SIZE_NORMAL) return 6;
        if (pipeSize == SIZE_LARGE) return 2;
        if (pipeSize == SIZE_HUGE) return 24;
        throw new IllegalArgumentException("Unknown pipe size: " + pipeSize);
    }

    static int getWoodAssemblerDuration(int pipeSize) {
        if (pipeSize == SIZE_TINY || pipeSize == SIZE_SMALL || pipeSize == SIZE_NORMAL) return 200;
        if (pipeSize == SIZE_LARGE || pipeSize == SIZE_HUGE) return 100;
        throw new IllegalArgumentException("Unknown pipe size: " + pipeSize);
    }

    private static int getExtruderDurationMultiplier(int pipeSize) {
        if (pipeSize == SIZE_TINY || pipeSize == SIZE_SMALL) return 1;
        if (pipeSize == SIZE_NORMAL) return 3;
        if (pipeSize == SIZE_LARGE) return 6;
        if (pipeSize == SIZE_HUGE) return 24;
        throw new IllegalArgumentException("Unknown pipe size: " + pipeSize);
    }

    private static double getSolidificationFactor(int pipeSize) {
        if (pipeSize == SIZE_TINY) return 0.5D;
        if (pipeSize == SIZE_SMALL) return 1.0D;
        if (pipeSize == SIZE_NORMAL) return 3.0D;
        if (pipeSize == SIZE_LARGE) return 6.0D;
        if (pipeSize == SIZE_HUGE) return 24.0D;
        throw new IllegalArgumentException("Unknown pipe size: " + pipeSize);
    }
}
