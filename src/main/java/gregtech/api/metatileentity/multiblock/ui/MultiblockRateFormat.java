package gregtech.api.metatileentity.multiblock.ui;

import java.util.Locale;

/**
 * Locale-independent rate calculation and formatting helpers for {@link MultiblockUIBuilder}.
 * Free of static initializers, non-constant static fields, and enum switches.
 */
public final class MultiblockRateFormat {

    private MultiblockRateFormat() {}

    public static float calculatePerSecond(int recipeLength, long amount) {
        if (recipeLength <= 0 || amount == 0L) {
            return 0.0F;
        }
        return ((float) amount / recipeLength) * 20.0F;
    }

    public static String formatRateValue(float value) {
        if (!Float.isFinite(value)) {
            return "0";
        }
        return String.format(Locale.ROOT, "%,.2f", value).replaceAll("\\.?0+$", "");
    }

    public static String formatPerSecond(int recipeLength, long amount) {
        return formatRateValue(calculatePerSecond(recipeLength, amount)) + "/s";
    }

    public static String formatPerMinute(int recipeLength, long amount) {
        return formatRateValue(calculatePerSecond(recipeLength, amount) * 60.0F) + "/m";
    }

    public static String formatPerHour(int recipeLength, long amount) {
        return formatRateValue(calculatePerSecond(recipeLength, amount) * 3600.0F) + "/h";
    }

    public static String formatPerDay(int recipeLength, long amount) {
        return formatRateValue(calculatePerSecond(recipeLength, amount) * 86400.0F) + "/d";
    }
}
