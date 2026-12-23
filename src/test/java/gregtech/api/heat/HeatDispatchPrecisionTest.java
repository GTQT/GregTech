package gregtech.api.heat;

import gregtech.api.heat.HeatDispatchPlan.Budget;
import gregtech.api.heat.HeatDispatchPlan.Route;
import gregtech.common.pipelike.heat.tile.HeatTransferMath;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static gregtech.api.heat.ThermalPriority.ACTIVE_PROCESS;
import static gregtech.api.heat.ThermalPriority.PREHEAT_READY;
import static gregtech.api.heat.ThermalPriority.WASTE_HEAT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatDispatchPrecisionTest {

    private final HeatDispatchPlan plan = new HeatDispatchPlan();

    private Budget slot(double capacity) {
        return plan.budget(new Object(), capacity, null);
    }

    private Budget[] slots(int size, double capacity) {
        Budget[] budgets = new Budget[size];
        for (int i = 0; i < size; i++) budgets[i] = slot(capacity);
        return budgets;
    }

    private Route send(Budget source, Budget target) {
        return plan.offer(source, target, ACTIVE_PROCESS, 1, 1, 6400);
    }

    private void appendIdleRoutes() {
        for (int i = 0; i < 250; i++) send(slot(0), slot(1));
    }

    @Test
    void fiftyByFiftyRoutesConvergeWithoutChargingResidualsOnTwentySegments() {
        Budget[] sources = slots(50, 6400);
        Budget[] sinks = slots(50, 4320);
        Budget[] pipes = slots(1000, 6400);
        Route[] routes = new Route[2500];
        float[] f = new float[21];
        f[0] = 1;
        for (int i = 1; i <= 20; i++) f[i] = HeatTransferMath.applySegmentLoss(f[i - 1], 0.00255f);
        for (int i = 0; i < routes.length; i++) {
            int from = i / 50;
            int to = i % 50;
            routes[i] = plan.offer(sources[from], sinks[to], ACTIVE_PROCESS, 1, f[20], 6400);
            for (int j = 0; j < 10; j++) {
                routes[i].limitBy(pipes[10 * from + j], f[j]);
                routes[i].limitBy(pipes[500 + 10 * to + j], f[j + 10]);
            }
        }
        plan.solve();
        double spent = 4320.0 / f[20];
        for (Budget source : sources) assertEquals(spent, source.used(), 4 * Math.ulp(spent));
        for (Budget sink : sinks) assertEquals(4320, sink.used(), Math.ulp(4320.0));
        for (int i = 0; i < pipes.length; i++) {
            assertEquals(spent * f[i % 10 + (i < 500 ? 0 : 10)], pipes[i].used(), 4 * Math.ulp(spent));
        }
        for (Route route : routes) assertEquals(86.4, route.gainedHu(), 4 * Math.ulp(86.4));
        plan.solve();
        for (Route route : routes) assertEquals(spent / 50, route.spentHu(), 4 * Math.ulp(spent / 50));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void oneHuAtSourceOrSharedPipeIsSplitOnceAcrossTwoThreeTwoDemand(boolean sharedPipe) {
        Budget bottleneck = slot(1);
        Route[] routes = new Route[3];
        for (int i = 0; i < 3; i++) {
            routes[i] = send(sharedPipe ? slot(1) : bottleneck, slot(i == 1 ? 3 : 2));
            if (sharedPipe) routes[i].limitBy(bottleneck, 1);
        }
        plan.solve();
        assertEquals(2.0 / 7, routes[0].spentHu());
        assertEquals(3.0 / 7, routes[1].spentHu());
        assertEquals(routes[0].spentHu(), routes[2].spentHu());
        assertEquals(1, bottleneck.used());
        assertEquals(0x1p-54, bottleneck.remaining());
    }

    @Test
    void unrelatedRoutesCannotInflateFiftyDebitsAtOneSink() {
        Budget sink = slot(4320);
        Route[] routes = new Route[50];
        for (int i = 0; i < routes.length; i++) routes[i] = send(slot(6400), sink);
        plan.solve();
        double share = routes[0].spentHu();
        assertEquals(86.4, share, 4 * Math.ulp(86.4));
        appendIdleRoutes();
        plan.solve();
        for (Route route : routes) assertEquals(share, route.spentHu());
        assertEquals(4320, sink.used());
    }

    @Test
    void lowerTierCannotDriftPastAnEarlierTemperatureCommitment() {
        SensibleHeatLedger hot = new SensibleHeatLedger(400, 593);
        SensibleHeatLedger process = new SensibleHeatLedger(400, 593);
        hot.restore(100, 0);
        process.restore(80, 0);
        Budget source = plan.budget(hot, 100, hot);
        Route waste = plan.offer(source, slot(100), WASTE_HEAT, 1, 1, 50);
        Route first = send(source, plan.budget(process, 10, process));
        plan.solve();
        double allowed = waste.spentHu();
        appendIdleRoutes();
        plan.solve();
        assertEquals(10, first.gainedHu());
        assertEquals(allowed, waste.spentHu());
        assertTrue(allowed < 1e-10);
        hot.change(-source.used());
        process.change(first.gainedHu());
        assertTrue(hot.temperatureK() >= process.temperatureK());
    }

    @Test
    void tinyTargetUsesTheSourceTailUntilEvenTheTailCannotAdvance() {
        Budget source = slot(5000);
        send(source, slot(4096));
        Route tiny = plan.offer(source, slot(0x1p-42), PREHEAT_READY, 1, 1, 1);
        Budget last = slot(0x1p-100);
        Route rejected = plan.offer(source, last, WASTE_HEAT, 1, 1, 1);
        plan.solve();
        assertEquals(0x1p-42, tiny.gainedHu());
        assertEquals(904 - 0x1p-42, source.remaining());
        assertEquals(0, rejected.spentHu());
        assertEquals(0, last.used());
    }

    @Test
    void remoteDeliveryBelowOneUlpStillReducesSinkRoom() {
        Budget sink = slot(101);
        send(slot(100), sink);
        Route remote = plan.offer(slot(100), sink, PREHEAT_READY, 1, 0x1p-54, 100);
        Route rejected = plan.offer(slot(1), sink, WASTE_HEAT, 1, 0x1p-110, 1);
        plan.solve();
        assertEquals(100, remote.spentHu());
        assertEquals(100 * 0x1p-54, remote.gainedHu());
        assertEquals(100, sink.used());
        assertEquals(1 - remote.gainedHu(), sink.remaining());
        assertEquals(0, rejected.spentHu());
    }

    @Test
    void stalledLastConstraintRejectsTheWholeRouteBeforeAnyDebit() {
        Budget pipe = slot(5000);
        send(slot(4096), slot(4096)).limitBy(pipe, 1);
        plan.offer(slot(1), slot(1), PREHEAT_READY, 1, 1, 1).limitBy(pipe, 0x1p-42);
        Budget source = slot(1);
        Budget sink = slot(1);
        Budget inlet = slot(1);
        Route last = plan.offer(source, sink, WASTE_HEAT, 1, 1, 1);
        last.limitBy(inlet, 1);
        last.limitBy(pipe, 0x1p-100);
        plan.solve();
        assertEquals(904 - 0x1p-42, pipe.remaining());
        assertEquals(0, last.spentHu());
        assertEquals(0, source.used());
        assertEquals(0, sink.used());
        assertEquals(0, inlet.used());
    }

    @Test
    void releasedShareStillFlowsToWeightedPeersBeforeWaste() {
        Budget source = slot(100);
        Route capped = send(source, slot(100));
        capped.limitBy(slot(10), 1);
        Route light = send(source, slot(100));
        Route heavy = plan.offer(source, slot(100), ACTIVE_PROCESS, 2, 1, 100);
        Route waste = plan.offer(source, slot(100), WASTE_HEAT, 1, 1, 100);
        plan.solve();
        assertEquals(10, capped.spentHu());
        assertEquals(30, light.spentHu());
        assertEquals(60, heavy.spentHu());
        assertEquals(0, waste.spentHu());
    }

    @Test
    void nextTickReusesBudgetsWithoutFractionalDebtOrCoverPrepayment() {
        Budget source = slot(5000);
        send(source, slot(4096));
        send(source, slot(0x1p-42));
        plan.solve();
        assertEquals(904 - 0x1p-42, source.remaining());
        assertEquals(1, source.chargeWholeHu(0.25));
        plan.clear();
        plan.solve();
        Budget next = slot(1);
        Route waste = plan.offer(next, slot(1), WASTE_HEAT, 1, 1, 1);
        plan.solve();
        assertEquals(1, waste.gainedHu());
        assertEquals(0, next.remaining());
        assertEquals(0, next.prepaidHu());
    }
}
