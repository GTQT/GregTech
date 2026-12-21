package gregtech.loaders.recipe.handlers;

final class FluidRecipeHelper {

    static final double WATER_TEMP_DELTA = 100.0D;
    static final double WATER_SPECIFIC_HEAT = 4168.0D;
    static final int STEAM_PER_WATER_MB = 160;

    private FluidRecipeHelper() {}

    static int computeCoolantAmount(int waterAmount, double efficiencyMultiplier,
                                    double specificHeatCapacity, int hotTemp, int coldTemp) {
        if (waterAmount <= 0) {
            return -1;
        }
        if (!Double.isFinite(efficiencyMultiplier) || efficiencyMultiplier <= 0.0D) {
            return -1;
        }
        if (!Double.isFinite(specificHeatCapacity) || specificHeatCapacity <= 0.0D) {
            return -1;
        }
        long tempDelta = (long) hotTemp - (long) coldTemp;
        if (tempDelta <= 0L) {
            return -1;
        }
        double numerator = WATER_TEMP_DELTA * WATER_SPECIFIC_HEAT * waterAmount * efficiencyMultiplier;
        double denominator = specificHeatCapacity * (double) tempDelta;
        double raw = Math.ceil(numerator / denominator);
        if (!Double.isFinite(raw) || raw >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) raw);
    }

    static int computeSteamAmount(int waterAmount) {
        if (waterAmount <= 0) {
            return 0;
        }
        if (waterAmount > Integer.MAX_VALUE / STEAM_PER_WATER_MB) {
            return Integer.MAX_VALUE;
        }
        return waterAmount * STEAM_PER_WATER_MB;
    }
}
