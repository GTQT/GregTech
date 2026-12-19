package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WirelessControllerMathTest {

    @Test
    void saturatingAddHandlesNonPositiveAndOverflowBoundaries() {
        assertEquals(0L, WirelessControllerMath.saturatingAdd(-5L, -3L));
        assertEquals(0L, WirelessControllerMath.saturatingAdd(0L, -4L));
        assertEquals(0L, WirelessControllerMath.saturatingAdd(0L, 0L));
        assertEquals(10L, WirelessControllerMath.saturatingAdd(-5L, 10L));
        assertEquals(5L, WirelessControllerMath.saturatingAdd(Long.MIN_VALUE, 5L));
        assertEquals(10L, WirelessControllerMath.saturatingAdd(10L, 0L));
        assertEquals(10L, WirelessControllerMath.saturatingAdd(10L, -5L));
        assertEquals(5L, WirelessControllerMath.saturatingAdd(5L, Long.MIN_VALUE));
        assertEquals(42L, WirelessControllerMath.saturatingAdd(12L, 30L));
        assertEquals(Long.MAX_VALUE - 1L, WirelessControllerMath.saturatingAdd(Long.MAX_VALUE - 5L, 4L));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.saturatingAdd(Long.MAX_VALUE - 5L, 5L));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.saturatingAdd(Long.MAX_VALUE - 5L, 6L));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.saturatingAdd(Long.MAX_VALUE, Long.MAX_VALUE));
    }

    @Test
    void saturatingMultiplyHandlesNonPositiveAndOverflowBoundaries() {
        assertEquals(0L, WirelessControllerMath.saturatingMultiply(0L, 5L));
        assertEquals(0L, WirelessControllerMath.saturatingMultiply(5L, 0L));
        assertEquals(0L, WirelessControllerMath.saturatingMultiply(-2L, 5L));
        assertEquals(0L, WirelessControllerMath.saturatingMultiply(5L, -2L));
        assertEquals(0L, WirelessControllerMath.saturatingMultiply(Long.MIN_VALUE, 2L));
        assertEquals(1L, WirelessControllerMath.saturatingMultiply(1L, 1L));
        assertEquals(42L, WirelessControllerMath.saturatingMultiply(6L, 7L));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.saturatingMultiply(Long.MAX_VALUE, 1L));
        assertEquals(Long.MAX_VALUE - 1L, WirelessControllerMath.saturatingMultiply(Long.MAX_VALUE / 2L, 2L));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.saturatingMultiply(Long.MAX_VALUE / 2L + 1L, 2L));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.saturatingMultiply(Long.MAX_VALUE, Long.MAX_VALUE));
    }

    @Test
    void saturatingPowHandlesSpecialCasesAndSaturatesOnOverflow() {
        assertEquals(1L, WirelessControllerMath.saturatingPow(5L, 0));
        assertEquals(1L, WirelessControllerMath.saturatingPow(5L, -3));
        assertEquals(1L, WirelessControllerMath.saturatingPow(0L, 0));
        assertEquals(0L, WirelessControllerMath.saturatingPow(0L, 1));
        assertEquals(0L, WirelessControllerMath.saturatingPow(0L, 5));
        assertEquals(0L, WirelessControllerMath.saturatingPow(-3L, 2));
        assertEquals(1L, WirelessControllerMath.saturatingPow(1L, Integer.MAX_VALUE));
        assertEquals(1024L, WirelessControllerMath.saturatingPow(2L, 10));
        assertEquals(1L << 62, WirelessControllerMath.saturatingPow(2L, 62));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.saturatingPow(2L, 63));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.saturatingPow(2L, 1000));
        assertEquals(7450580596923828125L, WirelessControllerMath.saturatingPow(5L, 27));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.saturatingPow(5L, 28));
    }

    @Test
    void retentionRatioMatchesEveryTierFromBelowUhvThroughAboveMax() {
        assertEquals(0.60d, WirelessControllerMath.retentionRatio(-1), 1.0e-12);
        assertEquals(0.60d, WirelessControllerMath.retentionRatio(GTValues.UV), 1.0e-12);
        assertEquals(0.60d, WirelessControllerMath.retentionRatio(GTValues.UHV), 1.0e-12);
        assertEquals(0.50d, WirelessControllerMath.retentionRatio(GTValues.UEV), 1.0e-12);
        assertEquals(0.40d, WirelessControllerMath.retentionRatio(GTValues.UIV), 1.0e-12);
        assertEquals(0.30d, WirelessControllerMath.retentionRatio(GTValues.UXV), 1.0e-12);
        assertEquals(0.20d, WirelessControllerMath.retentionRatio(GTValues.OpV), 1.0e-12);
        assertEquals(0.10d, WirelessControllerMath.retentionRatio(GTValues.MAX), 1.0e-12);
        assertEquals(0.10d, WirelessControllerMath.retentionRatio(GTValues.MAX + 5), 1.0e-12);
    }

    @Test
    void retentionThresholdHandlesInvalidAndHugeCapacities() {
        assertEquals(BigInteger.ZERO, WirelessControllerMath.retentionThreshold(null, GTValues.UHV));
        assertEquals(BigInteger.ZERO, WirelessControllerMath.retentionThreshold(BigInteger.ZERO, GTValues.UHV));
        assertEquals(BigInteger.ZERO,
                WirelessControllerMath.retentionThreshold(BigInteger.valueOf(-100L), GTValues.UHV));
        assertEquals(BigInteger.valueOf(600L),
                WirelessControllerMath.retentionThreshold(BigInteger.valueOf(1000L), GTValues.UHV));
        assertEquals(BigInteger.valueOf(500L),
                WirelessControllerMath.retentionThreshold(BigInteger.valueOf(1000L), GTValues.UEV));
        assertEquals(BigInteger.valueOf(100L),
                WirelessControllerMath.retentionThreshold(BigInteger.valueOf(1000L), GTValues.MAX));
        BigInteger huge = new BigInteger("10000000000000000000000000");
        BigInteger expected = new BigInteger("6000000000000000000000000");
        assertEquals(expected, WirelessControllerMath.retentionThreshold(huge, GTValues.UHV));
    }

    @Test
    void maxTransferPerTickFiltersInvalidEntriesAndComputesExactTotals() {
        Map<Integer, Integer> ignored = new HashMap<>();
        ignored.put(null, 5);
        ignored.put(GTValues.UHV, null);
        ignored.put(GTValues.UV, 10);
        ignored.put(GTValues.UHV, 0);
        ignored.put(GTValues.UEV, -3);
        assertEquals(0L, WirelessControllerMath.maxTransferPerTick(GTValues.UHV, null));
        assertEquals(0L, WirelessControllerMath.maxTransferPerTick(GTValues.UHV, Collections.emptyMap()));
        assertEquals(0L, WirelessControllerMath.maxTransferPerTick(GTValues.UV,
                Collections.singletonMap(GTValues.UHV, 2)));
        assertEquals(0L, WirelessControllerMath.maxTransferPerTick(GTValues.UHV, ignored));
        assertEquals(29_360_128L, WirelessControllerMath.maxTransferPerTick(GTValues.UHV,
                Collections.singletonMap(GTValues.UHV, 2)));
        Map<Integer, Integer> mixed = new HashMap<>();
        mixed.put(GTValues.UV, 10);
        mixed.put(GTValues.UHV, 1);
        mixed.put(GTValues.UEV, 2);
        assertEquals(1_247_805_440L, WirelessControllerMath.maxTransferPerTick(GTValues.UEV, mixed));
    }

    @Test
    void maxTransferPerTickSaturatesLargeShiftsSumsAndMultiplier() {
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.maxTransferPerTick(GTValues.UHV,
                Collections.singletonMap(GTValues.UHV + 62, 1)));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.maxTransferPerTick(GTValues.UHV,
                Collections.singletonMap(GTValues.UHV + 63, 1)));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.maxTransferPerTick(GTValues.UHV + 30,
                Collections.singletonMap(GTValues.MAX, 1)));
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.maxTransferPerTick(GTValues.UHV,
                Collections.singletonMap(GTValues.UHV + 30, 1)));
        Map<Integer, Integer> twoLargeTerms = new HashMap<>();
        twoLargeTerms.put(GTValues.UHV + 31, 1);
        twoLargeTerms.put(GTValues.UHV + 29, 4);
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.maxTransferPerTick(GTValues.UHV, twoLargeTerms));
    }

    @Test
    void computeRebalanceDeltaHandlesZeroExcessDeficitAndHugeValues() {
        BigInteger cap = BigInteger.valueOf(1000L);
        assertEquals(0L, WirelessControllerMath.computeRebalanceDelta(null, cap, GTValues.UHV, 10L, 20));
        assertEquals(0L, WirelessControllerMath.computeRebalanceDelta(cap, null, GTValues.UHV, 10L, 20));
        assertEquals(0L, WirelessControllerMath.computeRebalanceDelta(BigInteger.ZERO, cap, GTValues.UHV, 10L, 20));
        assertEquals(0L, WirelessControllerMath.computeRebalanceDelta(BigInteger.valueOf(-1L), cap, GTValues.UHV, 10L, 20));
        assertEquals(0L, WirelessControllerMath.computeRebalanceDelta(cap, BigInteger.valueOf(750L), GTValues.UHV, 0L, 20));
        assertEquals(0L, WirelessControllerMath.computeRebalanceDelta(cap, BigInteger.valueOf(750L), GTValues.UHV, 10L, 0));
        assertEquals(0L, WirelessControllerMath.computeRebalanceDelta(cap, BigInteger.valueOf(600L), GTValues.UHV, 10L, 20));
        assertEquals(150L, WirelessControllerMath.computeRebalanceDelta(cap, BigInteger.valueOf(750L), GTValues.UHV, 10L, 20));
        assertEquals(200L, WirelessControllerMath.computeRebalanceDelta(cap, BigInteger.valueOf(950L), GTValues.UHV, 10L, 20));
        assertEquals(-150L, WirelessControllerMath.computeRebalanceDelta(cap, BigInteger.valueOf(450L), GTValues.UHV, 10L, 20));
        assertEquals(-200L, WirelessControllerMath.computeRebalanceDelta(cap, BigInteger.valueOf(100L), GTValues.UHV, 10L, 20));
        assertEquals(-100L, WirelessControllerMath.computeRebalanceDelta(cap, BigInteger.valueOf(-50L), GTValues.UHV, 10L, 10));
        BigInteger huge = new BigInteger("10000000000000000000000000");
        assertEquals(Long.MAX_VALUE, WirelessControllerMath.computeRebalanceDelta(huge, huge, GTValues.UHV, Long.MAX_VALUE, 1200));
        assertEquals(-Long.MAX_VALUE, WirelessControllerMath.computeRebalanceDelta(huge, BigInteger.ZERO, GTValues.UHV, Long.MAX_VALUE, 1200));
    }

    @Test
    void clampChannelIdRejectsNegativeValuesAndPreservesNonNegative() {
        assertEquals(0, WirelessControllerMath.clampChannelId(Integer.MIN_VALUE));
        assertEquals(0, WirelessControllerMath.clampChannelId(-1));
        assertEquals(0, WirelessControllerMath.clampChannelId(0));
        assertEquals(1, WirelessControllerMath.clampChannelId(1));
        assertEquals(42, WirelessControllerMath.clampChannelId(42));
        assertEquals(Integer.MAX_VALUE, WirelessControllerMath.clampChannelId(Integer.MAX_VALUE));
    }
}
