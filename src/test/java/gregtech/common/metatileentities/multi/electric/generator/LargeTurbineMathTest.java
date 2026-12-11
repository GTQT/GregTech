package gregtech.common.metatileentities.multi.electric.generator;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LargeTurbineMathTest {

    @Property
    void rotorScalingAgreesWithBigInteger(@ForAll long base, @ForAll @IntRange(min = 1) int efficiency) {
        BigInteger expected = BigInteger.valueOf(Math.max(0, base))
                .multiply(BigInteger.valueOf(efficiency)).divide(BigInteger.valueOf(100))
                .min(BigInteger.valueOf(Long.MAX_VALUE));
        assertEquals(expected.longValueExact(), LargeTurbineWorkableHandler.scaleRotorPower(base, efficiency));
    }

    @Test
    void excessEnergyAtOrAboveMaxVoltageAllowsRecipeWithoutDrainingFuel() {
        AtomicInteger fuelProbeCount = new AtomicInteger();
        assertTrue(LargeTurbineWorkableHandler.canDoRecipeWithParallel(
                2048, 40, 29.4, 11_468, 11_468, () -> {
                    fuelProbeCount.incrementAndGet();
                    return 0;
                }, 1));
        assertTrue(LargeTurbineWorkableHandler.canDoRecipeWithParallel(
                2048, 40, 29.4, 11_468, 25_000, () -> {
                    fuelProbeCount.incrementAndGet();
                    return 0;
                }, 1));
        assertEquals(0, fuelProbeCount.get());
        assertFalse(LargeTurbineWorkableHandler.canDoRecipeWithParallel(2048, 40, 1.0, 0, 5_000, () -> 10_000, 1));
        assertFalse(LargeTurbineWorkableHandler.canDoRecipeWithParallel(2048, 40, 1.0, 8192, 0, () -> 3, 1));
        assertTrue(LargeTurbineWorkableHandler.canDoRecipeWithParallel(2048, 40, 1.0, 8192, 0, () -> 4, 1));
    }

    @Test
    void redeemingExcessAcrossDifferentDurationFuelsNeverExceedsStoredEnergy() {
        long turbineMaxVoltage = 3_072;
        int parallel = LargeTurbineWorkableHandler.parallelForCycle(2048, 40, 2.0, turbineMaxVoltage, 0);
        assertEquals(1, parallel);
        long stored = LargeTurbineWorkableHandler.accumulateExcessEnergy(0, 2048, 40, 2.0, parallel, turbineMaxVoltage);
        assertEquals(40_960L, stored);

        int americiumTicks = LargeTurbineWorkableHandler.redemptionTicks(320, turbineMaxVoltage, stored);
        assertEquals(13, americiumTicks);
        long redeemed = (long) americiumTicks * turbineMaxVoltage;
        assertTrue(redeemed <= stored);
        assertEquals(1_024L, stored - redeemed);
        assertEquals(0, LargeTurbineWorkableHandler.redemptionTicks(320, turbineMaxVoltage, stored - redeemed));
    }

    @Test
    void turbinePowerAndFuelRequirementsStayBoundedForHighTiers() {
        assertEquals(0, LargeTurbineWorkableHandler.scaleRotorPower(Long.MAX_VALUE, 0));
        assertEquals(Long.MAX_VALUE, LargeTurbineWorkableHandler.scaleRotorPower(Long.MAX_VALUE, 101));
        assertEquals(20, LargeTurbineWorkableHandler.productionAtSpeed(80, 50, 100));
        assertEquals(80, LargeTurbineWorkableHandler.productionAtSpeed(80, 101, 100));
        assertEquals(0, LargeTurbineWorkableHandler.productionAtSpeed(80, -5, 100));
        assertEquals(0, LargeTurbineWorkableHandler.parallelToReachVoltage(10, Double.NaN, 100, 25));
        assertEquals(15, LargeTurbineWorkableHandler.parallelToReachVoltage(10, 0.5, 100, 25));
        assertFalse(LargeTurbineWorkableHandler.hasFuel(Integer.MAX_VALUE, 1000, Integer.MAX_VALUE));
        assertTrue(LargeTurbineWorkableHandler.hasFuel(3000, 1000, 3));
    }
}
