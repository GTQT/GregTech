package gregtech.common.metatileentities.multi.electric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MultiblockOverclockMachineAndTransferTest {

    @ParameterizedTest
    @CsvSource({
            "false, 1, 5, 5, 0",
            "true, -2, 2, 2, 1",
            "true, 0, 0, 0, 0",
            "true, 0, 1, 1, 0",
            "true, 0, 2, 3, 1",
            "true, 0, 4, 2, 1",
            "true, 1, 3, 5, 2",
            "true, 1, 5, 3, 2",
            "true, 3, 3, 5, 0",
            "true, 4, 2, 5, 0"
    })
    void processingArrayOverclocksNeverReturnNegative(boolean allowed, int recipeTier,
                                                      int machineTier, int maxTier, int expected) {
        int actual = MultiblockOverclockHelper.computeProcessingArrayOCs(
                allowed, recipeTier, machineTier, maxTier);
        assertEquals(expected, actual);
    }

    @Test
    void processingArrayOverclocksGuardMinIntegerMachineTier() {
        assertEquals(0, MultiblockOverclockHelper.computeProcessingArrayOCs(true, 1, Integer.MIN_VALUE, 5));
        assertEquals(0, MultiblockOverclockHelper.computeProcessingArrayOCs(true, 1, 5, Integer.MIN_VALUE));
        assertEquals(0, MultiblockOverclockHelper.computeProcessingArrayOCs(true, 0, Integer.MIN_VALUE, 0));
        assertEquals(1, MultiblockOverclockHelper.computeProcessingArrayOCs(true, 1, 2, 2));
        assertEquals(0, MultiblockOverclockHelper.computeProcessingArrayOCs(true, 0, 1, 2));
        assertEquals(1, MultiblockOverclockHelper.computeProcessingArrayOCs(true, 0, 2, 2));
        assertEquals(3, MultiblockOverclockHelper.computeProcessingArrayOCs(true, 2, 5, 6));
    }

    @Test
    void processingArrayParallelUsesLimitWhenEmptyAndCapsWhenFull() {
        assertEquals(16, MultiblockOverclockHelper.computeProcessingArrayParallel(-1, 16));
        assertEquals(16, MultiblockOverclockHelper.computeProcessingArrayParallel(0, 16));
        assertEquals(1, MultiblockOverclockHelper.computeProcessingArrayParallel(1, 16));
        assertEquals(4, MultiblockOverclockHelper.computeProcessingArrayParallel(4, 16));
        assertEquals(16, MultiblockOverclockHelper.computeProcessingArrayParallel(16, 16));
        assertEquals(16, MultiblockOverclockHelper.computeProcessingArrayParallel(64, 16));
        assertEquals(64, MultiblockOverclockHelper.computeProcessingArrayParallel(0, 64));
        assertEquals(64, MultiblockOverclockHelper.computeProcessingArrayParallel(100, 64));
    }

    @Test
    void minerTierAndModeCodeMatchSingleStepOverclockRules() {
        assertEquals(3, MultiblockOverclockHelper.computeOverclockedMinerTier(3, 1));
        assertEquals(3, MultiblockOverclockHelper.computeOverclockedMinerTier(3, 3));
        assertEquals(4, MultiblockOverclockHelper.computeOverclockedMinerTier(3, 4));
        assertEquals(4, MultiblockOverclockHelper.computeOverclockedMinerTier(3, 6));
        assertEquals(0, MultiblockOverclockHelper.computeMinerModeCode(false, false));
        assertEquals(1, MultiblockOverclockHelper.computeMinerModeCode(true, false));
        assertEquals(2, MultiblockOverclockHelper.computeMinerModeCode(false, true));
        assertEquals(3, MultiblockOverclockHelper.computeMinerModeCode(true, true));
    }

    @Test
    void nextLargeMinerRadiusStepsWrapsAndRejectsNonPositiveStep() {
        assertEquals(16, MultiblockOverclockHelper.computeNextLargeMinerRadius(32, 32, true, 16));
        assertEquals(32, MultiblockOverclockHelper.computeNextLargeMinerRadius(16, 32, true, 16));
        assertEquals(32, MultiblockOverclockHelper.computeNextLargeMinerRadius(15, 32, true, 16));
        assertEquals(1, MultiblockOverclockHelper.computeNextLargeMinerRadius(17, 32, true, 16));
        assertEquals(16, MultiblockOverclockHelper.computeNextLargeMinerRadius(24, 32, false, 16));
        assertEquals(32, MultiblockOverclockHelper.computeNextLargeMinerRadius(8, 32, false, 16));
        assertEquals(1, MultiblockOverclockHelper.computeNextLargeMinerRadius(9, 32, false, 16));
        assertEquals(32, MultiblockOverclockHelper.computeNextLargeMinerRadius(Integer.MIN_VALUE, 32, false, 16));
        assertEquals(20, MultiblockOverclockHelper.computeNextLargeMinerRadius(20, 32, true, 0));
        assertEquals(20, MultiblockOverclockHelper.computeNextLargeMinerRadius(20, 32, false, 1));
        assertEquals(20, MultiblockOverclockHelper.computeNextLargeMinerRadius(20, 32, true, -8));
    }

    @Test
    void drillBoostMultiplierRequiresUnexpiredTimeAndPositiveMultiplier() {
        assertEquals(3, MultiblockOverclockHelper.computeDrillBoostMultiplier(99L, 100L, 3));
        assertEquals(1, MultiblockOverclockHelper.computeDrillBoostMultiplier(100L, 100L, 3));
        assertEquals(1, MultiblockOverclockHelper.computeDrillBoostMultiplier(101L, 100L, 3));
        assertEquals(1, MultiblockOverclockHelper.computeDrillBoostMultiplier(50L, 100L, 1));
        assertEquals(1, MultiblockOverclockHelper.computeDrillBoostMultiplier(50L, 100L, 0));
        assertEquals(1, MultiblockOverclockHelper.computeDrillBoostMultiplier(50L, 100L, -2));
        assertEquals(2, MultiblockOverclockHelper.computeDrillBoostMultiplier(0L, 1L, 2));
        assertEquals(1, MultiblockOverclockHelper.computeDrillBoostMultiplier(0L, 0L, 2));
    }

    @Test
    void maxTransferRateRejectsNonPositiveAndSaturatesOverflow() {
        assertEquals(0L, MultiblockOverclockHelper.computeMaxTransferRate(0L, 4L));
        assertEquals(0L, MultiblockOverclockHelper.computeMaxTransferRate(-5L, 4L));
        assertEquals(0L, MultiblockOverclockHelper.computeMaxTransferRate(4L, 0L));
        assertEquals(0L, MultiblockOverclockHelper.computeMaxTransferRate(4L, -2L));
        assertEquals(8192L, MultiblockOverclockHelper.computeMaxTransferRate(512L, 16L));
        assertEquals(Long.MAX_VALUE - 1L,
                MultiblockOverclockHelper.computeMaxTransferRate(Long.MAX_VALUE / 2L, 2L));
        assertEquals(Long.MAX_VALUE,
                MultiblockOverclockHelper.computeMaxTransferRate(Long.MAX_VALUE / 2L + 1L, 2L));
        assertEquals(Long.MAX_VALUE,
                MultiblockOverclockHelper.computeMaxTransferRate(Long.MAX_VALUE, 2L));
    }

    @Test
    void accumulateAndAverageIOSaturateAndClampNegativeValues() {
        assertEquals(100L, MultiblockOverclockHelper.accumulateNetIO(0L, 100L));
        assertEquals(25L, MultiblockOverclockHelper.accumulateNetIO(-10L, 25L));
        assertEquals(50L, MultiblockOverclockHelper.accumulateNetIO(50L, 0L));
        assertEquals(50L, MultiblockOverclockHelper.accumulateNetIO(50L, -10L));
        assertEquals(0L, MultiblockOverclockHelper.accumulateNetIO(-5L, -10L));
        assertEquals(Long.MAX_VALUE - 1L,
                MultiblockOverclockHelper.accumulateNetIO(Long.MAX_VALUE - 11L, 10L));
        assertEquals(Long.MAX_VALUE,
                MultiblockOverclockHelper.accumulateNetIO(Long.MAX_VALUE - 10L, 10L));
        assertEquals(Long.MAX_VALUE,
                MultiblockOverclockHelper.accumulateNetIO(Long.MAX_VALUE - 5L, 10L));
        assertEquals(0L, MultiblockOverclockHelper.computeAverageIO(-20L));
        assertEquals(0L, MultiblockOverclockHelper.computeAverageIO(0L));
        assertEquals(0L, MultiblockOverclockHelper.computeAverageIO(19L));
        assertEquals(1L, MultiblockOverclockHelper.computeAverageIO(20L));
        assertEquals(5L, MultiblockOverclockHelper.computeAverageIO(100L));
        assertEquals(Long.MAX_VALUE / 20L, MultiblockOverclockHelper.computeAverageIO(Long.MAX_VALUE));
    }
}
