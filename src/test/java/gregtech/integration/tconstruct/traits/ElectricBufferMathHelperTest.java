package gregtech.integration.tconstruct.traits;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectricBufferMathHelperTest {

    @Test
    void tierAndChargeValidationClampsAndRejectsIllegalValues() {
        assertEquals(0, ElectricBufferMathHelper.clampTier(-3, 15));
        assertEquals(2, ElectricBufferMathHelper.clampTier(2, 15));
        assertEquals(14, ElectricBufferMathHelper.clampTier(99, 15));
        assertThrows(IllegalArgumentException.class, () -> ElectricBufferMathHelper.clampTier(0, 0));

        assertEquals(0, ElectricBufferMathHelper.validateTier(0, 15));
        assertEquals(14, ElectricBufferMathHelper.validateTier(14, 15));
        assertThrows(IllegalArgumentException.class, () -> ElectricBufferMathHelper.validateTier(-1, 15));
        IllegalArgumentException high = assertThrows(IllegalArgumentException.class,
                () -> ElectricBufferMathHelper.validateTier(15, 15));
        assertTrue(high.getMessage().contains("14"));
        assertThrows(IllegalArgumentException.class, () -> ElectricBufferMathHelper.validateTier(0, 0));

        assertEquals(0L, ElectricBufferMathHelper.validateMaxCharge(0L));
        assertThrows(IllegalArgumentException.class, () -> ElectricBufferMathHelper.validateMaxCharge(-1L));

        assertEquals(100_000L, ElectricBufferMathHelper.effectiveMaxCharge(false, 500L, 100_000L));
        assertEquals(500L, ElectricBufferMathHelper.effectiveMaxCharge(true, 500L, 100_000L));
        assertEquals(0L, ElectricBufferMathHelper.effectiveMaxCharge(true, -50L, 100_000L));

        assertEquals(1000L, ElectricBufferMathHelper.effectiveCharge(true, 10L, 1000L));
        assertEquals(0L, ElectricBufferMathHelper.effectiveCharge(false, -10L, 1000L));
        assertEquals(1000L, ElectricBufferMathHelper.effectiveCharge(false, 5000L, 1000L));
        assertEquals(400L, ElectricBufferMathHelper.effectiveCharge(false, 400L, 1000L));
    }

    @Test
    void calcChargeAndDischargeEnforceCountTierExternalAndTransferLimits() {
        assertEquals(0L, ElectricBufferMathHelper.calcChargeAmount(2, 3, 2, 100, 0, 1000, 32, false));
        assertEquals(0L, ElectricBufferMathHelper.calcChargeAmount(1, 1, 2, 100, 0, 1000, 32, false));
        assertEquals(0L, ElectricBufferMathHelper.calcChargeAmount(1, 2, 2, 0, 0, 1000, 32, false));
        assertEquals(32L, ElectricBufferMathHelper.calcChargeAmount(1, 2, 2, 100, 0, 1000, 32, false));
        assertEquals(100L, ElectricBufferMathHelper.calcChargeAmount(1, 2, 2, 100, 0, 1000, 32, true));
        assertEquals(20L, ElectricBufferMathHelper.calcChargeAmount(1, 2, 2, 100, 980, 1000, 32, true));

        assertEquals(0L, ElectricBufferMathHelper.calcDischargeAmount(2, false, false, 2, 2, 100, 500, 32, true));
        assertEquals(0L, ElectricBufferMathHelper.calcDischargeAmount(1, true, false, 2, 2, 100, 500, 32, true));
        assertEquals(100L, ElectricBufferMathHelper.calcDischargeAmount(1, true, true, 2, 2, 100, 500, 32, true));
        assertEquals(0L, ElectricBufferMathHelper.calcDischargeAmount(1, false, false, 1, 2, 100, 500, 32, true));
        assertEquals(0L, ElectricBufferMathHelper.calcDischargeAmount(1, false, false, 2, 2, 0, 500, 32, true));
        assertEquals(32L, ElectricBufferMathHelper.calcDischargeAmount(1, false, false, 2, 2, 100, 500, 32, false));
        assertEquals(50L, ElectricBufferMathHelper.calcDischargeAmount(1, false, false, 2, 2, 100, 50, 100, true));
    }

    @Test
    void damageEnergyCostAndPreventionPredicateRejectPartialDischarge() {
        assertEquals(0L, ElectricBufferMathHelper.calcDamageEnergyCost(0, 300.0));
        assertEquals(0L, ElectricBufferMathHelper.calcDamageEnergyCost(-2, 300.0));
        assertEquals(0L, ElectricBufferMathHelper.calcDamageEnergyCost(2, 0.0));
        assertEquals(0L, ElectricBufferMathHelper.calcDamageEnergyCost(2, Double.NaN));
        assertEquals(600L, ElectricBufferMathHelper.calcDamageEnergyCost(2, 300.0));

        assertFalse(ElectricBufferMathHelper.shouldPreventDamage(0L, 0L));
        assertFalse(ElectricBufferMathHelper.shouldPreventDamage(299L, 300L));
        assertTrue(ElectricBufferMathHelper.shouldPreventDamage(300L, 300L));
        assertTrue(ElectricBufferMathHelper.shouldPreventDamage(600L, 300L));
    }

    @Property
    void chargeAndDischargeNeverExceedCapacityOrStoredEnergy(
                                                             @ForAll @LongRange(min = 0, max = 100_000) long maxCharge,
                                                             @ForAll @LongRange(min = 0, max = 100_000) long rawCharge,
                                                             @ForAll @LongRange(min = 0, max = 100_000) long request,
                                                             @ForAll boolean ignoreLimit) {
        long stored = ElectricBufferMathHelper.effectiveCharge(false, rawCharge, maxCharge);
        long charged = ElectricBufferMathHelper.calcChargeAmount(
                1, 2, 2, request, stored, maxCharge, 128L, ignoreLimit);
        long discharged = ElectricBufferMathHelper.calcDischargeAmount(
                1, false, false, 2, 2, request, stored, 128L, ignoreLimit);

        assertTrue(charged >= 0L && stored + charged <= maxCharge);
        assertTrue(discharged >= 0L && discharged <= stored);
    }
}
