package gregtech.common.blocks.foam;

import org.jetbrains.annotations.NotNull;

/**
 * Pure Java 8 hardening, petrification, and property helper for {@link BlockFoam} and {@link BlockPetrifiedFoam}
 * with zero static initialization.
 */
public final class FoamBlockHelper {

    public static final String SAND_ORE_DICT = "sand";
    public static final int SKY_DAYTIME_LIGHT_LEVEL = 16;
    public static final int PETRIFICATION_LIGHT_OFFSET = 20;

    public static final String FOAM_TRANSLATION_KEY = "gt.foam";
    public static final String REINFORCED_FOAM_TRANSLATION_KEY = "gt.reinforced_foam";
    public static final String PETRIFIED_FOAM_TRANSLATION_KEY = "gt.petrified_foam";
    public static final String REINFORCED_STONE_TRANSLATION_KEY = "gt.reinforced_stone";

    private FoamBlockHelper() {}

    @NotNull
    public static String foamTranslationKey(boolean isReinforced) {
        return isReinforced ? REINFORCED_FOAM_TRANSLATION_KEY : FOAM_TRANSLATION_KEY;
    }

    public static int petrificationRollBound(int lightLevel) {
        return Math.max(1, PETRIFICATION_LIGHT_OFFSET - lightLevel);
    }

    public static boolean shouldPetrifyOnRoll(int roll) {
        return roll == 0;
    }

    public static boolean shouldConsumeSand(boolean isCreativeMode) {
        return !isCreativeMode;
    }

    @NotNull
    public static String petrifiedTranslationKey(boolean isReinforced) {
        return isReinforced ? REINFORCED_STONE_TRANSLATION_KEY : PETRIFIED_FOAM_TRANSLATION_KEY;
    }

    public static float petrifiedResistance(boolean isReinforced) {
        return isReinforced ? 16.0f : 4.0f;
    }

    public static float petrifiedHardness(boolean isReinforced) {
        return isReinforced ? 4.0f : 1.0f;
    }

    public static int petrifiedHarvestLevel(boolean isReinforced) {
        return isReinforced ? 2 : 1;
    }
}
