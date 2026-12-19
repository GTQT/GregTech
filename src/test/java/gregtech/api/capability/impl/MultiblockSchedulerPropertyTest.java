package gregtech.api.capability.impl;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockSchedulerPropertyTest {

    private static final BigInteger MIN_LONG = BigInteger.valueOf(Long.MIN_VALUE);
    private static final BigInteger MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);

    private static long clampBig(BigInteger value) {
        if (value.compareTo(MIN_LONG) < 0) {
            return Long.MIN_VALUE;
        }
        if (value.compareTo(MAX_LONG) > 0) {
            return Long.MAX_VALUE;
        }
        return value.longValueExact();
    }

    @Property
    void saturatingMultiplyMatchesBigInteger(@ForAll long value, @ForAll int multiplier) {
        BigInteger expected = BigInteger.valueOf(value).multiply(BigInteger.valueOf(multiplier));
        assertEquals(clampBig(expected), MultiblockSchedulerMath.saturatingMultiply(value, multiplier));
    }

    @Property
    void totalPowerBudgetMatchesClampedBigInteger(@ForAll long voltage, @ForAll long amperage) {
        long actual = MultiblockSchedulerMath.totalPowerBudget(voltage, amperage);
        if (voltage <= 0L || amperage <= 0L) {
            assertEquals(0L, actual);
            return;
        }
        BigInteger expected = BigInteger.valueOf(voltage).multiply(BigInteger.valueOf(amperage));
        assertEquals(clampBig(expected), actual);
    }

    @Property
    void allocateInputParallelRespectsBudgetCapAndPower(@ForAll @IntRange(min = 0, max = 10_000) int maxBudget,
                                                        @ForAll @IntRange(min = 1, max = 10_000) int effectiveLimit,
                                                        @ForAll @IntRange(min = 0, max = 1_000) int perSlotCap,
                                                        @ForAll @LongRange(min = 0L, max = 1_000_000_000L) long power,
                                                        @ForAll @LongRange(min = 0L, max = 100_000L) long baseEUt,
                                                        @ForAll boolean multiplyPower) {
        int result = MultiblockSchedulerMath.allocateInputParallel(
                maxBudget, effectiveLimit, perSlotCap, power, baseEUt, multiplyPower);
        int bounded = Math.min(maxBudget, effectiveLimit);
        assertTrue(result >= 0 && result <= bounded);
        if (bounded == 0) {
            assertEquals(0, result);
        }
        if (perSlotCap > 0) {
            assertTrue(result <= perSlotCap);
        }
        if (multiplyPower && baseEUt > 0L) {
            assertTrue(result <= power / baseEUt);
        }
    }

    @Property
    void recomputeOverclockedEUtNeverExceedsBudgetPerSubTick(
            @ForAll @LongRange(min = 1L, max = Long.MAX_VALUE) long eut,
            @ForAll @IntRange(min = 1, max = 10_000) int oldParallel,
            @ForAll @IntRange(min = 1, max = 10_000) int newParallel,
            @ForAll @IntRange(min = 1, max = 1024) int subTick,
            @ForAll @LongRange(min = 1L, max = Long.MAX_VALUE) long budget) {
        long adjusted = MultiblockSchedulerMath.recomputeOverclockedEUt(eut, oldParallel, newParallel, subTick, budget);
        assertTrue(adjusted >= 0L);
        assertTrue(adjusted <= budget / subTick);
    }

    @Property
    void shrinkParallelNeverExceedsCurrentOrPowerFit(
            @ForAll @IntRange(min = 1, max = 10_000) int current,
            @ForAll @LongRange(min = 1L, max = 1_000_000L) long perParallel,
            @ForAll @LongRange(min = 0L, max = 1_000_000_000L) long budget) {
        int shrunk = MultiblockSchedulerMath.shrinkParallelForPowerBudget(current, perParallel, budget);
        assertTrue(shrunk >= 0 && shrunk <= current);
        assertTrue((long) shrunk * perParallel <= budget);
    }

    @Property
    void clampPostOverclockDurationAlwaysPositiveAndMonotone(@ForAll @IntRange(min = 1) int duration,
                                                             @ForAll @IntRange(min = 0, max = 6) int problems) {
        int adjusted = MultiblockSchedulerMath.clampPostOverclockDuration(duration, problems);
        assertTrue(adjusted >= duration);
        if (problems == 0) {
            assertEquals(duration, adjusted);
        }
    }
}
