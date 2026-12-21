package gregtech.integration.theoneprobe.provider;

import net.minecraft.util.text.TextFormatting;

import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * Pure formatting and threshold calculations for {@link NuclearReactorInfoProvider}.
 */
public final class NuclearReactorDisplayHelper {

    public static final int BAR_COLOR_CRITICAL = 0xFF4444;
    public static final int BAR_COLOR_HIGH = 0xFFAA00;
    public static final int BAR_COLOR_MEDIUM = 0xFFFF00;
    public static final int BAR_COLOR_SAFE = 0x44FF44;

    private NuclearReactorDisplayHelper() {}

    /**
     * Computes reactor heat percentage using {@code long} intermediate math to avoid
     * {@code int} overflow on high-capacity reactors ({@code currentHeat > Integer.MAX_VALUE / 100}).
     */
    public static int computeHeatPercent(int currentHeat, int maxHeat) {
        if (maxHeat <= 0 || currentHeat <= 0) {
            return 0;
        }
        long percent = (currentHeat * 100L) / maxHeat;
        return percent > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) percent;
    }

    public static int heatBarColor(int heatPercent) {
        if (heatPercent >= 90) {
            return BAR_COLOR_CRITICAL;
        }
        if (heatPercent >= 70) {
            return BAR_COLOR_HIGH;
        }
        if (heatPercent >= 40) {
            return BAR_COLOR_MEDIUM;
        }
        return BAR_COLOR_SAFE;
    }

    public static boolean isOverheatWarning(int heatPercent) {
        return heatPercent >= 85;
    }

    public static @NotNull String formatCompactNumber(long number) {
        if (number >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", number / 1_000_000.0D);
        }
        if (number >= 1_000L) {
            return String.format(Locale.ROOT, "%.1fK", number / 1_000.0D);
        }
        return String.valueOf(number);
    }

    public static @NotNull String formatEnergyOutput(long output, boolean sneaking) {
        if (sneaking) {
            return String.valueOf(output);
        }
        if (output >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", output / 1_000_000.0D);
        }
        if (output >= 10_000L) {
            return String.format(Locale.ROOT, "%.1fK", output / 1_000.0D);
        }
        return String.valueOf(output);
    }

    public static @NotNull String formatHeatSuffix(int currentHeat, int maxHeat, boolean sneaking) {
        if (sneaking || maxHeat < 10_000) {
            return currentHeat + " / " + maxHeat + " HU";
        }
        return formatCompactNumber(currentHeat) + " / " + formatCompactNumber(maxHeat) + " HU";
    }

    public static @NotNull String formatReactorStatus(boolean meltdown, boolean active) {
        if (meltdown) {
            return TextFormatting.RED + "✗ " + TextFormatting.BOLD + "反应堆熔毁";
        }
        if (active) {
            return TextFormatting.GREEN + "✓ " + TextFormatting.BOLD + "运行中";
        }
        return TextFormatting.GRAY + "○ " + TextFormatting.BOLD + "待机";
    }

    public static boolean hasAnyComponents(int fuelRods, int heatVents, int coolantCells, int reflectors) {
        return fuelRods > 0 || heatVents > 0 || coolantCells > 0 || reflectors > 0;
    }

    public static boolean isComponentDepleted(int damage, int maxDurability) {
        return maxDurability > 0 && damage >= maxDurability;
    }
}
