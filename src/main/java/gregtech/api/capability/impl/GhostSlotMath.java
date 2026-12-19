package gregtech.api.capability.impl;

/**
 * Pure, class-initializer-free index arithmetic helpers for ghost circuit and mold slot handlers.
 */
public final class GhostSlotMath {

    private GhostSlotMath() {}

    public static boolean isConfigurableIndex(int current, int noConfig, int customConfig) {
        return current != noConfig && current != customConfig;
    }

    public static int addIndexClamped(int current, int delta, int min, int max, int noConfig, int customConfig) {
        if (!isConfigurableIndex(current, noConfig, customConfig) || min > max) {
            return current;
        }
        long sum = (long) current + (long) delta;
        if (sum < min) {
            return min;
        }
        if (sum > max) {
            return max;
        }
        return (int) sum;
    }

    public static boolean isValidMoldIndex(int value, int arrayLength) {
        return value >= 0 && value < arrayLength;
    }
}
