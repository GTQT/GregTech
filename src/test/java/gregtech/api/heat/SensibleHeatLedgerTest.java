package gregtech.api.heat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SensibleHeatLedgerTest {

    @Test
    void ratedTemperatureRetainsOneQuarterOfTheOriginalCapacity() {
        for (int tier = 0; tier < 9; tier++) {
            int capacity = 512 << (2 * tier);
            int rated = 473 + 200 * tier;
            SensibleHeatLedger body = new SensibleHeatLedger(capacity, rated);
            assertEquals(capacity, body.change(capacity + 1));
            assertEquals(rated, body.temperatureK());
            assertEquals(capacity * 0.25, body.usableHeatHu(rated));
            assertEquals(0, body.usableHeatHu(rated + 1));
            assertEquals(-capacity * 0.25, body.change(-capacity * 0.25));
            assertEquals(rated, body.temperatureK());
            assertEquals(0, body.usableHeatHu(rated));
            body.change(-1);
            assertTrue(body.temperatureK() < rated);
        }
    }

    @Test
    void oneHuCannotGrantHighTemperatureToAColdInventory() {
        SensibleHeatLedger high = new SensibleHeatLedger(2097152, 1673);
        high.change(1);
        assertTrue(high.temperatureK() > 293 && high.temperatureK() < 294);
        assertEquals(0, high.usableHeatHu(1673));
        assertEquals(1, high.usableHeatHu(293));
        assertEquals(-1, high.change(-100_000));
        assertEquals(0, high.storedHu());
        assertEquals(293, high.temperatureK());
        assertEquals(0, high.compensationHu());
    }

    @Test
    void compensationSurvivesSaveAndCancellationOfLargeStock() {
        SensibleHeatLedger before = new SensibleHeatLedger(8192, 873);
        double tiny = Math.ulp(4096.0) / 8;
        before.change(4096);
        assertEquals(tiny, before.change(tiny));
        assertEquals(4096, before.storedHu());
        assertEquals(tiny, before.compensationHu());
        SensibleHeatLedger after = new SensibleHeatLedger(8192, 873);
        after.restore(before.storedHu(), before.compensationHu());
        assertEquals(-4096, after.change(-4096));
        assertEquals(tiny, after.storedHu());
        assertEquals(0, after.compensationHu());
    }

    @Test
    void invalidRestoresCannotReplaceThePreviousBalance() {
        SensibleHeatLedger body = new SensibleHeatLedger(2048, 673);
        body.restore(1536, 0);
        assertThrows(IllegalArgumentException.class, () -> body.restore(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> body.restore(2049, 0));
        assertThrows(IllegalArgumentException.class, () -> body.restore(2048, Double.MIN_VALUE));
        assertThrows(IllegalArgumentException.class, () -> body.restore(1536, 1));
        assertThrows(IllegalArgumentException.class, () -> body.change(Double.NaN));
        assertEquals(1536, body.storedHu());
        assertEquals(512, body.remainingHu());
    }

    @Test
    void aPlateauCanBeSpentBeforeBothRampsReachEquilibrium() {
        HeatBodySpec hot = HeatBodySpec.working(800, 593);
        HeatBodySpec cold = HeatBodySpec.working(1200, 593);
        double flow = HeatPhysicsKernel.conductionLimit(hot, 650, cold, 0, 20, 800);
        assertEquals(390, flow, 1e-10);
        assertEquals(423, SensibleHeatLedger.temperatureK(hot, 650 - flow), 1e-10);
        assertEquals(423, SensibleHeatLedger.temperatureK(cold, flow), 1e-10);
        assertTrue(SensibleHeatLedger.temperatureK(hot, 650 - flow) >= SensibleHeatLedger.temperatureK(cold, flow));
        assertEquals(0.3, HeatPhysicsKernel.conductionLimit(hot, 650, cold, 0, 0.001, 800), 1e-12);
        assertEquals(100, HeatPhysicsKernel.conductionLimit(hot, 650, cold, 0, 20, 100));
    }

    @Test
    void sameTemperatureTopUpIsBoundedByBothWorkingReservesAndTheRate() {
        HeatBodySpec lv = HeatBodySpec.working(2048, 673);
        assertEquals(0, HeatPhysicsKernel.conductionLimit(lv, 1536, lv, 1536, 1, 100));
        assertEquals(0, HeatPhysicsKernel.conductionLimit(lv, 1800, lv, 1536, 0, 100));
        assertEquals(1, HeatPhysicsKernel.conductionLimit(lv, 1537, lv, 1536, 1, 100));
        assertEquals(32, HeatPhysicsKernel.conductionLimit(lv, 2048, lv, 2016, 1, 100));
        assertEquals(80, HeatPhysicsKernel.conductionLimit(lv, 2048, lv, 1536, 1, 80));
        assertEquals(0, HeatPhysicsKernel.conductionLimit(lv, 2048, lv, 2048, 1, 80));
        double justBelow = Math.nextDown(1536.0);
        double gap = 673 - SensibleHeatLedger.temperatureK(lv, justBelow);
        assertEquals(0.125 * gap, HeatPhysicsKernel.conductionLimit(lv, 2048, lv, justBelow, 0.125, 80));
        assertEquals(1536, SensibleHeatLedger.minimumHu(lv, 673));
        assertEquals(2048, SensibleHeatLedger.maximumHu(lv, 673));
    }

    @Test
    void higherTierReceiverCannotRiseAboveTheLowerRatedSource() {
        HeatBodySpec lv = HeatBodySpec.working(2048, 673);
        HeatBodySpec mv = HeatBodySpec.working(8192, 873);
        double ceiling = SensibleHeatLedger.maximumHu(mv, 673);
        double start = ceiling - 0.125;
        double flow = HeatPhysicsKernel.conductionLimit(lv, 2048, mv, start, 100, 100);
        assertEquals(0.125, flow, 1e-10);
        assertTrue(SensibleHeatLedger.temperatureK(mv, start + flow) <= 673);
        assertEquals(0, HeatPhysicsKernel.conductionLimit(lv, 2048, mv, ceiling + 1, 1, 100));
        assertEquals(0, HeatPhysicsKernel.conductionLimit(mv, 8192, lv, 0, 1, 100));
    }

    @Test
    void continuousConductionReachesRatedReserveAndSustainsTwoThousandDebits() {
        SensibleHeatLedger source = new SensibleHeatLedger(2048, 673);
        SensibleHeatLedger target = new SensibleHeatLedger(2048, 673);
        double paid = 0;
        int worked = 0;
        for (int tick = 0; tick < 3000 && worked < 2000; tick++) {
            paid += source.change(Math.min(32, Math.floor(source.remainingHu())));
            double flow = HeatPhysicsKernel.conductionLimit(source.spec(), source.storedHu(),
                    target.spec(), target.storedHu(), 0.4, 32);
            assertEquals(-flow, source.change(-flow), 0.0);
            assertEquals(flow, target.change(flow));
            assertTrue(source.temperatureK() >= target.temperatureK());
            if (worked > 0 || target.usableHeatHu(673) >= 90) {
                assertTrue(target.usableHeatHu(673) >= 30);
                assertEquals(-30, target.change(-30));
                worked++;
            }
            assertEquals(paid - worked * 30, source.storedHu() + target.storedHu());
        }
        assertEquals(2000, worked);
    }
}
