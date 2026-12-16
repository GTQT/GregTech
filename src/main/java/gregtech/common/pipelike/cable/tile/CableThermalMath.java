package gregtech.common.pipelike.cable.tile;

import com.google.common.math.IntMath;

public final class CableThermalMath {

    public static final int DEFAULT_TEMPERATURE = 293;
    public static final int INSULATION_MELT_TEMPERATURE = 1500;
    public static final int MELT_TEMPERATURE = 3000;
    public static final float INSULATION_MELT_CHANCE = 0.1f;
    public static final int OVERAMP_HEAT_PER_AMP = 40;

    private CableThermalMath() {}

    public enum TickAction {
        CONTINUE,
        STOP,
        UNINSULATE,
        MELT
    }

    public static final class ThermalStep {

        private final int temperature;
        private final int heatQueue;
        private final TickAction action;

        public ThermalStep(int temperature, int heatQueue, TickAction action) {
            this.temperature = temperature;
            this.heatQueue = heatQueue;
            this.action = action;
        }

        public int getTemperature() {
            return temperature;
        }

        public int getHeatQueue() {
            return heatQueue;
        }

        public TickAction getAction() {
            return action;
        }
    }

    public static int computeOverAmperageHeat(long currentAmperage, long maxAmperage) {
        long excess = currentAmperage - maxAmperage;
        if (excess <= 0L) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE / (long) OVERAMP_HEAT_PER_AMP, excess) * OVERAMP_HEAT_PER_AMP;
    }

    public static int computeOverVoltageHeat(int voltageTier, int maxVoltageTier) {
        int tiersAboveLimit = Math.max(1, voltageTier - maxVoltageTier);
        return (int) (Math.log(tiersAboveLimit) * 45 + 36.5);
    }

    public static long computeDeliveredVoltage(long sourceVoltage, long pathLoss, long minCableMaxVoltage) {
        if (sourceVoltage <= 0L || pathLoss >= sourceVoltage) {
            return 0L;
        }
        long afterLoss = sourceVoltage - Math.max(0L, pathLoss);
        return minCableMaxVoltage > 0L ? Math.min(afterLoss, minCableMaxVoltage) : afterLoss;
    }

    public static int accumulateHeat(int currentHeatQueue, int amount) {
        return IntMath.saturatedAdd(currentHeatQueue, amount);
    }

    public static boolean shouldTickTemperature(int temperature, int heatQueue) {
        return temperature > DEFAULT_TEMPERATURE || heatQueue > 0;
    }

    public static int computeCooledTemperature(int temperature) {
        if (temperature <= DEFAULT_TEMPERATURE) {
            return temperature;
        }
        return (int) (temperature - Math.pow(temperature - DEFAULT_TEMPERATURE, 0.35));
    }

    public static ThermalStep stepTemperatureTick(int temperature, int heatQueue, boolean insulated, float randomRoll) {
        int nextTemp = heatQueue > 0 ? IntMath.saturatedAdd(temperature, heatQueue) : temperature;
        if (nextTemp >= MELT_TEMPERATURE) {
            return new ThermalStep(nextTemp, heatQueue, TickAction.MELT);
        }
        if (nextTemp <= DEFAULT_TEMPERATURE) {
            return new ThermalStep(nextTemp, heatQueue, TickAction.STOP);
        }
        if (insulated && nextTemp >= INSULATION_MELT_TEMPERATURE && randomRoll < INSULATION_MELT_CHANCE) {
            return new ThermalStep(nextTemp, heatQueue, TickAction.UNINSULATE);
        }
        if (heatQueue == 0) {
            return new ThermalStep(computeCooledTemperature(nextTemp), 0, TickAction.CONTINUE);
        }
        return new ThermalStep(nextTemp, 0, TickAction.CONTINUE);
    }

    public static int computeLightValue(int temperature) {
        if (temperature >= 5000) {
            return 15;
        }
        if (temperature > 500) {
            return (temperature - 500) * 15 / 4500;
        }
        return 0;
    }

    public static float computeElectrocutionDamage(int voltageTier, double averageAmperage) {
        if (voltageTier < 0 || averageAmperage <= 0.0) {
            return 0.0f;
        }
        return (float) ((voltageTier + 1) * averageAmperage * 4);
    }
}
