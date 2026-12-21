package gregtech.loaders.recipe.handlers;

final class PartsRecipeHelper {

    static final int VOLTAGE_BLAST_TEMP_EXCLUSIVE = 2800;
    static final int ROTOR_GEAR_BLAST_TEMP_INCLUSIVE = 2800;
    static final int MIN_MULTI_PLATE = 2;
    static final int MAX_INGOT_MULTI_PLATE = 5;

    private PartsRecipeHelper() {}

    static long getVoltageMultiplier(int blastTemp, long ulvVoltage, long lvVoltage) {
        return blastTemp > VOLTAGE_BLAST_TEMP_EXCLUSIVE ? lvVoltage : ulvVoltage;
    }

    static long getSmallGearOrRotorBaseEUt(int blastTemp) {
        return blastTemp >= ROTOR_GEAR_BLAST_TEMP_INCLUSIVE ? 256L : 64L;
    }

    static int computeScaledMassDuration(long mass, int numerator, int denominator) {
        if (mass <= 0L || numerator <= 0 || denominator <= 0) {
            return 1;
        }
        long whole = mass / denominator;
        long rem = mass % denominator;
        if (whole > Integer.MAX_VALUE / numerator) {
            return Integer.MAX_VALUE;
        }
        long scaledRem = (rem * numerator) / denominator;
        long total = whole * numerator + scaledRem;
        if (total >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) total);
    }

    static boolean isValidPlateMultiplier(int multiplier) {
        return multiplier >= MIN_MULTI_PLATE;
    }

    static int multiPlateIngotPrefixIndex(int multiplier) {
        if (multiplier < MIN_MULTI_PLATE || multiplier > MAX_INGOT_MULTI_PLATE) {
            return -1;
        }
        return multiplier - MIN_MULTI_PLATE;
    }

    static int turbinePlateInputCount(boolean hasDoublePlate) {
        return hasDoublePlate ? 5 : 10;
    }

    static int gearSolidificationDuration(boolean isSmall) {
        return isSmall ? 20 : 100;
    }

    static int gearSolidificationFluidAmount(boolean isSmall, int unitL) {
        if (unitL <= 0) {
            return 0;
        }
        return isSmall ? unitL : (unitL > Integer.MAX_VALUE / 4 ? Integer.MAX_VALUE : unitL * 4);
    }
}
