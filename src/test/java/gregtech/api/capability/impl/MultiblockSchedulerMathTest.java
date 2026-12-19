package gregtech.api.capability.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MultiblockSchedulerMathTest {

    @Test
    void saturatingOperationCountClampsNegativeAndOverflow() {
        assertEquals(0, MultiblockSchedulerMath.saturatingOperationCount(Long.MIN_VALUE));
        assertEquals(0, MultiblockSchedulerMath.saturatingOperationCount(-5L));
        assertEquals(0, MultiblockSchedulerMath.saturatingOperationCount(0L));
        assertEquals(42, MultiblockSchedulerMath.saturatingOperationCount(42L));
        assertEquals(Integer.MAX_VALUE, MultiblockSchedulerMath.saturatingOperationCount(Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, MultiblockSchedulerMath.saturatingOperationCount(Integer.MAX_VALUE + 1L));
    }

    @Test
    void saturatingMultiplyFixesNegativeAndMinValueDivMinusOne() {
        assertEquals(-2L, MultiblockSchedulerMath.saturatingMultiply(1L, -2));
        assertEquals(2L, MultiblockSchedulerMath.saturatingMultiply(-1L, -2));
        assertEquals(Long.MAX_VALUE, MultiblockSchedulerMath.saturatingMultiply(Long.MIN_VALUE, -1));
        assertEquals(-Long.MAX_VALUE, MultiblockSchedulerMath.saturatingMultiply(Long.MAX_VALUE, -1));
        assertEquals(Long.MIN_VALUE, MultiblockSchedulerMath.saturatingMultiply(Long.MAX_VALUE, -2));
        assertEquals(Long.MAX_VALUE, MultiblockSchedulerMath.saturatingMultiply(Long.MIN_VALUE, Integer.MIN_VALUE));
        assertEquals(0L, MultiblockSchedulerMath.saturatingMultiply(Long.MAX_VALUE, 0));
    }

    @Test
    void totalPowerBudgetRejectsNonPositiveAndSaturates() {
        assertEquals(0L, MultiblockSchedulerMath.totalPowerBudget(0L, 4L));
        assertEquals(0L, MultiblockSchedulerMath.totalPowerBudget(-32L, 4L));
        assertEquals(0L, MultiblockSchedulerMath.totalPowerBudget(32L, 0L));
        assertEquals(0L, MultiblockSchedulerMath.totalPowerBudget(32L, -2L));
        assertEquals(512L, MultiblockSchedulerMath.totalPowerBudget(128L, 4L));
        assertEquals(Long.MAX_VALUE, MultiblockSchedulerMath.totalPowerBudget(Long.MAX_VALUE / 2L + 1L, 4L));
    }

    @Test
    void allocateInputParallelHandlesZeroBudgetPowerAndPerSlotCap() {
        assertEquals(0, MultiblockSchedulerMath.allocateInputParallel(0, 8, 0, 1000L, 100L, true));
        assertEquals(0, MultiblockSchedulerMath.allocateInputParallel(8, 0, 0, 1000L, 100L, true));
        assertEquals(0, MultiblockSchedulerMath.allocateInputParallel(8, 8, 0, 99L, 100L, true));
        assertEquals(3, MultiblockSchedulerMath.allocateInputParallel(8, 8, 0, 350L, 100L, true));
        assertEquals(2, MultiblockSchedulerMath.allocateInputParallel(8, 8, 2, 350L, 100L, true));
        assertEquals(4, MultiblockSchedulerMath.allocateInputParallel(4, 8, 0, 0L, 0L, true));
        assertEquals(4, MultiblockSchedulerMath.allocateInputParallel(4, 8, 0, 50L, 100L, false));
        assertEquals(3, MultiblockSchedulerMath.allocateInputParallel(4, 8, 3, 50L, 100L, false));
    }

    @Test
    void shrinkParallelAndRecomputeOverclockedEUtStayWithinPowerBudget() {
        assertEquals(0, MultiblockSchedulerMath.shrinkParallelForPowerBudget(0, 100L, 500L));
        assertEquals(0, MultiblockSchedulerMath.shrinkParallelForPowerBudget(4, 100L, 0L));
        assertEquals(0, MultiblockSchedulerMath.shrinkParallelForPowerBudget(4, 100L, 50L));
        assertEquals(2, MultiblockSchedulerMath.shrinkParallelForPowerBudget(4, 100L, 250L));
        assertEquals(4, MultiblockSchedulerMath.shrinkParallelForPowerBudget(4, 0L, 500L));

        assertEquals(0L, MultiblockSchedulerMath.recomputeOverclockedEUt(400L, 4, 0, 1, 250L));
        assertEquals(200L, MultiblockSchedulerMath.recomputeOverclockedEUt(400L, 4, 2, 1, 250L));
        assertEquals(100L, MultiblockSchedulerMath.recomputeOverclockedEUt(200L, 4, 2, 2, 250L));
        assertEquals(67L, MultiblockSchedulerMath.recomputeOverclockedEUt(100L, 3, 2, 1, 100L));
        assertEquals(8L, MultiblockSchedulerMath.recomputeOverclockedEUt(11L, 3, 2, 1, 100L));
        assertEquals(1L, MultiblockSchedulerMath.recomputeOverclockedEUt(2L, 4, 1, 1, 10L));
        assertEquals(150L, MultiblockSchedulerMath.recomputeOverclockedEUt(400L, 4, 4, 1, 150L));
    }

    @Test
    void checkedParallelAmountAndPostOverclockDurationGuardOverflow() {
        assertEquals(0, MultiblockSchedulerMath.checkedParallelAmount(0, 10));
        assertEquals(128, MultiblockSchedulerMath.checkedParallelAmount(16, 8));
        assertThrows(IllegalArgumentException.class, () -> MultiblockSchedulerMath.checkedParallelAmount(-1, 2));
        assertThrows(IllegalArgumentException.class, () -> MultiblockSchedulerMath.checkedParallelAmount(2, -1));
        assertThrows(ArithmeticException.class,
                () -> MultiblockSchedulerMath.checkedParallelAmount(Integer.MAX_VALUE, 2));

        assertEquals(1, MultiblockSchedulerMath.clampPostOverclockDuration(0, 2));
        assertEquals(1, MultiblockSchedulerMath.clampPostOverclockDuration(-5, 2));
        assertEquals(100, MultiblockSchedulerMath.clampPostOverclockDuration(100, 0));
        assertEquals(110, MultiblockSchedulerMath.clampPostOverclockDuration(100, 1));
        assertEquals(16, MultiblockSchedulerMath.clampPostOverclockDuration(15, 1));
        assertEquals(Integer.MAX_VALUE, MultiblockSchedulerMath.clampPostOverclockDuration(2_000_000_000, 5));
    }
}
