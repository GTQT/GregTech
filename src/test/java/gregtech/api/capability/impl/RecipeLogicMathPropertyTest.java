package gregtech.api.capability.impl;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.DoubleRange;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Scale;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeLogicMathPropertyTest {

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
    void saturatedNegateAndAbsMatchBigInteger(@ForAll long value) {
        BigInteger big = BigInteger.valueOf(value);
        assertEquals(clampBig(big.negate()), RecipeLogicMath.saturatedNegate(value));
        assertEquals(clampBig(big.abs()), RecipeLogicMath.saturatedAbs(value));
    }

    @Property
    void saturatedAddMatchesBigInteger(@ForAll long left, @ForAll long right) {
        BigInteger expected = BigInteger.valueOf(left).add(BigInteger.valueOf(right));
        assertEquals(clampBig(expected), RecipeLogicMath.saturatedAdd(left, right));
    }

    @Property
    void saturatedMulMatchesBigInteger(@ForAll long left, @ForAll long right) {
        BigInteger expected = BigInteger.valueOf(left).multiply(BigInteger.valueOf(right));
        assertEquals(clampBig(expected), RecipeLogicMath.saturatedMul(left, right));
    }

    @Property
    void canApplyEnergyDeltaMatchesBigInteger(@ForAll long stored, @ForAll long capacity, @ForAll long delta) {
        BigInteger after = BigInteger.valueOf(stored).add(BigInteger.valueOf(delta));
        boolean expected = stored >= 0L && capacity >= 0L && after.signum() >= 0 &&
                after.compareTo(BigInteger.valueOf(capacity)) <= 0;
        assertEquals(expected, RecipeLogicMath.canApplyEnergyDelta(stored, capacity, delta));
    }

    @Property
    void hasEnoughPowerMatchesBigInteger(@ForAll long stored, @ForAll long capacity,
                                         @ForAll long eut, @ForAll boolean consumes) {
        boolean expected;
        if (eut >= 0L && consumes) {
            expected = stored >= eut;
        } else {
            BigInteger gain = BigInteger.valueOf(eut).abs();
            BigInteger after = BigInteger.valueOf(stored).add(gain);
            expected = eut != Long.MIN_VALUE && capacity >= 0L &&
                    after.compareTo(BigInteger.valueOf(capacity)) <= 0;
        }
        assertEquals(expected, RecipeLogicMath.hasEnoughPower(stored, capacity, eut, consumes));
    }

    @Property
    void scaleDurationAlwaysReturnsAtLeastOne(@ForAll @IntRange(min = 1) int duration,
                                              @ForAll @DoubleRange(min = 1.0E-9D, max = 1.0E12D) @Scale(9) double speedBonus) {
        int scaled = RecipeLogicMath.scaleDuration(duration, speedBonus);
        assertTrue(scaled >= 1);
    }

    @Property
    void clampOverclockTierAlwaysStaysWithinOrderedBounds(@ForAll int tier,
                                                         @ForAll @IntRange(min = -10, max = 10) int min,
                                                         @ForAll @IntRange(min = 0, max = 20) int span) {
        int max = min + span;
        int clamped = RecipeLogicMath.clampOverclockTier(tier, min, max);
        assertTrue(clamped >= min && clamped <= max);
    }
}
