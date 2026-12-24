package gregtech.api.heat;

import gregtech.api.heat.HeatDispatchPlan.Budget;
import gregtech.api.heat.HeatDispatchPlan.Route;

import org.junit.jupiter.api.Test;

import static gregtech.api.heat.ThermalPriority.ACTIVE_PROCESS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PcmHeatLedgerTest {

    private static final HeatBodySpec PCM = HeatBodySpec.pcm(2, 850, 100, 2, 1000);
    private static final HeatBodySpec WORKING = HeatBodySpec.working(2048, 850);

    @Test
    void acceptsOnlyNonNegativeHeatBodiesAndValidBalances() {
        assertThrows(IllegalArgumentException.class, () -> new SensibleHeatLedger(null));
        HeatBodySpec cold = HeatBodySpec.coldBuffer(2, 180, 293);
        assertThrows(IllegalArgumentException.class, () -> new SensibleHeatLedger(cold));
        assertEquals(WORKING, new SensibleHeatLedger(2048, 850).spec());
        for (HeatBodySpec spec : new HeatBodySpec[] { HeatBodySpec.sensible(2, 873), WORKING, PCM }) {
            SensibleHeatLedger body = new SensibleHeatLedger(spec);
            assertSame(spec, body.spec());
            double full = body.remainingHu();
            body.restore(100, 0);
            assertThrows(IllegalArgumentException.class, () -> body.restore(-1, 0));
            assertThrows(IllegalArgumentException.class, () -> body.restore(full + 1, 0));
            assertThrows(IllegalArgumentException.class, () -> body.restore(full, Double.MIN_VALUE));
            assertThrows(IllegalArgumentException.class, () -> body.restore(100, 1));
            assertThrows(IllegalArgumentException.class, () -> body.restore(Double.NaN, 0));
            assertThrows(IllegalArgumentException.class, () -> body.restore(100, Double.NaN));
            assertEquals(100, body.storedHu());
        }
    }

    @Test
    void subUlpHeatSurvivesBothPhaseBoundariesAndRestore() {
        SensibleHeatLedger body = new SensibleHeatLedger(PCM);
        double tiny = Math.ulp(1112.0) / 8;
        assertEquals(1114, SensibleHeatLedger.minimumHu(PCM, 850));
        assertEquals(1214, SensibleHeatLedger.maximumHu(PCM, 850));
        body.change(1112);
        assertEquals(849, body.temperatureK());
        body.change(tiny);
        body.change(52);
        assertEquals(850, body.temperatureK());
        assertEquals(1164, body.storedHu());
        assertEquals(tiny, body.compensationHu());
        SensibleHeatLedger restored = new SensibleHeatLedger(PCM);
        restored.restore(body.storedHu(), body.compensationHu());
        restored.change(52);
        assertEquals(851, restored.temperatureK());
        assertEquals(tiny, restored.compensationHu());
        assertEquals(-1216, restored.change(-1216));
        assertEquals(tiny, restored.storedHu());
        assertEquals(0, restored.compensationHu());
    }

    @Test
    void meltingAndWorkingPlateausStopAtFirstContactInEitherDirection() {
        assertContact(WORKING, 2048, PCM, 1113, 1);
        assertContact(PCM, 1164, WORKING, 1535, 1);
        assertContact(PCM, 1218, PCM, 1112, 4);
        assertContact(PCM, 1216, PCM, 1104, 10);
        assertContact(PCM, 1180, PCM, 1140, 0);
        assertContact(WORKING, 2048, PCM, 1164, 0);
        assertContact(PCM, 1164, WORKING, 1536, 0);
        HeatBodySpec lv = HeatBodySpec.working(2048, 673);
        assertEquals(80, HeatPhysicsKernel.conductionLimit(lv, 2048, lv, 1536, 1, 80));
        assertEquals(0, HeatPhysicsKernel.conductionLimit(lv, 1536, lv, 1536, 1, 80));
    }

    private static void assertContact(HeatBodySpec a, double hot, HeatBodySpec b, double cold, double expected) {
        HeatBodyState donor = new HeatBodyState(a, hot);
        HeatBodyState sink = new HeatBodyState(b, cold);
        assertEquals(expected, HeatPhysicsKernel.computeEquilibriumTransfer(a, donor, b, sink));
        assertEquals(expected, HeatPhysicsKernel.stepConduction(a, donor, b, sink, 1024, 1));
        assertEquals(expected, HeatPhysicsKernel.conductionLimit(a, hot, b, cold, 1024, 64));
        assertEquals(0, HeatPhysicsKernel.conductionLimit(a, hot - expected, b, cold + expected, 1024, 64));
        assertEquals(0, HeatPhysicsKernel.conductionLimit(b, cold + expected, a, hot - expected, 1024, 64));
    }

    @Test
    void exhaustedReserveReachesEquilibriumOnTheSolidRamp() {
        double flow = HeatPhysicsKernel.conductionLimit(WORKING, 1537, PCM, 1014, 100, 100);
        assertTrue(flow > 1 && flow < 100);
        double donorK = SensibleHeatLedger.temperatureK(WORKING, 1537 - flow);
        double sinkK = SensibleHeatLedger.temperatureK(PCM, 1014 + flow);
        assertTrue(donorK >= sinkK);
        assertTrue(donorK < 850);
        assertEquals(sinkK, donorK, 1e-10);
        assertEquals(0, HeatPhysicsKernel.conductionLimit(WORKING, 1537 - flow, PCM, 1014 + flow, 1, 100), 1e-10);
        assertEquals(0, HeatPhysicsKernel.conductionLimit(PCM, 1014 + flow, WORKING, 1537 - flow, 1, 100));
        assertEquals(0, HeatPhysicsKernel.conductionLimit(PCM, 1216, WORKING, 1535, 1, 100));
    }

    @Test
    void twoMeltingReceiversShareOnlyTheDonorsSuperheat() {
        HeatDispatchPlan plan = new HeatDispatchPlan();
        Budget source = budget(plan, PCM, 1215);
        Route left = plan.offer(source, budget(plan, PCM, 1164), ACTIVE_PROCESS, 1, 1, 1);
        Route right = plan.offer(source, budget(plan, PCM, 1164), ACTIVE_PROCESS, 1, 1, 1);
        plan.solve();
        assertEquals(1, source.used());
        assertEquals(0.5, left.gainedHu());
        assertEquals(0.5, right.gainedHu());
        assertEquals(source.used(), left.gainedHu() + right.gainedHu());
        assertEquals(850, SensibleHeatLedger.temperatureK(PCM, 1215 - source.used()));
    }

    @Test
    void twoRatedSourcesShareOnlyTheRemainingSolidRamp() {
        HeatDispatchPlan plan = new HeatDispatchPlan();
        Budget sink = budget(plan, PCM, 1113);
        Route left = plan.offer(budget(plan, WORKING, 2048), sink, ACTIVE_PROCESS, 1, 1, 1);
        Route right = plan.offer(budget(plan, WORKING, 2048), sink, ACTIVE_PROCESS, 1, 1, 1);
        plan.solve();
        assertEquals(1, sink.used());
        assertEquals(0.5, left.spentHu());
        assertEquals(0.5, right.spentHu());
        assertEquals(sink.used(), left.spentHu() + right.spentHu());
        assertEquals(1114, 1113 + sink.used());
    }

    private static Budget budget(HeatDispatchPlan plan, HeatBodySpec spec, double hu) {
        SensibleHeatLedger body = new SensibleHeatLedger(spec);
        body.restore(hu, 0);
        return plan.budget(body, 100, body);
    }
}
