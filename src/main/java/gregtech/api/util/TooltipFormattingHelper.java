package gregtech.api.util;

import gregtech.api.GTValues;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Pure tooltip formatting helpers extracted from {@link FluidTooltipUtil} and
 * {@link gregtech.api.util.tooltips.PollutionComponent}.
 */
public final class TooltipFormattingHelper {

    private TooltipFormattingHelper() {}

    public static void deduplicateTrailingModName(@Nullable List<String> lines, @Nullable String modName) {
        if (lines == null || lines.size() <= 2 || modName == null || modName.isEmpty()) return;
        String target = stripFormatting(modName);
        if (target.isEmpty()) return;

        int first = 1;
        while (lines.size() > 2) {
            int last = lines.size() - 1;
            if (!target.equals(stripFormatting(lines.get(last)))) break;
            while (first < last && !target.equals(stripFormatting(lines.get(first)))) first++;
            if (first == last) break;
            lines.remove(last);
        }
    }

    private static String stripFormatting(@Nullable String text) {
        if (text == null) return "";
        if (text.indexOf('§') < 0) return text.trim();
        StringBuilder plain = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length() &&
                    "0123456789abcdefABCDEFklmnoKLMNOrR".indexOf(text.charAt(i + 1)) >= 0) {
                i++;
            } else {
                plain.append(c);
            }
        }
        return plain.toString().trim();
    }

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
