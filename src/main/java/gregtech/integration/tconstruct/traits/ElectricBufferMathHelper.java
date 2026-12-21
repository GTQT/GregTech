package gregtech.integration.tconstruct.traits;

final class ElectricBufferMathHelper {

    private ElectricBufferMathHelper() {}

    static int clampTier(int tier, int tierCount) {
        if (tierCount <= 0) {
            throw new IllegalArgumentException("tierCount must be positive: " + tierCount);
        }
        return Math.max(0, Math.min(tier, tierCount - 1));
    }

    static int validateTier(int tier, int tierCount) {
        if (tierCount <= 0 || tier < 0 || tier >= tierCount) {
            throw new IllegalArgumentException("Electric tier out of range [0, " + (tierCount - 1) + "]: " + tier);
        }
        return tier;
    }

    static long validateMaxCharge(long maxCharge) {
        if (maxCharge < 0L) {
            throw new IllegalArgumentException("maxCharge must be non-negative: " + maxCharge);
        }
        return maxCharge;
    }

    static long effectiveMaxCharge(boolean hasOverride, long overrideValue, long defaultMaxCharge) {
        long chosen = hasOverride ? overrideValue : defaultMaxCharge;
        return Math.max(0L, chosen);
    }

    static long effectiveCharge(boolean infinite, long rawCharge, long maxCharge) {
        long safeMax = Math.max(0L, maxCharge);
        if (infinite) {
            return safeMax;
        }
        return Math.max(0L, Math.min(rawCharge, safeMax));
    }

    static long calcChargeAmount(int stackCount, int chargerTier, int toolTier, long requestedAmount,
                                 long currentCharge, long maxCharge, long transferLimit,
                                 boolean ignoreTransferLimit) {
        if (stackCount != 1 || chargerTier < toolTier || requestedAmount <= 0L) {
            return 0L;
        }
        long canReceive = Math.max(0L, maxCharge - currentCharge);
        long allowed = ignoreTransferLimit ? requestedAmount : Math.min(requestedAmount, Math.max(0L, transferLimit));
        return Math.min(allowed, canReceive);
    }

    static long calcDischargeAmount(int stackCount, boolean externally, boolean canProvideExternally,
                                    int dischargerTier, int toolTier, long requestedAmount,
                                    long currentCharge, long transferLimit, boolean ignoreTransferLimit) {
        if (stackCount != 1) return 0L;
        if (externally && !canProvideExternally) return 0L;
        if (dischargerTier < toolTier || requestedAmount <= 0L) return 0L;
        long allowed = ignoreTransferLimit ? requestedAmount : Math.min(requestedAmount, Math.max(0L, transferLimit));
        return Math.min(allowed, Math.max(0L, currentCharge));
    }

    static long calcDamageEnergyCost(int newDamage, double energyPerDurability) {
        if (newDamage <= 0 || energyPerDurability <= 0.0 || !Double.isFinite(energyPerDurability)) {
            return 0L;
        }
        return (long) Math.ceil(newDamage * energyPerDurability);
    }

    static boolean shouldPreventDamage(long simulatedDischarged, long energyCost) {
        return energyCost > 0L && simulatedDischarged >= energyCost;
    }
}
