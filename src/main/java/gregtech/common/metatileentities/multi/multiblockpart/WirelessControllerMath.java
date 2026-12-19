package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Map;

final class WirelessControllerMath {

    static final int REBALANCE_INTERVAL = 1200;
    static final long TRANSFER_RATE_BASE_MULTIPLIER = 7L;

    private WirelessControllerMath() {}

    static long saturatingAdd(long left, long right) {
        if (left <= 0L) {
            return Math.max(right, 0L);
        }
        if (right <= 0L) {
            return left;
        }
        if (Long.MAX_VALUE - left < right) {
            return Long.MAX_VALUE;
        }
        return left + right;
    }

    static long saturatingMultiply(long left, long right) {
        if (left <= 0L || right <= 0L) {
            return 0L;
        }
        if (left > Long.MAX_VALUE / right) {
            return Long.MAX_VALUE;
        }
        return left * right;
    }

    static long saturatingPow(long base, int exponent) {
        if (exponent <= 0) {
            return 1L;
        }
        if (base <= 0L) {
            return 0L;
        }
        if (base == 1L) {
            return 1L;
        }
        long result = 1L;
        for (int i = 0; i < exponent; i++) {
            result = saturatingMultiply(result, base);
            if (result == Long.MAX_VALUE) {
                return Long.MAX_VALUE;
            }
        }
        return result;
    }

    static double retentionRatio(int tier) {
        int offset = tier - GTValues.UHV;
        if (offset <= 0) {
            return 0.60d;
        }
        switch (offset) {
            case 1:
                return 0.50d;
            case 2:
                return 0.40d;
            case 3:
                return 0.30d;
            case 4:
                return 0.20d;
            default:
                return 0.10d;
        }
    }

    static BigInteger retentionThreshold(BigInteger capacity, int tier) {
        if (capacity == null || capacity.signum() <= 0) {
            return BigInteger.ZERO;
        }
        return new BigDecimal(capacity)
                .multiply(BigDecimal.valueOf(retentionRatio(tier)))
                .toBigInteger();
    }

    static long maxTransferPerTick(int controllerTier, Map<Integer, Integer> batteryTierCounts) {
        if (batteryTierCounts == null || batteryTierCounts.isEmpty()) {
            return 0L;
        }
        int controllerTierOffset = controllerTier - GTValues.UHV;
        if (controllerTierOffset < 0) {
            return 0L;
        }

        long controllerPowerOf5 = saturatingPow(5L, controllerTierOffset);
        long totalTransfer = 0L;

        for (Map.Entry<Integer, Integer> entry : batteryTierCounts.entrySet()) {
            Integer key = entry.getKey();
            Integer value = entry.getValue();
            if (key == null || value == null) {
                continue;
            }
            int capacitorTier = key;
            int count = value;
            if (capacitorTier < GTValues.UHV || count <= 0) {
                continue;
            }

            int capacitorTierOffset = capacitorTier - GTValues.UHV;
            long voltage = GTValues.V[Math.min(capacitorTier, GTValues.V.length - 1)];
            long powerOf2 = saturatingPow(2L, capacitorTierOffset);

            long contribution = saturatingMultiply(count, voltage);
            contribution = saturatingMultiply(contribution, powerOf2);
            contribution = saturatingMultiply(contribution, controllerPowerOf5);
            totalTransfer = saturatingAdd(totalTransfer, contribution);
        }

        return saturatingMultiply(TRANSFER_RATE_BASE_MULTIPLIER, totalTransfer);
    }

    static long computeRebalanceDelta(BigInteger capacity, BigInteger localStored, int tier,
                                      long transferPerTick, int interval) {
        if (capacity == null || localStored == null || capacity.signum() <= 0) {
            return 0L;
        }
        long maxTransfer = saturatingMultiply(transferPerTick, interval);
        if (maxTransfer <= 0L) {
            return 0L;
        }
        BigInteger threshold = retentionThreshold(capacity, tier);
        BigInteger maxTransferBig = BigInteger.valueOf(maxTransfer);
        int cmp = localStored.compareTo(threshold);
        if (cmp > 0) {
            return localStored.subtract(threshold).min(maxTransferBig).longValue();
        }
        if (cmp < 0) {
            return -threshold.subtract(localStored).min(maxTransferBig).longValue();
        }
        return 0L;
    }

    static int clampChannelId(int channelId) {
        return Math.max(0, channelId);
    }
}
