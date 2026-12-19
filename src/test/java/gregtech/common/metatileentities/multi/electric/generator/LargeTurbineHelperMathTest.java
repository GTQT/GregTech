package gregtech.common.metatileentities.multi.electric.generator;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LargeTurbineHelperMathTest {

    @Test
    void consumeRedemptionExcess_guardsOverflowAndNonPositiveInputs() {
        assertEquals(0L, LargeTurbineMath.consumeRedemptionExcess(-5L, 10, 100L));
        assertEquals(50L, LargeTurbineMath.consumeRedemptionExcess(50L, 0, 100L));
        assertEquals(50L, LargeTurbineMath.consumeRedemptionExcess(50L, 10, 0L));
        assertEquals(700L, LargeTurbineMath.consumeRedemptionExcess(1000L, 3, 100L));
        assertEquals(0L, LargeTurbineMath.consumeRedemptionExcess(300L, 3, 100L));
        assertEquals(0L, LargeTurbineMath.consumeRedemptionExcess(299L, 3, 100L));
        assertEquals(0L, LargeTurbineMath.consumeRedemptionExcess(Long.MAX_VALUE, 10, Long.MAX_VALUE / 2L));
    }

    @Test
    void scaleRotorPowerAndSpeed_coverZeroNegativeAndBoundaryCases() {
        assertEquals(0L, LargeTurbineMath.scaleRotorPower(0L, 100));
        assertEquals(0L, LargeTurbineMath.scaleRotorPower(100L, 0));
        assertEquals(150L, LargeTurbineMath.scaleRotorPower(100L, 150));
        assertEquals(151L, LargeTurbineMath.scaleRotorPower(101L, 150));
        assertEquals(Long.MAX_VALUE, LargeTurbineMath.scaleRotorPower(Long.MAX_VALUE, 200));

        assertEquals(100L, LargeTurbineMath.productionAtSpeed(100L, 50, 0));
        assertEquals(100L, LargeTurbineMath.productionAtSpeed(100L, 100, 100));
        assertEquals(100L, LargeTurbineMath.productionAtSpeed(100L, 150, 100));
        assertEquals(25L, LargeTurbineMath.productionAtSpeed(100L, 50, 100));
        assertEquals(0L, LargeTurbineMath.productionAtSpeed(100L, -10, 100));
    }

    @Test
    void parallelCalculations_guardInvalidInputsAndExactCeil() {
        assertEquals(0, LargeTurbineMath.parallelToReachVoltage(0L, 1.0, 100L, 0L));
        assertEquals(0, LargeTurbineMath.parallelToReachVoltage(10L, 0.0, 100L, 0L));
        assertEquals(0, LargeTurbineMath.parallelToReachVoltage(10L, Double.POSITIVE_INFINITY, 100L, 0L));
        assertEquals(0, LargeTurbineMath.parallelToReachVoltage(10L, 1.0, 100L, 100L));
        assertEquals(3, LargeTurbineMath.parallelToReachVoltage(-20L, 1.0, 100L, 50L));

        assertEquals(0, LargeTurbineMath.parallelForCycle(0L, 10, 1.0, 100L, 0L));
        assertEquals(0, LargeTurbineMath.parallelForCycle(10L, 10, 0.0, 100L, 0L));
        assertEquals(0, LargeTurbineMath.parallelForCycle(10L, 10, Double.NaN, 100L, 0L));
        assertEquals(0, LargeTurbineMath.parallelForCycle(10L, 10, 1.0, 0L, 0L));
        assertEquals(0, LargeTurbineMath.parallelForCycle(10L, 0, 1.0, 100L, 100L));
        assertEquals(2, LargeTurbineMath.parallelForCycle(30L, 0, 1.0, 100L, 50L));
    }

    @Test
    void redemptionAccumulationAndFuel_coverBoundariesAndLazyProbe() {
        assertEquals(0, LargeTurbineMath.redemptionTicks(10, 0L, 100L));
        assertEquals(0, LargeTurbineMath.redemptionTicks(10, 100L, 99L));
        assertEquals(1, LargeTurbineMath.redemptionTicks(0, 100L, 500L));
        assertEquals(5, LargeTurbineMath.redemptionTicks(10, 100L, 500L));
        assertEquals(10, LargeTurbineMath.redemptionTicks(10, 100L, 5000L));

        assertEquals(100L, LargeTurbineMath.accumulateExcessEnergy(50L, -100L, 0, 1.5, 1, 100L));
        assertEquals(0L, LargeTurbineMath.accumulateExcessEnergy(0L, 10L, 1, 1.0, 1, 100L));
        assertFalse(LargeTurbineMath.hasFuel(100, 0, 1));
        assertFalse(LargeTurbineMath.hasFuel(100, 10, 0));
        assertTrue(LargeTurbineMath.hasFuel(100, 10, 10));
        assertFalse(LargeTurbineMath.hasFuel(99, 10, 10));

        AtomicInteger probes = new AtomicInteger();
        assertTrue(LargeTurbineMath.canDoRecipeWithParallel(10L, 10, 1.0, 100L, 100L, probes::incrementAndGet, 1));
        assertEquals(0, probes.get());
        assertFalse(LargeTurbineMath.canDoRecipeWithParallel(10L, 10, 1.0, 100L, 0L, () -> 9, 1));
        assertTrue(LargeTurbineMath.canDoRecipeWithParallel(10L, 10, 1.0, 100L, 0L, () -> 10, 1));
    }

    @Property
    void consumeRedemptionExcess_neverExceedsInitialOrDropsNegative(
            @ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long excess,
            @ForAll @IntRange(min = 1, max = 10000) int duration,
            @ForAll @LongRange(min = 1L, max = Long.MAX_VALUE) long voltage) {
        long next = LargeTurbineMath.consumeRedemptionExcess(excess, duration, voltage);
        assertTrue(next >= 0L);
        assertTrue(next <= excess);
    }
}
