package gregtech.api.heat;

import gregtech.api.heat.HeatDispatchPlan.Budget;
import gregtech.api.heat.HeatDispatchPlan.Route;

import org.junit.jupiter.api.Test;

import static gregtech.api.heat.ThermalPriority.ACTIVE_PROCESS;
import static gregtech.api.heat.ThermalPriority.EMERGENCY_COOLING;
import static gregtech.api.heat.ThermalPriority.PREHEAT_READY;
import static gregtech.api.heat.ThermalPriority.THERMAL_STORAGE_CHARGE;
import static gregtech.api.heat.ThermalPriority.WASTE_HEAT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatDispatchPlanTest {

    private final HeatDispatchPlan plan = new HeatDispatchPlan();

    private Budget budget(double capacity) {
        return plan.budget(new Object(), capacity, null);
    }

    private SensibleHeatLedger body(double initial) {
        SensibleHeatLedger ledger = new SensibleHeatLedger(400, 593);
        ledger.restore(initial, 0);
        return ledger;
    }

    @Test
    void twoSourcesShareOneHundredHuWithoutStarvingEitherBranch() {
        Object segment = new Object();
        Budget trunk = plan.budget(segment, 100, null);
        Route near = plan.offer(budget(100), budget(100), ACTIVE_PROCESS, 1, 1, 100);
        Route far = plan.offer(budget(100), budget(100), ACTIVE_PROCESS, 1, 1, 100);
        near.limitBy(trunk, 1);
        far.limitBy(plan.budget(segment, 100, null), 1);
        plan.solve();
        assertEquals(50, near.gainedHu());
        assertEquals(50, far.gainedHu());
        assertEquals(100, trunk.used());
        assertEquals(0, trunk.remaining());
    }

    @Test
    void allFiveTiersPreemptInOrderEvenWhenOfferedBackwards() {
        ThermalPriority[] order = { EMERGENCY_COOLING, ACTIVE_PROCESS, PREHEAT_READY,
                THERMAL_STORAGE_CHARGE, WASTE_HEAT };
        Route[] routes = new Route[order.length];
        for (int last = 0; last < order.length; last++) {
            plan.clear();
            Budget source = budget(last * 20 + 7);
            for (int i = order.length - 1; i >= 0; i--) {
                routes[i] = plan.offer(source, budget(20), order[i], i + 1, 1, 20);
            }
            plan.solve();
            assertEquals(0, source.remaining(), 1e-10);
            for (int i = 0; i < order.length; i++) {
                assertEquals(i < last ? 20 : i == last ? 7 : 0, routes[i].gainedHu(), 1e-10);
            }
        }
    }

    @Test
    void netSharesFollowDemandTimesWeightAcrossUnequalLosses() {
        Budget source = budget(90);
        Route near = plan.offer(source, budget(50), PREHEAT_READY, 1, 1, 90);
        Route far = plan.offer(source, budget(100), PREHEAT_READY, 2, 0.5, 90);
        plan.solve();
        assertEquals(10, near.gainedHu());
        assertEquals(40, far.gainedHu());
        assertEquals(80, far.spentHu());
        assertEquals(90, near.spentHu() + far.spentHu());
        assertEquals(0, source.remaining());
    }

    @Test
    void multipleInletsDoNotMultiplyOneSinksDemand() {
        Budget source = budget(100);
        Budget sink = budget(100);
        Route first = plan.offer(source, sink, ACTIVE_PROCESS, 1, 1, 100);
        Route second = plan.offer(source, sink, ACTIVE_PROCESS, 1, 1, 100);
        Route other = plan.offer(source, budget(100), ACTIVE_PROCESS, 1, 1, 100);
        plan.solve();
        assertEquals(50, first.gainedHu() + second.gainedHu());
        assertEquals(50, sink.used());
        assertEquals(50, other.gainedHu());
    }

    @Test
    void aCappedBranchLeavesItsUnusedShareToAnEligiblePeer() {
        Budget source = budget(100);
        Route limited = plan.offer(source, budget(100), ACTIVE_PROCESS, 1, 1, 10);
        Route other = plan.offer(source, budget(100), ACTIVE_PROCESS, 1, 1, 100);
        Route waste = plan.offer(source, budget(100), WASTE_HEAT, 1, 1, 100);
        plan.solve();
        assertEquals(10, limited.gainedHu());
        assertEquals(90, other.gainedHu());
        assertEquals(0, waste.gainedHu());
        assertEquals(100, source.used());
    }

    @Test
    void eachSegmentPaysForItsOwnIncomingFlow() {
        Budget first = budget(100);
        Budget second = budget(60);
        Route route = plan.offer(budget(120), budget(120), ACTIVE_PROCESS, 1, 0.75 * 0.5, 120);
        route.limitBy(first, 1);
        route.limitBy(second, 0.75);
        plan.solve();
        assertEquals(80, first.used());
        assertEquals(60, second.used());
        assertEquals(30, route.gainedHu());
        assertEquals(50, route.pipeLossHu());
        assertEquals(route.spentHu(), route.gainedHu() + route.pipeLossHu());
        assertEquals(first.used(), route.spentHu());
    }

    @Test
    void twoIndividuallySafeRoutesCannotJointlyInvertTheSource() {
        SensibleHeatLedger hot = body(100);
        SensibleHeatLedger left = body(0);
        SensibleHeatLedger right = body(0);
        Budget source = plan.budget(hot, 100, hot);
        Route a = plan.offer(source, plan.budget(left, 100, left), ACTIVE_PROCESS, 1, 1, 50);
        Route b = plan.offer(source, plan.budget(right, 100, right), ACTIVE_PROCESS, 1, 1, 50);
        plan.solve();
        assertEquals(100, hot.storedHu());
        assertEquals(100.0 / 3, a.gainedHu(), 1e-10);
        assertEquals(a.gainedHu(), b.gainedHu(), 1e-10);
        hot.change(-source.used());
        left.change(a.gainedHu());
        right.change(b.gainedHu());
        assertTrue(hot.temperatureK() >= left.temperatureK());
        assertTrue(hot.temperatureK() >= right.temperatureK());
    }

    @Test
    void laterPrioritiesCannotInvalidateAnEarlierTemperatureCommitment() {
        SensibleHeatLedger hot = body(100);
        SensibleHeatLedger process = body(80);
        SensibleHeatLedger boiler = body(0);
        Budget source = plan.budget(hot, 100, hot);
        Route active = plan.offer(source, plan.budget(process, 10, process), ACTIVE_PROCESS, 1, 1, 10);
        Route other = plan.offer(source, plan.budget(boiler, 100, boiler), WASTE_HEAT, 1, 1, 50);
        plan.solve();
        assertEquals(10, active.gainedHu());
        assertEquals(0, other.spentHu(), 1e-10);
        hot.change(-source.used());
        process.change(active.gainedHu());
        assertTrue(hot.temperatureK() >= process.temperatureK());
    }

    @Test
    void rotationVisitsEachBranchOnceEvenAtLongBoundaries() {
        int[] visits = new int[3];
        for (long tick = -3; tick <= 2; tick++) {
            int start = HeatDispatchPlan.rotatedIndex(tick, 0, 3);
            visits[start]++;
            assertEquals((start + 1) % 3, HeatDispatchPlan.rotatedIndex(tick, 1, 3));
        }
        for (int count : visits) assertEquals(2, count);
        assertEquals(0, HeatDispatchPlan.rotatedIndex(Long.MAX_VALUE, 2, 3));
        assertEquals(1, HeatDispatchPlan.rotatedIndex(Long.MIN_VALUE, 0, 3));
    }

    @Test
    void allPlateauRecipientsTogetherCannotSpendTheSourcesRamp() {
        SensibleHeatLedger hot = body(310);
        SensibleHeatLedger left = body(300);
        SensibleHeatLedger right = body(300);
        Budget source = plan.budget(hot, 100, hot);
        Route a = plan.offer(source, plan.budget(left, 100, left), ACTIVE_PROCESS, 1, 1, 10);
        Route b = plan.offer(source, plan.budget(right, 100, right), ACTIVE_PROCESS, 1, 1, 10);
        plan.solve();
        assertEquals(5, a.gainedHu());
        assertEquals(5, b.gainedHu());
        assertEquals(300, hot.storedHu() - source.used());
    }

    @Test
    void subHuBranchesShareOneIntegerCoverChargeAndClearItNextTick() {
        Object cover = new Object();
        Budget meter = plan.budget(cover, 1, null);
        assertEquals(1, meter.chargeWholeHu(0.25));
        assertEquals(0.75, meter.prepaidHu());
        assertEquals(0, meter.chargeWholeHu(0.25));
        assertEquals(0.5, meter.prepaidHu());
        plan.clear();
        Budget fresh = plan.budget(cover, 1, null);
        assertEquals(0, fresh.prepaidHu());
        assertEquals(1, fresh.chargeWholeHu(0.5));
    }
}
