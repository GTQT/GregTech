package gregtech.loaders.recipe.chemistry;

final class FoodMethaneHelper {

    static final double METHANE_PER_HEAL_UNIT = 9.0D;

    private FoodMethaneHelper() {}

    static int computeMethaneAmount(int healAmount, float saturationModifier) {
        if (healAmount <= 0 || !Float.isFinite(saturationModifier)) {
            return 0;
        }
        double factor = 1.0D + (double) saturationModifier;
        if (factor <= 0.0D) {
            return 0;
        }
        double raw = METHANE_PER_HEAL_UNIT * (double) healAmount * factor;
        long rounded = Math.round(raw);
        return rounded > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) rounded;
    }
}
