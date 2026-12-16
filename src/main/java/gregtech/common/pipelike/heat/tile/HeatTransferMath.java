package gregtech.common.pipelike.heat.tile;

public final class HeatTransferMath {

    public static final int AMBIENT_TEMPERATURE = 293;
    public static final float OVERHEAT_EXPLODE_FACTOR = 1.2f;

    private HeatTransferMath() {}

    public static boolean shouldOverheatExplode(int temperature, int maxTemperature) {
        return temperature > maxTemperature && temperature >= maxTemperature * OVERHEAT_EXPLODE_FACTOR;
    }

    public static int clampOperatingTemperature(int temperature, int maxTemperature) {
        int clamped = Math.max(AMBIENT_TEMPERATURE, temperature);
        return clamped > maxTemperature ? maxTemperature : clamped;
    }

    public static long computeRemainingBudget(long maxTransferRate, long budgetUsed) {
        return Math.max(0L, maxTransferRate - Math.max(0L, budgetUsed));
    }

    public static float applySegmentLoss(float currentEfficiency, float heatLossPerBlock) {
        if (currentEfficiency <= 0.0f) {
            return 0.0f;
        }
        float clampedLoss = Math.max(0.0f, Math.min(1.0f, heatLossPerBlock));
        return currentEfficiency * (1.0f - clampedLoss);
    }

    public static int combineTransferBottleneck(int currentMin, int segmentTransfer) {
        return Math.min(currentMin, segmentTransfer);
    }

    public static long computeOfferedHeat(long routeBudget, float efficiency) {
        if (routeBudget <= 0L || efficiency <= 0.0f) {
            return 0L;
        }
        if (efficiency >= 1.0f) {
            return routeBudget;
        }
        long offered = (long) (routeBudget * (double) efficiency);
        return Math.max(0L, Math.min(routeBudget, offered));
    }

    public static long computeSourceHeatConsumed(long acceptedHeat, long routeBudget, float efficiency) {
        if (acceptedHeat <= 0L || routeBudget <= 0L || efficiency <= 0.0f) {
            return 0L;
        }
        long boundedAccepted = Math.min(acceptedHeat, routeBudget);
        if (efficiency >= 1.0f) {
            return boundedAccepted;
        }
        long raw = (long) Math.ceil(boundedAccepted / (double) efficiency);
        return Math.min(routeBudget, Math.max(boundedAccepted, raw));
    }

    public static int computeLightValue(int temperature) {
        if (temperature >= 2000) {
            return 15;
        }
        if (temperature > 500) {
            return (temperature - 500) * 15 / 1500;
        }
        return 0;
    }
}
