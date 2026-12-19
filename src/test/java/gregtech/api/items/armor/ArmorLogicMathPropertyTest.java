package gregtech.api.items.armor;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.DoubleRange;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArmorLogicMathPropertyTest {

    @Property
    void tieredCapacityIsMonotoneAndNeverNegative(@ForAll @IntRange(min = 1, max = 1_000_000) int base,
                                                  @ForAll @IntRange(min = 0, max = 20) int tier,
                                                  @ForAll @IntRange(min = 0, max = 20) int minTier) {
        long cap = ArmorLogicMath.tieredCapacity(base, tier, minTier);
        long higher = ArmorLogicMath.tieredCapacity(base, tier + 1, minTier);
        assertTrue(cap >= base);
        assertTrue(higher >= cap);
    }

    @Property
    void durabilityAfterDamageAndDisplayStayInBounds(@ForAll int current, @ForAll int delta,
                                                     @ForAll @IntRange(min = -5, max = 5000) int max) {
        int next = ArmorLogicMath.durabilityAfterDamage(current, delta, max);
        int upper = Math.max(0, max);
        assertTrue(next >= 0 && next <= upper);
        double displayed = ArmorLogicMath.durabilityForDisplay(current, max);
        assertTrue(!Double.isNaN(displayed) && displayed >= 0.0D && displayed <= 1.0D);
    }

    @Property
    void oxygenAndGasMaskAlwaysClampWithinRange(@ForAll double current, @ForAll double delta,
                                                @ForAll @DoubleRange(min = -10.0D, max = 5000.0D) double max) {
        double oxy = ArmorLogicMath.oxygenAfterDelta(current, delta, max);
        double oxyUpper = Math.max(0.0D, max);
        assertTrue(!Double.isNaN(oxy) && oxy >= 0.0D && oxy <= oxyUpper);
        double mask = ArmorLogicMath.simpleGasMaskDamageAfterDelta(current, delta);
        assertTrue(!Double.isNaN(mask) && mask >= 0.0D && mask <= 1.0D);
    }

    @Property
    void potionRemovalCostIsNonNegativeAndExact(@ForAll int baseCost, @ForAll int amplifier) {
        long cost = ArmorLogicMath.potionRemovalCost(baseCost, amplifier);
        assertTrue(cost >= 0L);
        if (baseCost <= 0 || amplifier < 0) {
            assertEquals(0L, cost);
        } else {
            assertEquals((long) baseCost * ((long) amplifier + 1L), cost);
        }
    }

    @Property
    void isPossibleToChargeNeverOverflows(@ForAll long charge, @ForAll long maxCharge,
                                         @ForAll long transferLimit, @ForAll boolean chargeable) {
        boolean result = ArmorLogicMath.isPossibleToCharge(charge, maxCharge, transferLimit, chargeable);
        if (!chargeable || maxCharge <= 0L || transferLimit <= 0L) {
            assertTrue(!result);
        } else {
            long effective = charge < 0L ? 0L : charge;
            assertEquals(effective < maxCharge && (maxCharge - effective) >= transferLimit, result);
        }
    }

    @Property
    void attemptedChargeAmountAndSprintEnergyNeverNegative(@ForAll long transferLimit, @ForAll int base,
                                                          @ForAll double mult) {
        long attempted = ArmorLogicMath.attemptedChargeAmount(transferLimit);
        assertTrue(attempted >= 0L);
        int sprint = ArmorLogicMath.jetpackSprintEnergy(base, mult);
        assertTrue(sprint >= 0);
    }

    @Property
    void timersNeverGoNegative(@ForAll int cooldown, @ForAll int burn, @ForAll int duration) {
        assertTrue(ArmorLogicMath.cooldownStep(cooldown) >= 0);
        assertTrue(ArmorLogicMath.burnTimerAfterTick(burn, duration) >= 0);
    }

    @Property
    void damageLimitNeverNegative(@ForAll long charge, @ForAll int energyPerUse,
                                  @ForAll int scale, @ForAll boolean hasContainer) {
        int limit = ArmorLogicMath.damageLimit(charge, energyPerUse, scale, hasContainer);
        assertTrue(limit >= 0);
        if (!hasContainer || charge <= 0L) {
            assertEquals(0, limit);
        }
    }

    @Property
    void waterBoostRequiresPowerWaterAndKey(@ForAll boolean canUse, @ForAll boolean inWater,
                                            @ForAll boolean sneak, @ForAll boolean jump) {
        assertEquals(canUse && inWater && (sneak || jump),
                ArmorLogicMath.shouldApplyWaterVerticalBoost(canUse, inWater, sneak, jump));
    }
}
