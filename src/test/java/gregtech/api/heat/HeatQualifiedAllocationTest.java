package gregtech.api.heat;

import gregtech.api.heat.HeatAllocation.EndpointSnapshot;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatQualifiedAllocationTest {

    @Test
    void lockUsesOnlyEarnedOverclocksAndTheFirstEquivalentRoundedBonus() {
        assertEquals(573, HeatAllocation.minimumOperatingTempK(573, 650, 0, 100, 100));
        assertEquals(573, HeatAllocation.minimumOperatingTempK(573, 1000, 0, 1, 1));
        assertEquals(773, HeatAllocation.minimumOperatingTempK(573, 1000, 0, 3, 2));
        assertEquals(973, HeatAllocation.minimumOperatingTempK(573, 1000, 0, 100, 81));
        assertEquals(873, HeatAllocation.minimumOperatingTempK(573, 1000, 2, 3, 2));
        assertEquals(1073, HeatAllocation.minimumOperatingTempK(573, 1200, 3, 100, 81));
        assertEquals(573, HeatAllocation.restoredOperatingTempK(573, 650));
        assertEquals(773, HeatAllocation.restoredOperatingTempK(573, 850));
        assertEquals(873, HeatAllocation.restoredOperatingTempK(573, 951));
        assertEquals(973, HeatAllocation.restoredOperatingTempK(573, 973));
    }

    @Test
    void traceOfHighTemperatureHeatCannotUpgradeCoolInventory() {
        EndpointSnapshot[] mixed = {
                new EndpointSnapshot(1, 1673, 100),
                new EndpointSnapshot(100_000, 673, 100)
        };
        assertEquals(100_001, HeatAllocation.totalUsableHu(mixed, 673));
        assertEquals(1, HeatAllocation.totalUsableHu(mixed, 674));
        assertEquals(0, HeatAllocation.qualifiedOperatingTempK(mixed, 674, 2));
        assertThrows(IllegalArgumentException.class, () -> HeatAllocation.allocateDebit(mixed, 674, 2));
        assertEquals(673, HeatAllocation.qualifiedOperatingTempK(mixed, 673, 2));
        assertArrayEquals(new long[] { 1, 1 }, HeatAllocation.allocateDebit(mixed, 673, 2));
        mixed[0] = new EndpointSnapshot(0, 1673, 100);
        assertEquals(673, HeatAllocation.qualifiedOperatingTempK(mixed, 673, 1));
        assertArrayEquals(new long[] { 0, 1 }, HeatAllocation.allocateDebit(mixed, 673, 1));
    }

    @Test
    void onlyHatchesSustainingTheOperatingTemperaturePayForIt() {
        EndpointSnapshot[] endpoints = {
                new EndpointSnapshot(100_000, 673, 100),
                new EndpointSnapshot(5, 1673, 5),
                new EndpointSnapshot(20, 1373, 7)
        };
        assertEquals(1673, HeatAllocation.qualifiedOperatingTempK(endpoints, 673, 5));
        assertArrayEquals(new long[] { 0, 5, 0 }, HeatAllocation.allocateDebit(endpoints, 673, 5));
        assertEquals(1373, HeatAllocation.qualifiedOperatingTempK(endpoints, 673, 12));
        assertArrayEquals(new long[] { 0, 5, 7 }, HeatAllocation.allocateDebit(endpoints, 673, 12));
        assertEquals(673, HeatAllocation.qualifiedOperatingTempK(endpoints, 673, 13));
        assertEquals(0, HeatAllocation.qualifiedOperatingTempK(endpoints, 673, 113));
    }

    @Test
    void fairSharesRedistributeStockAndFlowShortfallsWithStableRemainders() {
        EndpointSnapshot[] endpoints = {
                new EndpointSnapshot(2, 873, 100),
                new EndpointSnapshot(100, 873, 3),
                new EndpointSnapshot(100, 873, 100),
                new EndpointSnapshot(100, 873, 100),
                new EndpointSnapshot(100, 872, 100)
        };
        long[] debits = HeatAllocation.allocateDebit(endpoints, 873, 20);
        assertArrayEquals(new long[] { 2, 3, 8, 7, 0 }, debits);
        assertEquals(20, Arrays.stream(debits).sum());
        assertArrayEquals(debits, HeatAllocation.allocateDebit(endpoints, 873, 20));
        assertEquals(302, HeatAllocation.totalUsableHu(endpoints, 873));
        assertThrows(IllegalArgumentException.class, () -> HeatAllocation.allocateDebit(endpoints, 873, 206));
    }

    @Test
    void physicalSnapshotsCountOnlyEnthalpyAboveTheRequestedFloor() {
        HeatBodySpec solid = HeatBodySpec.sensible(2.0, 800);
        HeatBodySpec pcm = HeatBodySpec.pcm(2.0, 373.0, 200.0, 4.0, 800);
        EndpointSnapshot[] endpoints = {
                new EndpointSnapshot(solid, new HeatBodyState(solid, 200.5), 100),
                new EndpointSnapshot(pcm, new HeatBodyState(pcm, 240.75), 100)
        };
        assertEquals(120, HeatAllocation.totalUsableHu(endpoints, 373));
        assertEquals(38, HeatAllocation.totalUsableHu(endpoints, 374));
        assertEquals(383, HeatAllocation.qualifiedOperatingTempK(endpoints, 373, 20));
        assertEquals(373, HeatAllocation.qualifiedOperatingTempK(endpoints, 373, 39));
        assertArrayEquals(new long[] { 40, 80 }, HeatAllocation.allocateDebit(endpoints, 373, 120));
        assertThrows(IllegalArgumentException.class, () -> HeatAllocation.allocateDebit(endpoints, 373, 121));
    }

    @Test
    void startupReserveCoversThreeTicksOrTheWholeShorterRecipe() {
        assertFalse(HeatAllocation.hasStartupReserve(29, 10, 30));
        assertTrue(HeatAllocation.hasStartupReserve(30, 10, 30));
        assertFalse(HeatAllocation.hasStartupReserve(19, 10, 2));
        assertTrue(HeatAllocation.hasStartupReserve(20, 10, 2));
        assertTrue(HeatAllocation.hasStartupReserve(10, 10, 1));
        assertFalse(HeatAllocation.hasStartupReserve(9, 10, 0));
        assertTrue(HeatAllocation.hasStartupReserve(10, 10, 30, 0));
        assertFalse(HeatAllocation.hasStartupReserve(39, 10, 30, 4));
        assertTrue(HeatAllocation.hasStartupReserve(40, 10, 30, 4));
        assertFalse(HeatAllocation.hasStartupReserve(Long.MAX_VALUE, Long.MAX_VALUE / 2 + 1, 2));
    }

    @Test
    void combinedInventoriesAboveLongRangeStillAllowAnExactDebit() {
        EndpointSnapshot[] large = {
                new EndpointSnapshot(Long.MAX_VALUE, 673, Long.MAX_VALUE),
                new EndpointSnapshot(Long.MAX_VALUE, 673, Long.MAX_VALUE)
        };
        assertEquals(Long.MAX_VALUE, HeatAllocation.totalUsableHu(large, 673));
        assertEquals(673, HeatAllocation.qualifiedOperatingTempK(large, 673, Long.MAX_VALUE));
        long[] debits = HeatAllocation.allocateDebit(large, 673, Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE / 2 + 1, debits[0]);
        assertEquals(Long.MAX_VALUE / 2, debits[1]);
        assertEquals(Long.MAX_VALUE, Math.addExact(debits[0], debits[1]));
    }
}
