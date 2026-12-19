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
        return limitTransfer(specA, stateA, specB, stateB, deltaK, Double.POSITIVE_INFINITY);
    }

    public static double stepConduction(HeatBodySpec specA, HeatBodyState stateA,
                                        HeatBodySpec specB, HeatBodyState stateB,
                                        double conductanceHuPerTickK, double dtTicks) {
        if (!Double.isFinite(conductanceHuPerTickK) || !Double.isFinite(dtTicks) ||
                conductanceHuPerTickK < 0 || dtTicks < 0) {
            throw new IllegalArgumentException("Conductance and timestep must be finite and non-negative");
        }
        double deltaK = stateA.temperatureK(specA) - stateB.temperatureK(specB);
        return limitTransfer(specA, stateA, specB, stateB, deltaK, conductanceHuPerTickK * dtTicks * deltaK);
    }

    private static double limitTransfer(HeatBodySpec specA, HeatBodyState stateA,
                                        HeatBodySpec specB, HeatBodyState stateB, double deltaK, double requestedHu) {
        if (deltaK <= 0) return 0.0;
        double available = stateA.enthalpyHu - specA.minEnthalpyHu;
        double space = specB.maxEnthalpyHu - stateB.enthalpyHu;
        double upper = Math.min(requestedHu, Math.min(available, space));
        if (upper <= 0) return 0.0;

        if (!specA.hasPhaseChange && !specB.hasPhaseChange) {
            double smaller = Math.min(specA.sensibleCapacity, specB.sensibleCapacity);
            double larger = Math.max(specA.sensibleCapacity, specB.sensibleCapacity);
            upper = Math.min(upper, deltaK * (smaller / (1.0 + smaller / larger)));
        }
        // Two overlapping melting plateaus can have a whole interval of equal temperatures.
        boolean samePlateau = specA.hasPhaseChange && specB.hasPhaseChange &&
                specA.meltingTemperature == specB.meltingTemperature;
        double gap = temperatureGap(specA, stateA, specB, stateB, upper);
        if (gap > 0 || (gap == 0 && !samePlateau)) return upper;

        double lower = 0.0;
        while (true) {
            double mid = lower + (upper - lower) * 0.5;
            if (mid == lower || mid == upper) break;
            if (temperatureGap(specA, stateA, specB, stateB, mid) > 0.0) {
                lower = mid;
            } else {
                upper = mid;
            }
        }
        return temperatureGap(specA, stateA, specB, stateB, upper) == 0.0 ? upper : lower;
    }

    private static double temperatureGap(HeatBodySpec specA, HeatBodyState stateA,
                                         HeatBodySpec specB, HeatBodyState stateB, double transferHu) {
        return HeatBodyState.temperatureAt(specA, stateA.enthalpyHu - transferHu) -
                HeatBodyState.temperatureAt(specB, stateB.enthalpyHu + transferHu);
    }
}
