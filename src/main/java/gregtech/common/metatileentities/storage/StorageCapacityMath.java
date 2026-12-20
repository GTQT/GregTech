package gregtech.common.metatileentities.storage;

import gregtech.api.GTValues;

/**
 * Pure, stateless capacity, bounds, and saturating energy I/O math helpers for
 * {@link MetaTileEntityBuffer}, {@link MetaTileEntityHugeBuffer}, and {@link MetaTileEntityCreativeEnergy}.
 */
public final class StorageCapacityMath {

    private static final int FACING_COUNT = 6;
    private static final int BUFFER_BASE_TANK_MB = 2000;
    private static final int HUGE_BUFFER_BASE_TANK_MB = 8000;
    private static final int HUGE_BUFFER_BASE_SLOT_CAPACITY = 64;

    private StorageCapacityMath() {}

    public static int bufferGridSide(int tier) {
        return 2 + Math.min(GTValues.UHV, Math.max(0, tier));
    }

    public static int bufferItemSlots(int tier) {
        int side = bufferGridSide(tier);
        return side * side;
    }

    public static int bufferTankCapacity(int tier) {
        if (tier <= 0) {
            return BUFFER_BASE_TANK_MB;
        }
        if (tier >= 21) {
            return Integer.MAX_VALUE;
        }
        return (int) ((long) BUFFER_BASE_TANK_MB << tier);
    }

    public static int hugeBufferTankCapacity(int tier) {
        if (tier <= 0) {
            return HUGE_BUFFER_BASE_TANK_MB;
        }
        if (tier >= 19) {
            return Integer.MAX_VALUE;
        }
        return (int) ((long) HUGE_BUFFER_BASE_TANK_MB << tier);
    }

    public static int hugeBufferSlotCapacity(int tier) {
        if (tier <= 0) {
            return HUGE_BUFFER_BASE_SLOT_CAPACITY;
        }
        if (tier >= 13) {
            return Integer.MAX_VALUE;
        }
        return (int) ((long) HUGE_BUFFER_BASE_SLOT_CAPACITY << (2 * tier));
    }

    public static int safeFacingIndex(int rawIndex) {
        return rawIndex >= 0 && rawIndex < FACING_COUNT ? rawIndex : 0;
    }

    public static int clampCreativeTier(int tier, int maxTier) {
        if (maxTier <= 0 || tier <= 0) {
            return 0;
        }
        return Math.min(maxTier, tier);
    }

    public static long clampNonNegative(long value) {
        return value < 0L ? 0L : value;
    }

    public static int clampNonNegativeInt(int value) {
        return value < 0 ? 0 : value;
    }

    public static long saturatingAddEnergyIO(long current, long amount) {
        long safeCurrent = clampNonNegative(current);
        if (amount <= 0L) {
            return safeCurrent;
        }
        return amount > Long.MAX_VALUE - safeCurrent ? Long.MAX_VALUE : safeCurrent + amount;
    }

    public static long saturatingMultiplyEnergyIO(long current, long amps, long voltage) {
        long safeCurrent = clampNonNegative(current);
        if (amps <= 0L || voltage <= 0L) {
            return safeCurrent;
        }
        long delta = amps > Long.MAX_VALUE / voltage ? Long.MAX_VALUE : amps * voltage;
        return saturatingAddEnergyIO(safeCurrent, delta);
    }
}
