package gregtech.api.capability.impl;

import gregtech.api.GTValues;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

final class MultiblockRunSettings {

    private static final String OC_TIER = "UserOverclockTier";
    private static final String PARALLEL = "UserParallelLimit";
    private static final String SUB_TICK_OC = "SubTickOverclocking";

    int overclockTier = -1;
    int parallelLimit;
    boolean subTickOverclocking = true;

    int effectiveTier(int machineTier) {
        return overclockTier < 0 ? machineTier : Math.min(overclockTier, machineTier);
    }

    int limitOverclocks(int available, int recipeTier) {
        if (overclockTier < 0) return available;
        return Math.max(0, Math.min(available, overclockTier - Math.max(GTValues.LV, recipeTier)));
    }

    int limitParallel(int hardwareLimit) {
        return parallelLimit == 0 ? hardwareLimit : Math.min(hardwareLimit, parallelLimit);
    }

    static int totalParallel(int parallel, int threads, boolean crossRecipe) {
        return crossRecipe ? parallel : (int) Math.min(Integer.MAX_VALUE, (long) parallel * threads);
    }

    void write(NBTTagCompound tag) {
        if (overclockTier >= 0) tag.setInteger(OC_TIER, overclockTier);
        if (parallelLimit > 0) tag.setInteger(PARALLEL, parallelLimit);
        if (!subTickOverclocking) tag.setBoolean(SUB_TICK_OC, false);
    }

    void read(NBTTagCompound tag, boolean hatchControlled) {
        int tier = tag.hasKey(OC_TIER, Constants.NBT.TAG_INT) ? tag.getInteger(OC_TIER) : -1;
        overclockTier = tier >= 0 && tier <= GTValues.MAX_TRUE ? tier : -1;
        parallelLimit = hatchControlled ? 0 : Math.max(0, tag.getInteger(PARALLEL));
        subTickOverclocking = !tag.hasKey(SUB_TICK_OC, Constants.NBT.TAG_BYTE) || tag.getBoolean(SUB_TICK_OC);
    }

    void copyFrom(MultiblockRunSettings other, boolean hatchControlled) {
        overclockTier = other.overclockTier;
        parallelLimit = hatchControlled ? 0 : other.parallelLimit;
        subTickOverclocking = other.subTickOverclocking;
    }
}
