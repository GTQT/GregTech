package gregtech.integration.tconstruct;

import org.jetbrains.annotations.NotNull;

public final class TiCFormulaHelper {

    private TiCFormulaHelper() {}

    public static int calcCastingCooldown(int fluidTemperature, int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Casting fluid amount must be non-negative: " + amount);
        }
        long deltaTemp = Math.max(0L, (long) fluidTemperature - 300L);
        long cooldown = 120L + (deltaTemp * (long) amount) / 1200L;
        return (int) Math.min(Integer.MAX_VALUE, cooldown);
    }

    public static int meltingTemperatureFromBlastTemp(int blastTemp) {
        if (blastTemp >= 5000) return 1200;
        if (blastTemp >= 2500) return 900;
        if (blastTemp >= 1000) return 600;
        return 300;
    }

    public static int machineTierFromBlastTemp(int blastTemp) {
        if (blastTemp >= 5000) return 3;
        if (blastTemp >= 2500) return 2;
        if (blastTemp >= 1000) return 1;
        return 0;
    }

    public static float compensateOffhandBreakSpeed(float baseSpeed, boolean canVanillaHarvest) {
        if (canVanillaHarvest) {
            return baseSpeed;
        }
        return baseSpeed * (100.0f / 30.0f);
    }

    @NotNull
    public static String castPartTypeTag(@NotNull String castType) {
        return "tconstruct:" + castType;
    }

    public static int extraHarvestLevelColorIndex(int level, int paletteSize) {
        if (paletteSize <= 0) {
            throw new IllegalArgumentException("Palette size must be positive: " + paletteSize);
        }
        return Math.max(0, Math.min(level - 5, paletteSize - 1));
    }

    public static int elasticBowstringTraitTier(float stringModifier) {
        if (stringModifier >= 1.1f) return 2;
        if (stringModifier >= 1.05f) return 1;
        return 0;
    }

    public static boolean shouldAddElasticFletchingHeavy(float fletchingModifier) {
        return fletchingModifier >= 1.05f;
    }
}
