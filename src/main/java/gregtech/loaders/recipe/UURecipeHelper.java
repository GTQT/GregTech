package gregtech.loaders.recipe;

import org.jetbrains.annotations.Nullable;

final class UURecipeHelper {

    static final int MAX_UU_COMPONENTS = 15;
    static final int DURATION_PER_MASS = 100;

    private UURecipeHelper() {}

    static boolean shouldGenerateUuRecipe(boolean newlyRegistered, boolean disableReplicate, int componentCount) {
        return newlyRegistered && !disableReplicate && componentCount > 0 && componentCount <= MAX_UU_COMPONENTS;
    }

    private static int accumulateComponentMass(int currentMass, long componentAmount, long componentMass) {
        if (componentAmount <= 0L || componentMass <= 0L) {
            return currentMass;
        }
        if (componentAmount > Integer.MAX_VALUE / componentMass) {
            return Integer.MAX_VALUE;
        }
        long addition = componentAmount * componentMass;
        long sum = (long) currentMass + addition;
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    static int computeTotalMass(@Nullable long[] amounts, @Nullable long[] masses) {
        if (amounts == null || masses == null || amounts.length != masses.length) {
            return 0;
        }
        int total = 0;
        for (int i = 0; i < amounts.length; i++) {
            total = accumulateComponentMass(total, amounts[i], masses[i]);
        }
        return total;
    }

    static int computeUuDuration(int mass) {
        if (mass <= 0) {
            return 0;
        }
        if (mass > Integer.MAX_VALUE / DURATION_PER_MASS) {
            return Integer.MAX_VALUE;
        }
        return mass * DURATION_PER_MASS;
    }
}
