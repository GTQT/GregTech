package gregtech.common.metatileentities.electric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectricMachineHelperMachinesTest {

    @ParameterizedTest
    @CsvSource({
            "0, 0.0",
            "1, 0.0",
            "2, 0.2",
            "5, 0.8",
            "6, 0.9",
            "10, 0.9"
    })
    void computeBlockBreakerEfficiencyClampsProperly(int tier, float expected) {
        float actual = ElectricMachineHelper.computeBlockBreakerEfficiency(tier);
        assertEquals(expected, actual, 1.0E-5F);
    }

    @Test
    void computeBlockBreakerTicksHandlesZeroNegativeAndNanHardness() {
        assertEquals(0, ElectricMachineHelper.computeBlockBreakerTicks(-1.0F, 0.0F));
        assertEquals(0, ElectricMachineHelper.computeBlockBreakerTicks(Float.NaN, 0.0F));
        assertEquals(1, ElectricMachineHelper.computeBlockBreakerTicks(0.0F, 0.0F));
        assertEquals(8, ElectricMachineHelper.computeBlockBreakerTicks(1.5F, 0.0F));
        assertEquals(7, ElectricMachineHelper.computeBlockBreakerTicks(1.5F, 0.2F));
        assertEquals(1, ElectricMachineHelper.computeBlockBreakerTicks(1.5F, 0.9F));
        assertEquals(1, ElectricMachineHelper.computeBlockBreakerTicks(1.5F, 1.5F));
    }

    @Test
    void inventorySizeAndFishingTicksGuardExtremes() {
        assertEquals(1, ElectricMachineHelper.computeSquareInventorySize(-2));
        assertEquals(1, ElectricMachineHelper.computeSquareInventorySize(0));
        assertEquals(4, ElectricMachineHelper.computeSquareInventorySize(1));
        assertEquals(100, ElectricMachineHelper.computeSquareInventorySize(9));
        assertEquals(Integer.MAX_VALUE, ElectricMachineHelper.computeSquareInventorySize(46340));
        assertEquals(100, ElectricMachineHelper.computeDustCollectorInventorySize(14, 9));
        assertEquals(16, ElectricMachineHelper.computeDustCollectorInventorySize(3, 9));
        assertEquals(1000L, ElectricMachineHelper.computeFishingTicks(-1));
        assertEquals(1000L, ElectricMachineHelper.computeFishingTicks(0));
        assertEquals(100L, ElectricMachineHelper.computeFishingTicks(9));
        assertEquals(1L, ElectricMachineHelper.computeFishingTicks(10));
        assertEquals(1L, ElectricMachineHelper.computeFishingTicks(Integer.MAX_VALUE));
    }

    @ParameterizedTest
    @CsvSource({
            "-1, 32, 80",
            "0, 32, 80",
            "1, 40, 80",
            "2, 48, 40",
            "3, 56, 20",
            "4, 64, 10",
            "5, 72, 5",
            "6, 80, 2",
            "7, 88, 1",
            "8, 96, 1"
    })
    void pumpRangeAndCycleLengthMatchAllTiers(int tier, int expectedRange, int expectedCycle) {
        assertEquals(expectedRange, ElectricMachineHelper.computeMaxPumpRange(tier));
        assertEquals(expectedCycle, ElectricMachineHelper.computePumpingCycleLength(tier));
    }

    @Test
    void pumpRangeSaturatesOnExtremeTier() {
        int actual = ElectricMachineHelper.computeMaxPumpRange(Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, actual);
    }

    @Test
    void isStraightInPumpRangeChecksStrictlyBelowPumpDownToHead() {
        assertFalse(ElectricMachineHelper.isStraightInPumpRange(1, 59, 2, 1, 60, 2, 0));
        assertFalse(ElectricMachineHelper.isStraightInPumpRange(1, 59, 2, 1, 60, 2, -3));
        assertTrue(ElectricMachineHelper.isStraightInPumpRange(1, 59, 2, 1, 60, 2, 5));
        assertTrue(ElectricMachineHelper.isStraightInPumpRange(1, 55, 2, 1, 60, 2, 5));
        assertFalse(ElectricMachineHelper.isStraightInPumpRange(1, 60, 2, 1, 60, 2, 5));
        assertFalse(ElectricMachineHelper.isStraightInPumpRange(1, 61, 2, 1, 60, 2, 5));
        assertFalse(ElectricMachineHelper.isStraightInPumpRange(1, 54, 2, 1, 60, 2, 5));
        assertFalse(ElectricMachineHelper.isStraightInPumpRange(0, 58, 2, 1, 60, 2, 5));
        assertFalse(ElectricMachineHelper.isStraightInPumpRange(1, 58, 3, 1, 60, 2, 5));
        assertTrue(ElectricMachineHelper.isStraightInPumpRange(0, Integer.MIN_VALUE, 0,
                0, Integer.MIN_VALUE + 5, 0, 10));
    }

    @Test
    void crystalEnergyAndAbsorberRangeSqPreventOobAndOverflow() {
        long[] voltages = { -5L, 8L, 32L, 128L };
        assertEquals(128L, ElectricMachineHelper.computeCrystalEnergyPerTick(0, true, null));
        assertEquals(0L, ElectricMachineHelper.computeCrystalEnergyPerTick(1, false, null));
        assertEquals(0L, ElectricMachineHelper.computeCrystalEnergyPerTick(1, false, new long[0]));
        assertEquals(0L, ElectricMachineHelper.computeCrystalEnergyPerTick(0, false, voltages));
        assertEquals(0L, ElectricMachineHelper.computeCrystalEnergyPerTick(1, false, voltages));
        assertEquals(8L, ElectricMachineHelper.computeCrystalEnergyPerTick(2, false, voltages));
        assertEquals(128L, ElectricMachineHelper.computeCrystalEnergyPerTick(99, false, voltages));
        assertEquals(0.0D, ElectricMachineHelper.computeAbsorberRangeSq(0));
        assertEquals(0.0D, ElectricMachineHelper.computeAbsorberRangeSq(-10));
        assertEquals(46341.0D * 46341.0D, ElectricMachineHelper.computeAbsorberRangeSq(46341));
    }

    @ParameterizedTest
    @CsvSource({
            "1, 16, false, 16",
            "0, 16, true, 16",
            "1, 0, false, 1",
            "8, 16, false, 7",
            "2, 16, false, 1",
            "8, 16, true, 4",
            "3, 16, true, 2",
            "2, 16, true, 1"
    })
    void computeNextMinerRadiusMatchesSneakAndResetRules(int cur, int max, boolean sneak, int expected) {
        int actual = ElectricMachineHelper.computeNextMinerRadius(cur, max, sneak);
        assertEquals(expected, actual);
    }
}
