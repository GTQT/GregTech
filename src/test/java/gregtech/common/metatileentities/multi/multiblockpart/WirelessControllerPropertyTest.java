package gregtech.common.metatileentities.multi.multiblockpart;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessControllerPropertyTest {

    private static final BigInteger MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);

    @Property(tries = 120)
    void saturatingAddMatchesClampedBigIntegerAndIsCommutative(@ForAll long left, @ForAll long right) {
        long actual = WirelessControllerMath.saturatingAdd(left, right);
        assertEquals(actual, WirelessControllerMath.saturatingAdd(right, left));
        BigInteger clamped = BigInteger.valueOf(Math.max(0L, left))
                .add(BigInteger.valueOf(Math.max(0L, right)))
                .min(MAX_LONG);
        assertEquals(clamped.longValueExact(), actual);
    }

    @Property(tries = 120)
    void saturatingMultiplyMatchesClampedBigIntegerAndIsCommutative(@ForAll long left, @ForAll long right) {
        long actual = WirelessControllerMath.saturatingMultiply(left, right);
        assertEquals(actual, WirelessControllerMath.saturatingMultiply(right, left));
        BigInteger expected = left <= 0L || right <= 0L ?
                BigInteger.ZERO :
                BigInteger.valueOf(left).multiply(BigInteger.valueOf(right)).min(MAX_LONG);
        assertEquals(expected.longValueExact(), actual);
    }

    @Property(tries = 120)
    void saturatingPowMatchesClampedBigIntegerPower(
            @ForAll @LongRange(min = 0L, max = 1000L) long base,
            @ForAll @IntRange(min = 0, max = 80) int exponent) {
        long actual = WirelessControllerMath.saturatingPow(base, exponent);
        BigInteger expected = BigInteger.valueOf(base).pow(exponent).min(MAX_LONG);
        assertEquals(expected.longValueExact(), actual);
    }

    @Property(tries = 100)
    void retentionRatioIsBoundedAndNonIncreasingWithTier(
            @ForAll @IntRange(min = -5, max = 25) int lowTier,
            @ForAll @IntRange(min = -5, max = 25) int highTier) {
        int a = Math.min(lowTier, highTier);
        int b = Math.max(lowTier, highTier);
        double ratioA = WirelessControllerMath.retentionRatio(a);
        double ratioB = WirelessControllerMath.retentionRatio(b);
        assertTrue(ratioA >= 0.10d && ratioA <= 0.60d);
        assertTrue(ratioB >= 0.10d && ratioB <= 0.60d);
        assertTrue(ratioA >= ratioB);
    }

    @Property(tries = 120)
    void rebalanceDeltaMatchesSignAndRespectsTransferBudget(
            @ForAll @LongRange(min = 1L, max = 1_000_000_000L) long capacity,
            @ForAll @LongRange(min = 0L, max = 1_000_000_000L) long stored,
            @ForAll @IntRange(min = 0, max = 20) int tier,
            @ForAll @LongRange(min = 0L, max = 1_000_000L) long transferPerTick,
            @ForAll @IntRange(min = 0, max = 1200) int interval) {
        BigInteger capBig = BigInteger.valueOf(capacity);
        BigInteger storedBig = BigInteger.valueOf(stored);
        long budget = WirelessControllerMath.saturatingMultiply(transferPerTick, interval);
        long delta = WirelessControllerMath.computeRebalanceDelta(capBig, storedBig, tier, transferPerTick, interval);
        BigInteger threshold = WirelessControllerMath.retentionThreshold(capBig, tier);
        int cmp = storedBig.compareTo(threshold);
        assertTrue(Math.abs(delta) <= budget);
        assertEquals(budget == 0L ? 0 : cmp, Long.signum(delta));
    }

    @Property(tries = 100)
    void clampChannelIdIsIdempotentAndNonNegative(@ForAll int rawChannelId) {
        int clamped = WirelessControllerMath.clampChannelId(rawChannelId);
        assertTrue(clamped >= 0);
        assertEquals(clamped, WirelessControllerMath.clampChannelId(clamped));
    }
}
