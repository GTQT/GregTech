package gregtech.api.util;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.MobEffects;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HazardMathAndModelsTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void hazardMathCoversPipeDamageResistanceAndRadiationTiers() {
        assertEquals(2, HazardMath.computeHeatPipeDamage(400, 1.0f, 0));
        assertEquals(1, HazardMath.computeHeatPipeDamage(400, 1.0f, 1));
        assertEquals(2, HazardMath.computeFrostPipeDamage(223, 1.0f, 0));
        assertEquals(1, HazardMath.computeFrostPipeDamage(223, 1.0f, 1));
        assertEquals(1, HazardMath.computeArmorDurabilityDamage(0.2f));
        assertEquals(5, HazardMath.computeArmorDurabilityDamage(5.9f));
        assertEquals(0f, HazardMath.computeResistedHazardDamage(0f, 0.5f));
        assertEquals(2.5f, HazardMath.computeResistedHazardDamage(5f, 0.5f));
        assertEquals(250, HazardMath.computePoisonDurationTicks(2.5f));
        assertFalse(HazardMath.isRadiationDebuffEligible(0.49f, 1.0f));
        assertFalse(HazardMath.isRadiationDebuffEligible(1.0f, 0.01f));
        assertTrue(HazardMath.isRadiationDebuffEligible(0.5f, 0.02f));
        assertEquals(1, HazardMath.getRadiationTier(0.9f));
        assertEquals(2, HazardMath.getRadiationTier(1.0f));
        assertEquals(3, HazardMath.getRadiationTier(3.0f));
        assertEquals(4, HazardMath.getRadiationTier(5.0f));
        assertEquals(800, HazardMath.getRadiationDurationTicks(2));
        assertEquals(0, HazardMath.getRadiationAmplifier(2));
        assertEquals(1, HazardMath.getRadiationAmplifier(3));
        assertEquals(2, HazardMath.getRadiationAmplifier(4));
    }

    @Test
    void dimensionHazardAndRandomPotionEffectRejectNullAndCompareFields() {
        assertThrows(NullPointerException.class, () -> new DimensionHazard(null, 1.0f));
        DimensionHazard dh = new DimensionHazard(Hazard.HEAT, 2.5f);
        assertEquals(Hazard.HEAT, dh.hazard());
        assertEquals(2.5f, dh.baseDamage());
        assertEquals(dh, dh);
        assertEquals(dh, new DimensionHazard(Hazard.HEAT, 2.5f));
        assertEquals(31 * Hazard.HEAT.hashCode() + Float.hashCode(2.5f), dh.hashCode());
        assertEquals(dh.hashCode(), new DimensionHazard(Hazard.HEAT, 2.5f).hashCode());
        assertNotEquals(dh, new DimensionHazard(Hazard.FROST, 2.5f));
        assertNotEquals(dh, new DimensionHazard(Hazard.HEAT, 3.0f));
        assertNotEquals(dh, "other");
        assertTrue(dh.toString().contains("HEAT"));
        RandomPotionEffect rpe = new RandomPotionEffect(MobEffects.POISON, 100, 1, 50);
        assertEquals(rpe, rpe);
        assertEquals(rpe, new RandomPotionEffect(MobEffects.POISON, 100, 1, 50));
        assertEquals(31 * rpe.effect.hashCode() + 50, rpe.hashCode());
        assertEquals(rpe.hashCode(), new RandomPotionEffect(MobEffects.POISON, 100, 1, 50).hashCode());
        assertNotEquals(rpe, new RandomPotionEffect(MobEffects.POISON, 100, 1, 60));
        assertNotEquals(rpe, new RandomPotionEffect(MobEffects.SLOWNESS, 100, 1, 50));
        assertNotEquals(rpe, null);
        assertNotEquals(rpe, "other");
    }

    @Property
    void radiationTierIsMonotonicAndDurationScales(@ForAll @FloatRange(min = 0f, max = 20f) float r1,
                                                   @ForAll @FloatRange(min = 0f, max = 20f) float delta) {
        int t1 = HazardMath.getRadiationTier(r1);
        int t2 = HazardMath.getRadiationTier(r1 + delta);
        assertTrue(t1 >= 1 && t1 <= 4);
        assertTrue(t2 >= t1);
        assertTrue(HazardMath.getRadiationDurationTicks(t2) >= HazardMath.getRadiationDurationTicks(t1));
        assertTrue(HazardMath.getRadiationAmplifier(t2) >= HazardMath.getRadiationAmplifier(t1));
    }

    @Property
    void dimensionHazardEqualsAndHashCodeAgree(@ForAll Hazard h, @ForAll @IntRange(min = 0, max = 100) int dmg) {
        DimensionHazard a = new DimensionHazard(h, dmg);
        DimensionHazard b = new DimensionHazard(h, dmg);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }
}
