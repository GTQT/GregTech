package gregtech.api.util;

/**
 * Pure damage, armor-wear, resistance, and radiation-tier math extracted from
 * {@link EntityDamageUtil}, {@link Hazard}, and {@link RadiationEffectUtil}.
 */
public final class HazardMath {

    private HazardMath() {}

    public static int computeHeatPipeDamage(int temp, float mult, int max) {
        int damage = (int) ((mult * (temp - 300)) / 50.0F);
        return max > 0 ? Math.min(max, damage) : damage;
    }

    public static int computeFrostPipeDamage(int temp, float mult, int max) {
        int damage = (int) ((mult * (273 - temp)) / 25.0F);
        return max > 0 ? Math.min(max, damage) : damage;
    }

    public static int computeArmorDurabilityDamage(float damage) {
        return Math.max(1, (int) damage);
    }

    public static float computeResistedHazardDamage(float intensity, float armorResistance) {
        if (intensity <= 0f) {
            return 0f;
        }
        return intensity * armorResistance;
    }

    public static int computePoisonDurationTicks(float resisted) {
        return (int) (resisted * 100);
    }

    public static boolean isRadiationDebuffEligible(float radiation, float armorResistance) {
        return radiation >= 0.5f && armorResistance > 0.01f;
    }

    public static int getRadiationTier(float radiation) {
        if (radiation >= 5.0f) return 4;
        if (radiation >= 3.0f) return 3;
        if (radiation >= 1.0f) return 2;
        return 1;
    }

    public static int getRadiationDurationTicks(int tier) {
        return tier * 20 * 20;
    }

    public static int getRadiationAmplifier(int tier) {
        return tier >= 4 ? 2 : tier >= 3 ? 1 : 0;
    }
}
