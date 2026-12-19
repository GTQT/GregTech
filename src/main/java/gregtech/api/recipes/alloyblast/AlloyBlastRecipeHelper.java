package gregtech.api.recipes.alloyblast;

final class AlloyBlastRecipeHelper {

    static final int COOLANT_NONE = 0;
    static final int COOLANT_NITROGEN = 1;
    static final int COOLANT_HELIUM = 2;
    static final int NITROGEN_MIN_TEMP = 2000;
    static final int HELIUM_MIN_TEMP = 5000;

    private AlloyBlastRecipeHelper() {}

    static int computeBaseDuration(int durationOverride, long mass, int blastTemp) {
        return durationOverride < 0 ? Math.max(1, (int) (mass * blastTemp / 100L)) : durationOverride;
    }

    static int computeBaseEUt(int eutOverride, int defaultEUt) {
        return eutOverride < 0 ? defaultEUt : eutOverride;
    }

    static int computeTotalDuration(int baseDuration, int outputAmount) {
        return baseDuration * outputAmount * 3 / 4;
    }

    static int computeGasDuration(int totalDuration, int tierDiff) {
        int baseGasDuration = (int) (totalDuration * 0.75);
        return Math.max(1, (int) (baseGasDuration * (1.0 - 0.1 * tierDiff)));
    }

    static int computeVacuumDuration(int override, long mass) {
        return override == -1 ? (int) mass * 3 : override;
    }

    static int computeVacuumEUt(int override, int defaultEUt) {
        return override == -1 ? defaultEUt : override;
    }

    static int computeFluidFreezerDuration(int vacuumDuration) {
        return vacuumDuration * 4 / 5;
    }

    static int selectFreezerCoolant(int blastTemp) {
        if (blastTemp >= HELIUM_MIN_TEMP) {
            return COOLANT_HELIUM;
        }
        if (blastTemp >= NITROGEN_MIN_TEMP) {
            return COOLANT_NITROGEN;
        }
        return COOLANT_NONE;
    }
}
