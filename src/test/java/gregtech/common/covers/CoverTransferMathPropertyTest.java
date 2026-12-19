package gregtech.common.covers;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverTransferMathPropertyTest {

    @Property
    void clampRateAlwaysStaysWithinNormalizedBounds(
            @ForAll long value,
            @ForAll int maxRate) {
        int clamped = CoverTransferMath.clampRate(value, maxRate);
        int expectedUpper = Math.max(1, maxRate);
        assertTrue(clamped >= 1);
        assertTrue(clamped <= expectedUpper);
        if (value >= 1L && value <= expectedUpper) {
            assertEquals((int) value, clamped);
        }
    }

    @Property
    void adjustRateIsBoundedAndMonotonicInDelta(
            @ForAll @IntRange(min = 1) int current,
            @ForAll int deltaA,
            @ForAll int deltaB,
            @ForAll @IntRange(min = 1) int maxRate) {
        int resA = CoverTransferMath.adjustRate(current, deltaA, maxRate);
        int resB = CoverTransferMath.adjustRate(current, deltaB, maxRate);
        assertTrue(resA >= 1 && resA <= maxRate);
        assertTrue(resB >= 1 && resB <= maxRate);
        if (deltaA <= deltaB) {
            assertTrue(resA <= resB);
        }
    }

    @Property
    void saturatingAddIntNeverDecreasesAndMatchesExactSumWhenInRange(
            @ForAll @IntRange(min = 0) int current,
            @ForAll int delta) {
        int sum = CoverTransferMath.saturatingAddInt(current, delta);
        assertTrue(sum >= current);
        if (delta <= 0) {
            assertEquals(current, sum);
        } else {
            long exact = (long) current + delta;
            assertEquals(exact >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) exact, sum);
        }
    }

    @Property
    void bucketRoundTripAndAlignmentPreserveWholeBuckets(
            @ForAll @IntRange(min = 1, max = 2_000_000) int buckets,
            @ForAll @IntRange(min = 1000) int maxRate) {
        int raw = CoverTransferMath.toRawPumpRateMb(buckets, true, maxRate);
        assertTrue(raw >= 1 && raw <= maxRate);
        if ((long) buckets * 1000L <= maxRate) {
            assertEquals(buckets * 1000, raw);
            assertEquals(buckets, CoverTransferMath.fromRawPumpRateMb(raw, true));
            assertEquals(raw, CoverTransferMath.alignPumpRateToBucketMb(raw, maxRate));
        }
        int aligned = CoverTransferMath.alignPumpRateToBucketMb(raw, maxRate);
        assertTrue(aligned == 1 || aligned % 1000 == 0);
        assertTrue(aligned <= raw);
    }

    @Property
    void computeOverflowToVoidConservesKeptAmount(
            @ForAll @IntRange(min = 0) int currentAmount,
            @ForAll int keepLimit) {
        int toVoid = CoverTransferMath.computeOverflowToVoid(currentAmount, keepLimit);
        int safeKeep = Math.max(0, keepLimit);
        assertTrue(toVoid >= 0 && toVoid <= currentAmount);
        assertEquals(Math.min(currentAmount, safeKeep), currentAmount - toVoid);
    }

    @Property
    void parseFilterFluidRateNeverReturnsNonPositive(
            @ForAll int rawValue,
            @ForAll boolean bucketMode) {
        int parsed = CoverTransferMath.parseFilterFluidRate(String.valueOf(rawValue), bucketMode);
        assertTrue(parsed >= 1);
        if (rawValue > 0 && !bucketMode) {
            assertEquals(rawValue, parsed);
        } else if (rawValue > 0 && rawValue <= Integer.MAX_VALUE / 1000) {
            assertEquals(rawValue * 1000, parsed);
        }
    }
}
