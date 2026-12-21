package gregtech.api.heat;

public interface IHeatTrendSource {

    long getTrendWorldTick();

    int getTrendTemperatureK();

    default int getTrendRequiredTemperatureK() {
        return 0;
    }

    int getTrendMaxTemperatureK();

    default int getTrendOverheatAttemptK() {
        return 0;
    }

    long getTrendStoredHu();

    long getTrendCapacityHu();

    default long getTrendInputHuPerTick() {
        return 0L;
    }

    default long getTrendOutputHuPerTick() {
        return 0L;
    }

    default long getTrendNetFluxHuPerTick() {
        return getTrendInputHuPerTick() - getTrendOutputHuPerTick();
    }

    default int getTrendSafetyMarginK() {
        return HeatTrendBuffer.computeSafetyMarginK(
                getTrendTemperatureK(),
                getTrendRequiredTemperatureK(),
                getTrendMaxTemperatureK(),
                getTrendOverheatAttemptK());
    }
}
