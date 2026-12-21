package gregtech.integration.jei.utils.render;

import gregtech.api.recipes.chance.output.ChancedOutputLogic;

import org.jetbrains.annotations.Nullable;

/**
 * Shared pure overlay text and coordinate helper for {@link ItemStackTextRenderer} and {@link FluidStackTextRenderer}.
 */
public final class ChanceOverlayHelper {

    private ChanceOverlayHelper() {}

    public static @Nullable String formatChanceBadge(int chanceBase, int chanceBoost,
                                                     @Nullable ChancedOutputLogic chanceLogic) {
        if (chanceBase < 0) {
            return null;
        }
        String text = (chanceBase / 100) + "%";
        if (chanceLogic != null && chanceLogic != ChancedOutputLogic.NONE && chanceLogic != ChancedOutputLogic.OR) {
            return text + "*";
        }
        if (chanceBoost > 0) {
            return text + "+";
        }
        return text;
    }

    public static @Nullable String formatOverlayBadge(int chanceBase, int chanceBoost,
                                                      @Nullable ChancedOutputLogic chanceLogic,
                                                      boolean notConsumed) {
        String chance = formatChanceBadge(chanceBase, chanceBoost, chanceLogic);
        if (chance != null) {
            return chance;
        }
        return notConsumed ? "NC" : null;
    }

    public static int computeOverlayRightX(int slotX, int stringWidth) {
        return (slotX + 6) * 2 - stringWidth + 19;
    }

    public static int computeTopOverlayY(int slotY) {
        return (slotY + 1) * 2;
    }

    public static int computeBottomOverlayY(int slotY) {
        return (slotY + 11) * 2;
    }
}
