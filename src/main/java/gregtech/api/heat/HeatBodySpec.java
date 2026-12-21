package gregtech.api.heat;

import java.util.Objects;

public final class HeatBodySpec {

    public static final double DEFAULT_AMBIENT_K = 293.0;

    public final double sensibleCapacity;
    public final double ambientTemperature;
    public final double minTemperature;
    public final int maxTemperature;
    public final boolean allowSubAmbient;
    public final boolean hasPhaseChange;
    public final double meltingTemperature;
    public final double latentCapacity;
    public final double liquidCapacity;
    public final double workingReserveHu;

    final double meltStartHu;
    final double meltEndHu;
    final double minEnthalpyHu;
    final double maxEnthalpyHu;

    private HeatBodySpec(double sensibleCapacity, double ambientTemperature, double minTemperature, int maxTemperature,
                         double meltingTemperature, double latentCapacity, double liquidCapacity,
                         double workingCapacityHu) {
        if (!Double.isFinite(sensibleCapacity) || sensibleCapacity <= 0 ||
                !Double.isFinite(liquidCapacity) || liquidCapacity <= 0) {
            throw new IllegalArgumentException("Heat capacities must be finite and positive");
        }
        if (!Double.isFinite(ambientTemperature) || minTemperature < 0 || minTemperature > ambientTemperature ||
                maxTemperature < minTemperature) {
            throw new IllegalArgumentException("Invalid temperature range");
        }
        if (latentCapacity > 0 && (meltingTemperature < ambientTemperature || meltingTemperature > maxTemperature)) {
            throw new IllegalArgumentException("Melting temperature outside the working range");
        }
        this.sensibleCapacity = sensibleCapacity;
        this.ambientTemperature = ambientTemperature;
        this.minTemperature = minTemperature;
        this.maxTemperature = maxTemperature;
        this.allowSubAmbient = minTemperature < ambientTemperature;
        this.hasPhaseChange = latentCapacity > 0;
        this.meltingTemperature = meltingTemperature;
        this.latentCapacity = latentCapacity;
        this.liquidCapacity = liquidCapacity;
        this.meltStartHu = (meltingTemperature - ambientTemperature) * sensibleCapacity;
        this.meltEndHu = meltStartHu + latentCapacity;
        this.minEnthalpyHu = (minTemperature - ambientTemperature) * sensibleCapacity;
        this.workingReserveHu = workingCapacityHu * 0.25;
        this.maxEnthalpyHu = workingCapacityHu > 0 ? workingCapacityHu :
                meltEndHu + (maxTemperature - meltingTemperature) * liquidCapacity;
        if (!Double.isFinite(maxEnthalpyHu - minEnthalpyHu) || (hasPhaseChange && meltStartHu == meltEndHu)) {
            throw new IllegalArgumentException("Unrepresentable enthalpy range");
        }
    }

    public static HeatBodySpec sensible(double capacityHuPerK, int maxTemperature) {
        return new HeatBodySpec(capacityHuPerK, DEFAULT_AMBIENT_K, DEFAULT_AMBIENT_K, maxTemperature,
                DEFAULT_AMBIENT_K, 0.0, capacityHuPerK, 0.0);
    }

    public static HeatBodySpec working(double capacityHu, int maxTemperature) {
        return working(capacityHu, maxTemperature, DEFAULT_AMBIENT_K);
    }

    private static HeatBodySpec working(double capacityHu, int maxTemperature, double ambientK) {
        if (!Double.isFinite(capacityHu) || capacityHu <= 0 || maxTemperature <= ambientK) {
            throw new IllegalArgumentException("Invalid working capacity or temperature range");
        }
        double rampCapacity = capacityHu * 0.75 / (maxTemperature - ambientK);
        return new HeatBodySpec(rampCapacity, ambientK, ambientK, maxTemperature,
                ambientK, 0.0, rampCapacity, capacityHu);
    }

    public static HeatBodySpec pcm(double solidCapacity, double meltingTempK, double latentHu, double liquidCapacity,
                                   int maxTemperature) {
        if (!Double.isFinite(meltingTempK) || !Double.isFinite(latentHu) || latentHu <= 0) {
            throw new IllegalArgumentException("Invalid melting temperature or latent heat");
        }
        return new HeatBodySpec(solidCapacity, DEFAULT_AMBIENT_K, DEFAULT_AMBIENT_K, maxTemperature,
                meltingTempK, latentHu, liquidCapacity, 0.0);
    }

    public static HeatBodySpec coldBuffer(double capacityHuPerK, int minTemperature, int maxTemperature) {
        if (minTemperature >= DEFAULT_AMBIENT_K) {
            throw new IllegalArgumentException("Cold buffer minimum must be below ambient");
        }
        return new HeatBodySpec(capacityHuPerK, DEFAULT_AMBIENT_K, minTemperature, maxTemperature,
                DEFAULT_AMBIENT_K, 0.0, capacityHuPerK, 0.0);
    }

    public HeatBodySpec withAmbientTemperature(double temperatureK) {
        if (workingReserveHu > 0) return working(maxEnthalpyHu, maxTemperature, temperatureK);
        return new HeatBodySpec(sensibleCapacity, temperatureK, allowSubAmbient ? minTemperature : temperatureK,
                maxTemperature, hasPhaseChange ? meltingTemperature : temperatureK, latentCapacity,
                liquidCapacity, 0.0);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof HeatBodySpec)) return false;
        HeatBodySpec other = (HeatBodySpec) obj;
        return Double.compare(sensibleCapacity, other.sensibleCapacity) == 0 &&
                Double.compare(ambientTemperature, other.ambientTemperature) == 0 &&
                Double.compare(minTemperature, other.minTemperature) == 0 && maxTemperature == other.maxTemperature &&
                Double.compare(meltingTemperature, other.meltingTemperature) == 0 &&
                Double.compare(workingReserveHu, other.workingReserveHu) == 0 &&
                Double.compare(latentCapacity, other.latentCapacity) == 0 &&
                Double.compare(liquidCapacity, other.liquidCapacity) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(sensibleCapacity, ambientTemperature, minTemperature, maxTemperature,
                meltingTemperature, latentCapacity, liquidCapacity, workingReserveHu);
    }
}
