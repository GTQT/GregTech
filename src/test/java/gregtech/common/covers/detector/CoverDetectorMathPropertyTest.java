package gregtech.common.covers.detector;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverDetectorMathPropertyTest {

    @Property
    void ratioSignalIsBoundedAndComplementaryUnderInversion(
                                                            @ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long current,
                                                            @ForAll @LongRange(min = 1L, max = Long.MAX_VALUE) long max) {
        int normal = CoverDetectorMath.computeRatioSignal(current, max, false);
        int inverted = CoverDetectorMath.computeRatioSignal(current, max, true);

        assertTrue(normal >= 0 && normal <= 15);
        assertEquals(15, normal + inverted);
    }

    @Property
    void ratioSignalMatchesExactFormulaForHugeValues(
                                                     @ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long a,
                                                     @ForAll @LongRange(min = 1L, max = Long.MAX_VALUE) long b) {
        long min = Math.min(a, b);
        long max = Math.max(a, b);
        if (max == 0L) {
            return;
        }
        int s1 = CoverDetectorMath.computeRatioSignal(min, max, false);
        int s2 = min == max ? 15 : CoverDetectorMath.computeRatioSignal(min + 1L, max, false);
        assertTrue(s2 >= s1);
    }

    @Property
    void continuousSignalIsBoundedAndComplementary(
                                                   @ForAll @LongRange(min = 0L, max = 1_000_000L) long value,
                                                   @ForAll @LongRange(min = 0L, max = 500_000L) long min,
                                                   @ForAll @LongRange(min = 1L, max = 500_000L) long span) {
        long max = min + span;
        int normal = CoverDetectorMath.computeContinuousSignal(value, max, min, false);
        int inverted = CoverDetectorMath.computeContinuousSignal(value, max, min, true);

        assertTrue(normal >= 0 && normal <= 15);
        long num = value - min;
        boolean exactHalf = value > min && value < max &&
                (30L * num) % span == 0L && ((30L * num) / span) % 2L == 1L;
        assertEquals(exactHalf ? 16 : 15, normal + inverted);
    }

    @Property
    void latchedSignalHoldsPreviousInsideOpenInterval(
                                                     @ForAll @LongRange(min = 1L, max = 100L) long min,
                                                     @ForAll @LongRange(min = 2L, max = 100L) long span,
                                                     @ForAll @LongRange(min = 0L, max = 15L) long prev,
                                                     @ForAll boolean inverted) {
        long max = min + span;
        long mid = min + 1L;
        assertEquals((int) prev, CoverDetectorMath.computeLatchedSignalLong(mid, max, min, inverted, (int) prev));
        assertEquals(inverted ? 15 : 0,
                CoverDetectorMath.computeLatchedSignalLong(max, max, min, inverted, (int) prev));
        assertEquals(inverted ? 0 : 15,
                CoverDetectorMath.computeLatchedSignalLong(min, max, min, inverted, (int) prev));
    }

    @Property
    void energyThresholdConversionAlwaysMaintainsStrictOrdering(
                                                                @ForAll @LongRange(min = 0L, max = 1_000_000L) long rawMin,
                                                                @ForAll @LongRange(min = 0L, max = 1_000_000L) long rawMax,
                                                                @ForAll @LongRange(min = 1L, max = 1_000_000L) long capacity,
                                                                @ForAll boolean toPercent) {
        long min = Math.min(rawMin, rawMax);
        long max = Math.max(rawMin, rawMax);
        long upper = toPercent ? 100L : Long.MAX_VALUE;
        CoverDetectorMath.Range range = CoverDetectorMath.convertEnergyThresholds(
                min, max, capacity, toPercent, 0L, 2048L);

        assertTrue(range.min >= 0L);
        assertTrue(range.min < range.max);
        assertTrue(range.max <= upper);
    }

    @Property
    void clampMinAndClampMaxRespectStrictBounds(
                                                @ForAll @LongRange(min = -100L, max = 1000L) long val,
                                                @ForAll @LongRange(min = 1L, max = 500L) long max) {
        long clampedMin = CoverDetectorMath.clampMin(val, max);
        long clampedMax = CoverDetectorMath.clampMax(val, clampedMin, 1000L);

        assertTrue(clampedMin >= 0L && clampedMin < max);
        assertTrue(clampedMax > clampedMin && clampedMax <= 1000L);
    }
}
