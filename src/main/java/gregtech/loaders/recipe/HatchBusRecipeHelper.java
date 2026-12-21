package gregtech.loaders.recipe;

import gregtech.api.GTValues;

final class HatchBusRecipeHelper {

    private HatchBusRecipeHelper() {}

    static int getFluidAmount(int offsetTier) {
        if (offsetTier < 0) {
            throw new IllegalArgumentException("offsetTier must be non-negative: " + offsetTier);
        }
        if (offsetTier == 0) return 4;
        if (offsetTier == 1) return 9;
        if (offsetTier == 2) return 18;
        if (offsetTier == 3) return 36;
        if (offsetTier == 4) return 72;
        if (offsetTier == 5) return 144;
        if (offsetTier == 6) return 288;
        if (offsetTier == 7) return 432;
        if (offsetTier == 8) return 576;
        return 720;
    }

    static int getGlueAmount(int tier) {
        validateTier(tier);
        if (tier == GTValues.ULV) return 250;
        if (tier == GTValues.LV) return 500;
        return -1;
    }

    static int getPolyethyleneAmount(int tier) {
        validateTier(tier);
        return tier <= GTValues.HV ? getFluidAmount(tier + 4) : -1;
    }

    static int getPtfeAmount(int tier) {
        validateTier(tier);
        return tier <= GTValues.LuV ? getFluidAmount(tier + 3) : -1;
    }

    static int getPbiAmount(int tier) {
        return getFluidAmount(tier);
    }

    static int getPbiVoltageTier(int tier) {
        validateTier(tier);
        return Math.min(GTValues.UV, tier);
    }

    private static void validateTier(int tier) {
        if (tier < 0) {
            throw new IllegalArgumentException("tier must be non-negative: " + tier);
        }
    }
}
