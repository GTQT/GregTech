package gregtech.api.heat;

public final class SensibleHeatLedger {

    private final HeatBodySpec spec;
    private double stored;
    private double compensation;

    public SensibleHeatLedger(double capacityHu, int maxTemperature) {
        this(HeatBodySpec.working(capacityHu, maxTemperature));
    }

    public SensibleHeatLedger(HeatBodySpec spec) {
        if (spec == null || spec.allowSubAmbient || !(spec.minEnthalpyHu >= 0.0)) {
            throw new IllegalArgumentException("Heat networks require a non-negative heat body");
        }
        this.spec = spec;
    }

    public HeatBodySpec spec() {
        return spec;
    }

    public double storedHu() {
        return stored;
    }

    public double compensationHu() {
        return compensation;
    }

    public void restore(double hu, double correction) {
        if (!Double.isFinite(hu) || !Double.isFinite(correction) || hu < 0 || hu > spec.maxEnthalpyHu ||
                hu + correction != hu || (hu == spec.maxEnthalpyHu && correction > 0)) {
            throw new IllegalArgumentException("Invalid heat balance " + hu + " + " + correction);
        }
        stored = hu;
        compensation = correction;
    }

    public double temperatureK() {
        return temperatureK(spec, stored);
    }

    public double usableHeatHu(double requiredK) {
        return Math.max(0.0, (stored - minimumHu(spec, requiredK)) + compensation);
    }

    public double remainingHu() {
        return (spec.maxEnthalpyHu - stored) - compensation;
    }

    public double change(double delta) {
        if (!Double.isFinite(delta)) throw new IllegalArgumentException("Non-finite heat change");
        double accepted = Math.max(-stored, Math.min(delta, remainingHu()));
        if (accepted == 0.0) return 0.0;

        // TwoSum preserves heat below one ulp of the current stock, including across a near-complete debit.
        double sum = stored + accepted;
        double part = sum - stored;
        double low = ((stored - (sum - part)) + (accepted - part)) + compensation;
        double next = sum + low;
        double tail = low - (next - sum);
        if (next < 0 || (next == 0 && tail < 0)) {
            next = 0;
            tail = 0;
        } else if (next > spec.maxEnthalpyHu || (next == spec.maxEnthalpyHu && tail > 0)) {
            next = spec.maxEnthalpyHu;
            tail = 0;
        }
        stored = next;
        compensation = tail;
        return accepted;
    }

    public static double minimumHu(HeatBodySpec spec, double temperature) {
        return HeatBodyState.minEnthalpyForTemperature(spec, temperature);
    }

    public static double maximumHu(HeatBodySpec spec, double temperature) {
        if (temperature >= spec.maxTemperature) return spec.maxEnthalpyHu;
        if (spec.hasPhaseChange && temperature == spec.meltingTemperature) return spec.meltEndHu;
        return minimumHu(spec, temperature);
    }

    public static double temperatureK(HeatBodySpec spec, double hu) {
        return HeatBodyState.temperatureAt(spec, hu);
    }
}
