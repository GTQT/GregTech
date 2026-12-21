package gregtech.api.heat;

public final class HeatBodyState {

    public final double enthalpyHu;

    public HeatBodyState(HeatBodySpec spec, double enthalpyHu) {
        if (!Double.isFinite(enthalpyHu)) {
            throw new IllegalArgumentException("Enthalpy must be finite");
        }
        this.enthalpyHu = Math.max(spec.minEnthalpyHu, Math.min(spec.maxEnthalpyHu, enthalpyHu));
    }

    public double temperatureK(HeatBodySpec spec) {
        return temperatureAt(spec, enthalpyHu);
    }

    static double temperatureAt(HeatBodySpec spec, double hu) {
        if (spec.workingReserveHu > 0) {
            if (hu >= spec.maxEnthalpyHu - spec.workingReserveHu) return spec.maxTemperature;
            return Math.min(Math.nextDown((double) spec.maxTemperature),
                    spec.ambientTemperature + hu / spec.sensibleCapacity);
        }
        if (!spec.hasPhaseChange || hu < spec.meltStartHu) {
            return spec.ambientTemperature + hu / spec.sensibleCapacity;
        }
        if (hu <= spec.meltEndHu) return spec.meltingTemperature;
        return spec.meltingTemperature + (hu - spec.meltEndHu) / spec.liquidCapacity;
    }

    public double meltFraction(HeatBodySpec spec) {
        if (!spec.hasPhaseChange || enthalpyHu <= spec.meltStartHu) return 0.0;
        if (enthalpyHu >= spec.meltEndHu) return 1.0;
        return (enthalpyHu - spec.meltStartHu) / spec.latentCapacity;
    }

    public static double minEnthalpyForTemperature(HeatBodySpec spec, double targetTempK) {
        if (!Double.isFinite(targetTempK)) {
            throw new IllegalArgumentException("Temperature must be finite");
        }
        if (targetTempK <= spec.minTemperature) return spec.minEnthalpyHu;
        if (targetTempK > spec.maxTemperature) return Double.POSITIVE_INFINITY;
        if (spec.workingReserveHu > 0 && targetTempK == spec.maxTemperature) {
            return spec.maxEnthalpyHu - spec.workingReserveHu;
        }
        // At the melting point the entire latent inventory can be withdrawn isothermally.
        if (spec.hasPhaseChange && targetTempK > spec.meltingTemperature) {
            return spec.meltEndHu + (targetTempK - spec.meltingTemperature) * spec.liquidCapacity;
        }
        return (targetTempK - spec.ambientTemperature) * spec.sensibleCapacity;
    }

    public double usableHeatHu(HeatBodySpec spec, double requiredTempK) {
        return Math.max(0.0, enthalpyHu - minEnthalpyForTemperature(spec, requiredTempK));
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof HeatBodyState)) return false;
        return Double.compare(enthalpyHu, ((HeatBodyState) obj).enthalpyHu) == 0;
    }

    @Override
    public int hashCode() {
        return Double.hashCode(enthalpyHu);
    }
}
