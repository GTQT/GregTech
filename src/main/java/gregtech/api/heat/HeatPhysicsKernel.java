package gregtech.api.heat;

import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.common.pipelike.heat.tile.HeatTransferMath;

public final class HeatPhysicsKernel {

    private static final HeatTransferResult IDLE = new HeatTransferResult(0, 0, 0, RecipeFailureCode.NONE);
    private static final HeatTransferResult BLOCKED = new HeatTransferResult(0, 0, 0,
            RecipeFailureCode.PIPE_TEMP_MISMATCH);
    private static final HeatTransferResult THROTTLED = new HeatTransferResult(0, 0, 0,
            RecipeFailureCode.PIPE_THROTTLED);

    private HeatPhysicsKernel() {}

    public static HeatTransferResult planPipeTransfer(long sourceBudgetHu, long pathRemainingBudgetHu,
                                                      float pathEfficiency, int sourceTempK, int pathMaxTempK,
                                                      int targetMaxTempK, long targetCapacityRemainingHu) {
        if (sourceTempK > pathMaxTempK || sourceTempK > targetMaxTempK) return BLOCKED;
        if (sourceBudgetHu <= 0) return IDLE;
        if (pathRemainingBudgetHu <= 0) return THROTTLED;
        long budget = Math.min(sourceBudgetHu, pathRemainingBudgetHu);
        long gained = Math.min(targetCapacityRemainingHu, HeatTransferMath.computeOfferedHeat(budget, pathEfficiency));
        if (gained <= 0) return IDLE;
        long spent = HeatTransferMath.computeSourceHeatConsumed(gained, budget, pathEfficiency);
        return new HeatTransferResult(spent, gained, spent - gained, RecipeFailureCode.NONE);
    }

    public static double computeEquilibriumTransfer(HeatBodySpec specA, HeatBodyState stateA,
                                                    HeatBodySpec specB, HeatBodyState stateB) {
        double deltaK = stateA.temperatureK(specA) - stateB.temperatureK(specB);
        return limitTransfer(specA, stateA.enthalpyHu, specB, stateB.enthalpyHu, deltaK, Double.POSITIVE_INFINITY);
    }

    public static double stepConduction(HeatBodySpec specA, HeatBodyState stateA,
                                        HeatBodySpec specB, HeatBodyState stateB,
                                        double conductanceHuPerTickK, double dtTicks) {
        if (!Double.isFinite(conductanceHuPerTickK) || !Double.isFinite(dtTicks) ||
                conductanceHuPerTickK < 0 || dtTicks < 0) {
            throw new IllegalArgumentException("Conductance and timestep must be finite and non-negative");
        }
        double deltaK = stateA.temperatureK(specA) - stateB.temperatureK(specB);
        return limitTransfer(specA, stateA.enthalpyHu, specB, stateB.enthalpyHu, deltaK,
                conductanceHuPerTickK * dtTicks * deltaK);
    }

    public static double conductionLimit(HeatBodySpec source, double sourceHu, HeatBodySpec target, double targetHu,
                                         double conductance, double flowLimit) {
        if (!Double.isFinite(sourceHu) || !Double.isFinite(targetHu) || !Double.isFinite(conductance) ||
                conductance < 0 || !(flowLimit >= 0)) {
            throw new IllegalArgumentException("Invalid heat transfer bounds");
        }
        if (conductance == 0 || flowLimit == 0) return 0;
        double sourceK = HeatBodyState.temperatureAt(source, sourceHu);
        double targetK = HeatBodyState.temperatureAt(target, targetHu);
        if (sourceK > target.maxTemperature || sourceK < targetK) return 0;
        if (source.workingReserveHu > 0 && target.workingReserveHu > 0 &&
                sourceK == targetK && sourceK == source.maxTemperature && targetK == target.maxTemperature) {
            double reserve = sourceHu - (source.maxEnthalpyHu - source.workingReserveHu);
            return Math.max(0, Math.min(flowLimit, Math.min(reserve, target.maxEnthalpyHu - targetHu)));
        }
        double deltaK = sourceK - targetK;
        return limitTransfer(source, sourceHu, target, targetHu, deltaK, Math.min(flowLimit, conductance * deltaK));
    }

    private static double limitTransfer(HeatBodySpec specA, double huA, HeatBodySpec specB, double huB,
                                        double deltaK, double requestedHu) {
        if (deltaK <= 0) return 0.0;
        double available = huA - specA.minEnthalpyHu;
        double space = specB.maxEnthalpyHu - huB;
        double upper = Math.min(requestedHu, Math.min(available, space));
        if (upper <= 0) return 0.0;

        if (!specA.hasPhaseChange && !specB.hasPhaseChange &&
                (specB.workingReserveHu == 0 || HeatBodyState.temperatureAt(specA, huA) <= specB.maxTemperature)) {
            double smaller = Math.min(specA.sensibleCapacity, specB.sensibleCapacity);
            double larger = Math.max(specA.sensibleCapacity, specB.sensibleCapacity);
            double reserve = Math.max(0, huA - (specA.maxEnthalpyHu - specA.workingReserveHu));
            double gapAfterReserve = deltaK - reserve / specB.sensibleCapacity;
            double equilibrium = gapAfterReserve <= 0 ?
                    HeatBodyState.minEnthalpyForTemperature(specB, specA.maxTemperature) - huB :
                    reserve + gapAfterReserve * (smaller / (1.0 + smaller / larger));
            if (smaller == larger && specA.ambientTemperature == specB.ambientTemperature) {
                // Subtracting the two rounded temperatures can shift the midpoint by several enthalpy ulps.
                equilibrium = Math.min(equilibrium, (huA - huB) * 0.5);
            }
            upper = Math.max(0, Math.min(upper, equilibrium));
        }
        if (specA.hasPhaseChange || specB.hasPhaseChange) {
            double plateauA = specA.hasPhaseChange ? specA.meltingTemperature : specA.maxTemperature;
            double plateauB = specB.hasPhaseChange ? specB.meltingTemperature : specB.maxTemperature;
            if (plateauA == plateauB) {
                // Equality can span a latent or working reserve. Stop as soon as both ramps reach it.
                double debit = huA - SensibleHeatLedger.maximumHu(specA, plateauA);
                double credit = SensibleHeatLedger.minimumHu(specB, plateauB) - huB;
                upper = Math.min(upper, Math.max(debit, credit));
            }
        }
        if (temperatureGap(specA, huA, specB, huB, upper) >= 0) return upper;

        double lower = 0.0;
        while (true) {
            double mid = lower + (upper - lower) * 0.5;
            if (mid == lower || mid == upper) break;
            if (temperatureGap(specA, huA, specB, huB, mid) > 0.0) {
                lower = mid;
            } else {
                upper = mid;
            }
        }
        return temperatureGap(specA, huA, specB, huB, upper) == 0.0 ? upper : lower;
    }

    private static double temperatureGap(HeatBodySpec specA, double huA, HeatBodySpec specB, double huB,
                                         double transferHu) {
        return HeatBodyState.temperatureAt(specA, huA - transferHu) -
                HeatBodyState.temperatureAt(specB, huB + transferHu);
    }
}
