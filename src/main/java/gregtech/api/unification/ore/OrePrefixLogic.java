package gregtech.api.unification.ore;

import gregtech.api.unification.material.Material;

import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

final class OrePrefixLogic {

    static final long ENABLE_UNIFICATION = 1L;
    static final long SELF_REFERENCING = 1L << 1;

    private OrePrefixLogic() {}

    static boolean isUnificationEnabled(long flags) {
        return (flags & ENABLE_UNIFICATION) != 0L;
    }

    static boolean isSelfReferencing(long flags) {
        return (flags & SELF_REFERENCING) != 0L;
    }

    static float computeHotIngotDamage(boolean hasBlast, int blastTemperature, float baseDamage) {
        float blastBonus = hasBlast ? Math.max(0f, (blastTemperature - 1750) / 1000.0f) : 0f;
        return baseDamage + blastBonus;
    }

    static float clampHazardDamage(@Nullable Float damage) {
        if (damage == null || !Float.isFinite(damage)) {
            return 0f;
        }
        return Math.max(0f, damage);
    }

    static long computeMaterialAmount(long baseAmount, boolean modified, float factor, long unitM) {
        return modified ? (long) (unitM * factor) : baseAmount;
    }

    static boolean shouldGenerateItem(boolean selfReferencing, boolean ignored,
                                      @Nullable Predicate<Material> condition, Material material) {
        return !selfReferencing && !ignored && (condition == null || condition.test(material));
    }
}
