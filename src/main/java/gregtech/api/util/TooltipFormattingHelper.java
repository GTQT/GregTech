package gregtech.api.util;

import gregtech.api.GTValues;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Pure tooltip formatting helpers extracted from {@link FluidTooltipUtil} and
 * {@link gregtech.api.util.tooltips.PollutionComponent}.
 */
public final class TooltipFormattingHelper {

    private TooltipFormattingHelper() {}

    public static boolean hasCustomFluidTooltip(@Nullable String tooltips) {
        return tooltips != null && !tooltips.isEmpty() && !"null".equals(tooltips);
    }

    static @Nullable String ingotMolTooltip(int amount, boolean shiftDown, Locale locale) {
        if (!shiftDown || amount <= GTValues.L) return null;
        return formatIngotMolBreakdown(amount, GTValues.L, locale);
    }

    @NotNull
    public static String formatIngotMolBreakdown(int amount, int unitL) {
        return formatIngotMolBreakdown(amount, unitL, Locale.ROOT);
    }

    private static @NotNull String formatIngotMolBreakdown(int amount, int unitL, Locale locale) {
        if (unitL <= 0) {
            throw new IllegalArgumentException("unitL must be positive: " + unitL);
        }
        int numIngots = amount / unitL;
        int extra = amount % unitL;
        String fluidAmount = String.format(locale, " %,d L = %,d * %d L", amount, numIngots, unitL);
        if (extra != 0) {
            fluidAmount += String.format(locale, " + %d L", extra);
        }
        return fluidAmount;
    }

    @NotNull
    public static String extractModIdFromFluidName(@Nullable String defaultFluidName) {
        if (defaultFluidName == null) {
            throw new IllegalStateException(
                    "Tried to get the mod name of a fluid that isn't registered to the Forge FluidRegistry");
        }
        int colon = defaultFluidName.indexOf(':');
        if (colon <= 0) {
            throw new IllegalStateException("Invalid fluid registry name: " + defaultFluidName);
        }
        return defaultFluidName.substring(0, colon);
    }

    public static double computePollutionFluxPerSecond(double pollutionPerSecond) {
        return pollutionPerSecond / 400.0D;
    }

    @NotNull
    public static String formatPollutionValue(double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0E-6D) {
            return Long.toString(Math.round(value));
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
