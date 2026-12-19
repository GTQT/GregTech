package gregtech.api.capability.impl;

/**
 * Pure, class-initializer-free arithmetic helpers for EU/heat containers and battery buffers.
 */
public final class EnergyContainerMath {

    public static final int DEFAULT_AMBIENT_TEMPERATURE = 293;

    private EnergyContainerMath() {}

    public static long saturatingAdd(long a, long b) {
        long sum = a + b;
        if (((a ^ sum) & (b ^ sum)) < 0L) {
            return b >= 0L ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
        return sum;
    }

    public static long saturatingMultiply(long a, long b) {
        if (a == 0L || b == 0L) {
            return 0L;
        }
        if (a == Long.MIN_VALUE && b == -1L || b == Long.MIN_VALUE && a == -1L) {
            return Long.MAX_VALUE;
        }
        long product = a * b;
        if (product / a != b) {
            return (a ^ b) < 0L ? Long.MIN_VALUE : Long.MAX_VALUE;
        }
        return product;
    }

    public static long clampStored(long value, long capacity) {
        if (capacity <= 0L || value <= 0L) {
            return 0L;
        }
        return Math.min(value, capacity);
    }

    public static long availableSpace(long stored, long capacity) {
        long clamped = clampStored(stored, capacity);
        return capacity <= clamped ? 0L : capacity - clamped;
    }

    public static double chargeFraction(long stored, long capacity) {
        if (capacity <= 0L || stored <= 0L) {
            return 0.0D;
        }
        return stored >= capacity ? 1.0D : stored / (double) capacity;
    }

    public static long computeFeInsertCap(long stored, long capacity, long tierVoltage) {
        if (capacity <= 0L || stored <= 0L || tierVoltage <= 0L) {
            return 0L;
        }
        return Math.min(stored, tierVoltage);
    }

    public static long computeAcceptedAmps(long canAccept, long voltage, long offeredAmps, long remainingAmpCapacity) {
        if (canAccept <= 0L || voltage <= 0L || offeredAmps <= 0L || remainingAmpCapacity <= 0L) {
            return 0L;
        }
        long ampsBySpace = canAccept / voltage;
        if (ampsBySpace <= 0L) {
            return 0L;
        }
        return Math.min(ampsBySpace, Math.min(offeredAmps, remainingAmpCapacity));
    }

    public static long negativeAmps(long stored, long voltage) {
        if (stored >= 0L || voltage <= 0L) {
            return 0L;
        }
        long raw = stored / voltage;
        if (raw >= 0L) {
            return 0L;
        }
        return raw == Long.MIN_VALUE ? Long.MAX_VALUE : -raw;
    }

    public static long computeHeatAfterChange(long oldHeat, long delta, long maxHeatCapacity) {
        if (maxHeatCapacity <= 0L) {
            return 0L;
        }
        long next = saturatingAdd(oldHeat, delta);
        return clampStored(next, maxHeatCapacity);
    }

    public static int ambientTemperature(int maxTemperature) {
        return Math.max(DEFAULT_AMBIENT_TEMPERATURE, maxTemperature);
    }
}
