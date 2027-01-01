package gregtech.loaders.recipe.handlers;

final class OreRecipeHelper {

    static final int SMELT_INGOT = 0;
    static final int SMELT_GEM = 1;
    static final int SMELT_DUST = 2;

    static final int SIFTER_EXQUISITE = 0;
    static final int SIFTER_FLAWLESS = 1;
    static final int SIFTER_GEM = 2;
    static final int SIFTER_DUST = 3;
    static final int SIFTER_FLAWED = 4;
    static final int SIFTER_CHIPPED = 5;

    private OreRecipeHelper() {}

    static int oreOutputCount(int materialMultiplier, int oreTypeMultiplier, boolean macerator) {
        if (materialMultiplier <= 0 || oreTypeMultiplier <= 0) {
            return 0;
        }
        long product = (long) materialMultiplier * (long) oreTypeMultiplier;
        if (macerator) {
            product *= 2L;
        }
        return product > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) product;
    }

    static int saturatedMultiplyCount(int baseCount, int multiplier) {
        if (baseCount <= 0 || multiplier <= 0) {
            return 0;
        }
        long product = (long) baseCount * (long) multiplier;
        return product > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) product;
    }

    static int selectSmeltingForm(boolean hasIngot, boolean hasGem) {
        if (hasIngot) {
            return SMELT_INGOT;
        }
        if (hasGem) {
            return SMELT_GEM;
        }
        return SMELT_DUST;
    }

    static boolean usesNormalFurnace(boolean hasBlastProperty) {
        return !hasBlastProperty;
    }

    static boolean canSmeltOre(int smeltingForm, boolean usesNormalFurnace) {
        return usesNormalFurnace && smeltingForm != SMELT_DUST;
    }

    static int computeDirtyDustDuration(long mass) {
        if (mass <= 0L) {
            return 1;
        }
        if (mass > Integer.MAX_VALUE / 4L) {
            return Integer.MAX_VALUE;
        }
        return (int) (mass * 4L);
    }

    static boolean useSeparatorNuggetOutput(int lastBlastTemp, boolean lastHasIngot) {
        return lastBlastTemp == 0 && lastHasIngot;
    }

    static int separatorSecondaryCount(boolean useNugget) {
        return useNugget ? 2 : 1;
    }

    static int separatorSecondaryChance(boolean useNugget) {
        return useNugget ? 2000 : 500;
    }

    static int separatorSecondaryBoost(boolean useNugget) {
        return useNugget ? 600 : 150;
    }

    static int sifterChance(boolean highOutput, int slot) {
        if (slot == SIFTER_EXQUISITE) return highOutput ? 500 : 300;
        if (slot == SIFTER_FLAWLESS) return highOutput ? 1500 : 1000;
        if (slot == SIFTER_GEM) return highOutput ? 5000 : 3500;
        if (slot == SIFTER_DUST) return highOutput ? 2500 : 5000;
        if (slot == SIFTER_FLAWED) return highOutput ? 2000 : 2500;
        if (slot == SIFTER_CHIPPED) return highOutput ? 3000 : 3500;
        throw new IllegalArgumentException("Unknown sifter slot: " + slot);
    }

    static int sifterBoost(boolean highOutput, int slot) {
        if (slot == SIFTER_EXQUISITE) return highOutput ? 150 : 100;
        if (slot == SIFTER_FLAWLESS) return highOutput ? 200 : 150;
        if (slot == SIFTER_GEM) return highOutput ? 1000 : 500;
        if (slot == SIFTER_DUST) return highOutput ? 500 : 750;
        if (slot == SIFTER_FLAWED) return highOutput ? 500 : 300;
        if (slot == SIFTER_CHIPPED) return highOutput ? 350 : 400;
        throw new IllegalArgumentException("Unknown sifter slot: " + slot);
    }
}
