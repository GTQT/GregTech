package gregtech.api.heat;

import gregtech.api.capability.impl.RecipeFailureCode;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatPhysicsKernelTest {

    @Test
    void pipeChargesOnlyForHeatAcceptedAfterDiscreteLosses() {
        HeatTransferResult full = HeatPhysicsKernel.planPipeTransfer(20, 10, 0.7f, 673, 673, 673, 10);
        assertEquals(RecipeFailureCode.NONE, full.failureCode);
        assertEquals(6, full.receiverGainedHu);
        assertEquals(9, full.sourceSpentHu);
        assertEquals(full.sourceSpentHu, full.receiverGainedHu + full.lossHu);

        HeatTransferResult partial = HeatPhysicsKernel.planPipeTransfer(10, 20, 0.7f, 673, 673, 673, 2);
        assertEquals(2, partial.receiverGainedHu);
        assertEquals(3, partial.sourceSpentHu);
        assertEquals(partial.sourceSpentHu, partial.receiverGainedHu + partial.lossHu);
        assertEquals(0, HeatPhysicsKernel.planPipeTransfer(10, 20, 0.7f, 673, 673, 673, 0).sourceSpentHu);
    }

    @Test
    void exceedingEitherTemperatureRatingBlocksAllTransferBeforeThrottling() {
        HeatTransferResult blocked = new HeatTransferResult(0, 0, 0, RecipeFailureCode.PIPE_TEMP_MISMATCH);
        HeatTransferResult pipe = HeatPhysicsKernel.planPipeTransfer(50, 50, 0.8f, 674, 673, 800, 50);
        HeatTransferResult receiver = HeatPhysicsKernel.planPipeTransfer(50, 50, 0.8f, 674, 800, 673, 50);
        assertEquals(blocked, pipe);
        assertEquals(blocked, receiver);
        assertEquals(blocked, HeatPhysicsKernel.planPipeTransfer(50, 0, 0.8f, 674, 673, 673, 50));

        HeatTransferResult atLimit = HeatPhysicsKernel.planPipeTransfer(50, 50, 1.0f, 673, 673, 673, 50);
        assertEquals(RecipeFailureCode.NONE, atLimit.failureCode);
        assertEquals(50, atLimit.sourceSpentHu);
    }

    @Test
    void exhaustedPathThrottlesOnlyAnActiveSource() {
        for (long remaining : new long[] { 0, -1 }) {
            HeatTransferResult stalled = HeatPhysicsKernel.planPipeTransfer(1, remaining, 1.0f, 500, 600, 600, 1);
            assertEquals(RecipeFailureCode.PIPE_THROTTLED, stalled.failureCode);
            assertEquals(0, stalled.sourceSpentHu);
            assertEquals(0, stalled.receiverGainedHu);
            assertEquals(0, stalled.lossHu);

            HeatTransferResult idle = HeatPhysicsKernel.planPipeTransfer(0, remaining, 1.0f, 500, 600, 600, 1);
            assertEquals(RecipeFailureCode.NONE, idle.failureCode);
            assertEquals(0, idle.sourceSpentHu);
        }
    }

    @Test
    void transferResultRejectsNegativeOrUnbalancedAccounting() {
        RecipeFailureCode code = RecipeFailureCode.NONE;
        assertThrows(IllegalArgumentException.class, () -> new HeatTransferResult(-1, -1, 0, code));
        assertThrows(IllegalArgumentException.class, () -> new HeatTransferResult(1, -1, 2, code));
        assertThrows(IllegalArgumentException.class, () -> new HeatTransferResult(1, 2, -1, code));
        assertThrows(IllegalArgumentException.class, () -> new HeatTransferResult(3, 2, 0, code));
        assertThrows(IllegalArgumentException.class, () -> new HeatTransferResult(0, Long.MAX_VALUE, 1, code));

        HeatTransferResult balanced = new HeatTransferResult(Long.MAX_VALUE, Long.MAX_VALUE - 1, 1, code);
        assertEquals(Long.MAX_VALUE, balanced.sourceSpentHu);
        assertEquals(balanced.sourceSpentHu, balanced.receiverGainedHu + balanced.lossHu);
    }

    @Test
    void relativeEnthalpyRespectsTheReferenceAndMinimumTemperatures() {
        HeatBodySpec standard = HeatBodySpec.sensible(2, 800);
        HeatBodySpec shifted = standard.withAmbientTemperature(310.5);
        HeatBodySpec cold = HeatBodySpec.coldBuffer(2, 210, 800);
        assertEquals(293.0, new HeatBodyState(standard, -10).temperatureK(standard));
        assertEquals(0.0, new HeatBodyState(shifted, -10).enthalpyHu);
        assertEquals(310.5, new HeatBodyState(shifted, 0).temperatureK(shifted));
        assertEquals(19.0, HeatBodyState.minEnthalpyForTemperature(shifted, 320));
        assertEquals(0.0, new HeatBodyState(shifted, 19).meltFraction(shifted));
        assertEquals(-166.0, new HeatBodyState(cold, -500).enthalpyHu);
        assertEquals(210.0, new HeatBodyState(cold, -500).temperatureK(cold));
        assertEquals(126.0, new HeatBodyState(cold, -40).usableHeatHu(cold, 200));
    }

    @Test
    void sensibleConductionStopsAtCapacityWeightedEquilibrium() {
        HeatBodySpec a = HeatBodySpec.sensible(2, 800);
        HeatBodySpec b = HeatBodySpec.sensible(3, 800);
        HeatBodyState hot = new HeatBodyState(a, 200);
        HeatBodyState cool = new HeatBodyState(b, 0);
        double limit = HeatPhysicsKernel.computeEquilibriumTransfer(a, hot, b, cool);
        assertEquals(120.0, limit, 1e-9);
        assertEquals(25.0, HeatPhysicsKernel.stepConduction(a, hot, b, cool, 0.5, 0.5), 1e-9);
        assertEquals(limit, HeatPhysicsKernel.stepConduction(a, hot, b, cool, 10, 10));
        assertEquals(0.0, HeatPhysicsKernel.computeEquilibriumTransfer(b, cool, a, hot));

        double afterA = new HeatBodyState(a, hot.enthalpyHu - limit).temperatureK(a);
        double afterB = new HeatBodyState(b, cool.enthalpyHu + limit).temperatureK(b);
        assertTrue(afterA >= afterB);
        assertEquals(333.0, afterA, 1e-9);
        assertEquals(afterA, afterB, 1e-9);
    }

    @Test
    void moltenDonorReleasesLatentHeatAtTheMeltingTemperature() {
        HeatBodySpec pcm = HeatBodySpec.pcm(2, 373, 200, 4, 800);
        HeatBodySpec sink = HeatBodySpec.sensible(2, 800);
        HeatBodyState hot = new HeatBodyState(pcm, 400);
        HeatBodyState cool = new HeatBodyState(sink, 80);
        assertEquals(383.0, hot.temperatureK(pcm));
        assertEquals(160.0, HeatBodyState.minEnthalpyForTemperature(pcm, 373));
        assertEquals(364.0, HeatBodyState.minEnthalpyForTemperature(pcm, 374));

        double limit = HeatPhysicsKernel.computeEquilibriumTransfer(pcm, hot, sink, cool);
        assertEquals(80.0, limit, 1e-9);
        HeatBodyState plateau = new HeatBodyState(pcm, hot.enthalpyHu - limit);
        HeatBodyState warmed = new HeatBodyState(sink, cool.enthalpyHu + limit);
        assertTrue(plateau.temperatureK(pcm) >= warmed.temperatureK(sink));
        assertEquals(373.0, warmed.temperatureK(sink), 1e-9);
        assertEquals(0.8, plateau.meltFraction(pcm), 1e-9);
        assertEquals(160.0, plateau.usableHeatHu(pcm, 373), 1e-9);
    }

    @Test
    void overlappingPhaseChangePlateausStopAtFirstEqualTemperature() {
        HeatBodySpec pcm = HeatBodySpec.pcm(2, 373, 200, 4, 800);
        HeatBodyState hot = new HeatBodyState(pcm, 400);
        HeatBodyState cold = new HeatBodyState(pcm, 100);
        double limit = HeatPhysicsKernel.computeEquilibriumTransfer(pcm, hot, pcm, cold);
        assertEquals(60.0, limit, 1e-9);

        HeatBodyState afterA = new HeatBodyState(pcm, hot.enthalpyHu - limit);
        HeatBodyState afterB = new HeatBodyState(pcm, cold.enthalpyHu + limit);
        assertEquals(373.0, afterA.temperatureK(pcm));
        assertEquals(afterA.temperatureK(pcm), afterB.temperatureK(pcm));
        assertEquals(0.9, afterA.meltFraction(pcm), 1e-9);
        assertEquals(0.0, afterB.meltFraction(pcm), 1e-9);
        assertEquals(0.0, HeatPhysicsKernel.computeEquilibriumTransfer(pcm, afterA, pcm, afterB));
    }

    @Test
    void subAmbientConductionBalancesTwoNegativeEnthalpies() {
        HeatBodySpec a = HeatBodySpec.coldBuffer(2, 200, 400);
        HeatBodySpec b = HeatBodySpec.coldBuffer(3, 200, 400);
        HeatBodyState warmer = new HeatBodyState(a, -40);
        HeatBodyState colder = new HeatBodyState(b, -210);
        assertEquals(273.0, warmer.temperatureK(a));
        assertEquals(223.0, colder.temperatureK(b));

        double transfer = HeatPhysicsKernel.stepConduction(a, warmer, b, colder, 20, 1);
        assertEquals(60.0, transfer, 1e-9);
        HeatBodyState afterA = new HeatBodyState(a, warmer.enthalpyHu - transfer);
        HeatBodyState afterB = new HeatBodyState(b, colder.enthalpyHu + transfer);
        assertTrue(afterA.temperatureK(a) >= afterB.temperatureK(b));
        assertEquals(243.0, afterB.temperatureK(b), 1e-9);
        assertEquals(-250.0, afterA.enthalpyHu + afterB.enthalpyHu, 1e-9);
    }

    @Test
    void receiverRatingBoundsTransferBeforeEquilibrium() {
        HeatBodySpec a = HeatBodySpec.sensible(1, 800);
        HeatBodySpec b = HeatBodySpec.sensible(2, 323);
        HeatBodyState hot = new HeatBodyState(a, 300);
        HeatBodyState cool = new HeatBodyState(b, 40);
        double limit = HeatPhysicsKernel.computeEquilibriumTransfer(a, hot, b, cool);
        assertEquals(20.0, limit, 1e-9);

        HeatBodyState full = new HeatBodyState(b, cool.enthalpyHu + limit);
        assertEquals(323.0, full.temperatureK(b), 1e-9);
        assertEquals(0.0, HeatPhysicsKernel.stepConduction(a, hot, b, full, 100, 1), 1e-9);
        assertEquals(0.0, HeatPhysicsKernel.computeEquilibriumTransfer(b, full, b, full));
    }
}
