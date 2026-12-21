package gregtech.loaders.recipe;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

final class WoodRecipeHelper {

    private WoodRecipeHelper() {}

    static int plankOutputCount(boolean nerfWoodCrafting) {
        return nerfWoodCrafting ? 2 : 4;
    }

    static int sawPlankOutputCount(boolean nerfWoodCrafting) {
        return nerfWoodCrafting ? 4 : 6;
    }

    static int treatedStickOutputCount(boolean nerfWoodCrafting) {
        return nerfWoodCrafting ? 2 : 4;
    }

    static @NotNull String resolveRecipeName(@Nullable String prefix, @Nullable String explicitName,
                                             @NotNull String woodName, @NotNull String suffix) {
        String base = explicitName != null ? explicitName : woodName + "_" + suffix;
        return prefix == null ? base : prefix + "_" + base;
    }

    static @NotNull String resolveDefaultRecipeName(@Nullable String prefix, @NotNull String woodName,
                                                    @NotNull String suffix) {
        String base = woodName + "_" + suffix;
        return prefix == null ? base : prefix + "_" + base;
    }

    static boolean shouldRemoveExistingRecipe(boolean hardFlag, @Nullable String existingName) {
        return hardFlag && existingName != null;
    }

    static boolean shouldAddDefaultCraftRecipe(boolean hardFlag, @Nullable String existingName) {
        return !hardFlag && existingName == null;
    }

    static boolean shouldAddSlabCraftRecipe(boolean addSlabFlag, boolean hardWoodRecipes) {
        return addSlabFlag && !hardWoodRecipes;
    }

    static boolean shouldAddHardBoatRecipe(boolean hardWoodRecipes, boolean hasSlab) {
        return hardWoodRecipes && hasSlab;
    }

    static boolean shouldRemoveCharcoal(boolean harderCharcoalRecipe, boolean removeCharcoalFlag) {
        return harderCharcoalRecipe && removeCharcoalFlag;
    }

    static boolean shouldAddCharcoal(boolean harderCharcoalRecipe, boolean addCharcoalFlag) {
        return !harderCharcoalRecipe && addCharcoalFlag;
    }

    static boolean shouldRemoveFireproofPlanks(@Nullable String prefix, boolean nerfWoodCrafting,
                                               @Nullable String planksRecipeName) {
        return prefix != null && nerfWoodCrafting && planksRecipeName != null;
    }

    static boolean shouldRegisterFruitGrowth(boolean fruitIsNull, boolean fruitIsEmpty) {
        return !fruitIsNull && !fruitIsEmpty;
    }
}
