package gregtech.common.command.material;

import net.minecraft.util.text.TextFormatting;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Pure Java 8 formatting helper for {@link CommandMaterialInfo} and {@link CommandMaterialComponent}.
 */
public final class MaterialCommandFormatHelper {

    private MaterialCommandFormatHelper() {}

    @NotNull
    public static String formatHexRgb(int rgb) {
        return String.format(Locale.ROOT, "%06X", rgb & 0xFFFFFF);
    }

    @NotNull
    public static String resolveIconSetName(@Nullable String iconSetName) {
        return iconSetName == null ? "NONE" : iconSetName;
    }

    public static boolean hasFormula(@Nullable String formula) {
        return formula != null && !formula.isEmpty();
    }

    @NotNull
    public static String formatComponent(long amount, @NotNull String localizedName) {
        if (amount > 1L) {
            return TextFormatting.GREEN.toString() + amount + "x " + TextFormatting.GOLD + localizedName;
        }
        return TextFormatting.GOLD.toString() + localizedName;
    }

    @NotNull
    public static String joinComponents(@NotNull List<String> formattedComponents) {
        return String.join(", ", formattedComponents);
    }
}
