package gregtech.api.items.metaitem;

import gregtech.api.capability.IElectricItem;

import java.math.BigInteger;

/**
 * Pure, {@code <clinit>}-free helpers for electric items, discharge tooltips, and scaled burn times.
 */
public final class ElectricItemMath {

    private ElectricItemMath() {}

    public static long remainingSeconds(long charge, long tierVoltage) {
        if (charge <= 0L || tierVoltage <= 0L) return 0L;
        return charge / tierVoltage / 20L;
    }

    /**
     * @return {@code 0} for seconds, {@code 1} for minutes, {@code 2} for hours.
     */
    public static int durationUnitCode(long seconds) {
        long clamped = Math.max(0L, seconds);
        if (clamped <= 180L) return 0;
        if (clamped / 60L <= 180L) return 1;
        return 2;
    }

    public static long durationDisplayValue(long seconds) {
        long clamped = Math.max(0L, seconds);
        int unit = durationUnitCode(clamped);
        if (unit == 0) return clamped;
        if (unit == 1) return clamped / 60L;
        return clamped / 3600L;
    }

    public static char chargeColorChar(long charge, long maxCharge) {
        if (maxCharge <= 0L || charge <= 0L) return 'c';
        if (charge >= maxCharge) return 'a';
        double percent = ((double) charge / (double) maxCharge) * 100.0D;
        if (percent < 30.0D) return 'c';
        if (percent < 60.0D) return 'e';
        return 'a';
    }

    public static int modelIndex(long charge, long maxCharge, int maxIndex) {
        if (maxCharge <= 0L || maxIndex <= 0 || charge <= 0L) return 0;
        if (charge >= maxCharge) return maxIndex;
        int idx = (int) Math.min(((double) charge / (double) maxCharge) * maxIndex, maxIndex);
        return Math.max(0, Math.min(idx, maxIndex));
    }

    public static int scaledBurnTime(long burnTime, long matAmount, long unit) {
        if (burnTime <= 0L || matAmount <= 0L || unit <= 0L) return 0;
        if (burnTime <= Long.MAX_VALUE / matAmount) {
            long result = (burnTime * matAmount) / unit;
            return result >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) result;
        }
        BigInteger scaled = BigInteger.valueOf(burnTime)
                .multiply(BigInteger.valueOf(matAmount))
                .divide(BigInteger.valueOf(unit));
        if (scaled.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) >= 0) {
            return Integer.MAX_VALUE;
        }
        return scaled.intValue();
    }

    public static int clampedTierIndex(int tier, int arrayLength) {
        if (arrayLength <= 0 || tier <= 0) return 0;
        return Math.min(tier, arrayLength - 1);
    }

    public static long clampedEuToTransfer(long energyMissingFe, int euToFeRatio, long transferLimit) {
        if (energyMissingFe <= 0L || euToFeRatio <= 0 || transferLimit <= 0L) return 0L;
        return Math.min(energyMissingFe / (long) euToFeRatio, transferLimit);
    }

    public static long transferElectricItem(long maxAmount, IElectricItem src, IElectricItem dst, boolean ignoreLimit) {
        if (maxAmount <= 0L || src == null || dst == null || !dst.chargeable()) return 0L;
        int tier = src.getTier();
        long maxDischarged = src.discharge(maxAmount, tier, ignoreLimit, true, true);
        if (maxDischarged <= 0L) return 0L;
        long maxReceived = dst.charge(maxDischarged, tier, ignoreLimit, true);
        if (maxReceived <= 0L) return 0L;
        long resultDischarged = src.discharge(maxReceived, tier, ignoreLimit, true, false);
        if (resultDischarged <= 0L) return 0L;
        dst.charge(resultDischarged, tier, ignoreLimit, false);
        return resultDischarged;
    }
}
