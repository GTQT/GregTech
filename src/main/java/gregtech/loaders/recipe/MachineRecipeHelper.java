package gregtech.loaders.recipe;

import gregtech.api.recipes.crafting.Component;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

final class MachineRecipeHelper {

    // GT5U parity: 6 minutes per steel ingot, 54 minutes per steel block, 2 minutes per 2-dust smelting step.
    static final int PBF_INGOT_BASE_DURATION = 7200;
    static final int PBF_BLOCK_BASE_DURATION = 64800;
    static final int PBF_SMELTING_BASE_DURATION = 2400;
    static final int PBF_QUARTZITE_BASE_DURATION = 800;
    static final double PBF_COKE_TIME_MULTIPLIER = 2.0D / 3.0D;
    static final int ALLOY_SMELTER_DURATION_MULTIPLIER = 50;

    private MachineRecipeHelper() {}

    static Object @Nullable [] prepareRecipe(int tier, Object @Nullable [] recipe) {
        if (recipe == null || recipe.length == 0) {
            return null;
        }
        Object[] prepared = Arrays.copyOf(recipe, recipe.length);
        for (int i = 0; i < prepared.length; i++) {
            if (prepared[i] instanceof Component) {
                Object ingredient = ((Component) prepared[i]).getIngredient(tier);
                if (ingredient == null) {
                    return null;
                }
                prepared[i] = ingredient;
            }
        }
        return prepared;
    }

    static int computePbfDuration(int baseDuration, double timeMultiplier) {
        if (baseDuration <= 0 || !Double.isFinite(timeMultiplier) || timeMultiplier <= 0.0D) {
            return 1;
        }
        double raw = (double) baseDuration * timeMultiplier;
        if (raw >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) raw);
    }

    static int computeAlloySmelterDuration(long outputAmount) {
        if (outputAmount <= 0L) {
            return 1;
        }
        if (outputAmount > Integer.MAX_VALUE / ALLOY_SMELTER_DURATION_MULTIPLIER) {
            return Integer.MAX_VALUE;
        }
        return (int) (outputAmount * ALLOY_SMELTER_DURATION_MULTIPLIER);
    }

    static int computePairedListSize(int leftSize, int rightSize) {
        if (leftSize <= 0 || rightSize <= 0) {
            return 0;
        }
        return Math.min(leftSize, rightSize);
    }
}
