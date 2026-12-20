package gregtech.api.util;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferValidationTest {

    @Test
    void fillRangeClampAndTransferAmountCoverBoundaries() {
        assertTrue(GTTransferValidation.isOutOfRangeFill(-1, 100));
        assertFalse(GTTransferValidation.isOutOfRangeFill(0, 100));
        assertFalse(GTTransferValidation.isOutOfRangeFill(100, 100));
        assertTrue(GTTransferValidation.isOutOfRangeFill(101, 100));
        assertEquals(0, GTTransferValidation.clampFilledAmount(-5, 100));
        assertEquals(42, GTTransferValidation.clampFilledAmount(42, 100));
        assertEquals(100, GTTransferValidation.clampFilledAmount(150, 100));
        assertEquals(30, GTTransferValidation.computeTransferAmount(50, 30, 80));
        assertEquals(20, GTTransferValidation.computeTransferAmount(50, 30, 20));
        assertEquals(15, GTTransferValidation.computeTransferAmount(15, 30, 80));
    }

    @Test
    void remainderContractAndSingleTankDeltaRejectInvalidTransitions() {
        assertFalse(GTTransferValidation.isRemainderContractViolated(10, true, 10));
        assertTrue(GTTransferValidation.isRemainderContractViolated(10, false, 5));
        assertTrue(GTTransferValidation.isRemainderContractViolated(10, true, 11));
        assertTrue(GTTransferValidation.validateSingleTankDelta(100, 150, true, true, 50));
        assertFalse(GTTransferValidation.validateSingleTankDelta(100, 150, false, true, 50));
        assertFalse(GTTransferValidation.validateSingleTankDelta(100, 90, true, true, 50));
        assertFalse(GTTransferValidation.validateSingleTankDelta(100, 150, true, false, 50));
        assertFalse(GTTransferValidation.validateSingleTankDelta(100, 100, true, true, 0));
        assertTrue(GTTransferValidation.validateSingleTankDelta(0, 50, false, true, 50));
        assertFalse(GTTransferValidation.validateSingleTankDelta(0, 50, false, false, 50));
        assertFalse(GTTransferValidation.validateSingleTankDelta(0, 0, false, false, 0));
        assertFalse(GTTransferValidation.validateSingleTankDelta(0, 40, false, true, 50));
    }

    @Property
    void clampFilledAmountStaysWithinZeroAndMax(@ForAll int raw, @ForAll @IntRange(min = 0, max = 100_000) int max) {
        int clamped = GTTransferValidation.clampFilledAmount(raw, max);
        assertTrue(clamped >= 0 && clamped <= max);
        assertEquals(clamped != raw, GTTransferValidation.isOutOfRangeFill(raw, max));
    }
}
