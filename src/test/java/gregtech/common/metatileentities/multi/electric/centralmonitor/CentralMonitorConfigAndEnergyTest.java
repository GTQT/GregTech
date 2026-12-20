package gregtech.common.metatileentities.multi.electric.centralmonitor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CentralMonitorConfigAndEnergyTest {

    @Test
    void sanitizeConfigSlotAcceptsNonNegativeAndRejectsNegative() {
        assertEquals(0, CentralMonitorHelper.sanitizeConfigSlot(0, 3));
        assertEquals(7, CentralMonitorHelper.sanitizeConfigSlot(7, 3));
        assertEquals(Integer.MAX_VALUE, CentralMonitorHelper.sanitizeConfigSlot(Integer.MAX_VALUE, 3));
        assertEquals(3, CentralMonitorHelper.sanitizeConfigSlot(-1, 3));
        assertEquals(3, CentralMonitorHelper.sanitizeConfigSlot(Integer.MIN_VALUE, 3));
        assertEquals(0, CentralMonitorHelper.sanitizeConfigSlot(-1, 0));
        assertEquals(0, CentralMonitorHelper.sanitizeConfigSlot(-5, -2));
        assertEquals(0, CentralMonitorHelper.sanitizeConfigSlot(Integer.MIN_VALUE, Integer.MIN_VALUE));
        assertEquals(4, CentralMonitorHelper.sanitizeConfigSlot(4, -2));
    }

    @Test
    void sanitizeConfigScaleAcceptsInclusiveRangeAndRejectsInvalid() {
        assertEquals(1.0f, CentralMonitorHelper.sanitizeConfigScale(1.0f, 3.0f));
        assertEquals(4.5f, CentralMonitorHelper.sanitizeConfigScale(4.5f, 3.0f));
        assertEquals(8.0f, CentralMonitorHelper.sanitizeConfigScale(8.0f, 3.0f));
        float[] invalidRequests = {
                0.9999f, 8.0001f, 0.0f, -0.0f, -2.0f,
                Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY
        };
        for (float invalid : invalidRequests) {
            assertEquals(3.0f, CentralMonitorHelper.sanitizeConfigScale(invalid, 3.0f), Float.toString(invalid));
        }
    }

    @Test
    void sanitizeConfigScaleFallsBackToMinimumWhenCurrentIsInvalid() {
        float[] invalidCurrents = {
                0.0f, 0.5f, 8.5f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY
        };
        for (float current : invalidCurrents) {
            assertEquals(1.0f, CentralMonitorHelper.sanitizeConfigScale(0.5f, current));
            assertEquals(1.0f, CentralMonitorHelper.sanitizeConfigScale(Float.NaN, current));
            assertEquals(2.5f, CentralMonitorHelper.sanitizeConfigScale(2.5f, current));
        }
        assertEquals(1.0f, CentralMonitorHelper.sanitizeConfigScale(9.0f, 1.0f));
        assertEquals(8.0f, CentralMonitorHelper.sanitizeConfigScale(9.0f, 8.0f));
    }

    @Test
    void sanitizeConfigFieldsAreIndependentWhenOtherFieldChanges() {
        int currentSlot = 2;
        float currentScale = 3.5f;
        assertEquals(2, CentralMonitorHelper.sanitizeConfigSlot(-5, currentSlot));
        assertEquals(3.5f, CentralMonitorHelper.sanitizeConfigScale(9.0f, currentScale));
        assertEquals(5, CentralMonitorHelper.sanitizeConfigSlot(5, currentSlot));
        assertEquals(3.5f, CentralMonitorHelper.sanitizeConfigScale(0.0f, currentScale));
        assertEquals(2, CentralMonitorHelper.sanitizeConfigSlot(-1, currentSlot));
        assertEquals(6.0f, CentralMonitorHelper.sanitizeConfigScale(6.0f, currentScale));
        assertEquals(0, CentralMonitorHelper.sanitizeConfigSlot(0, currentSlot));
        assertEquals(1.0f, CentralMonitorHelper.sanitizeConfigScale(1.0f, currentScale));
    }

    @Test
    void clampModeOrdinalClampsOutOfRangeAndRejectsNonPositiveCount() {
        assertEquals(0, CentralMonitorHelper.clampModeOrdinal(Integer.MIN_VALUE, 5));
        assertEquals(0, CentralMonitorHelper.clampModeOrdinal(-1, 5));
        assertEquals(0, CentralMonitorHelper.clampModeOrdinal(0, 5));
        assertEquals(2, CentralMonitorHelper.clampModeOrdinal(2, 5));
        assertEquals(4, CentralMonitorHelper.clampModeOrdinal(4, 5));
        assertEquals(4, CentralMonitorHelper.clampModeOrdinal(5, 5));
        assertEquals(4, CentralMonitorHelper.clampModeOrdinal(127, 5));
        assertEquals(4, CentralMonitorHelper.clampModeOrdinal(Integer.MAX_VALUE, 5));
        assertEquals(0, CentralMonitorHelper.clampModeOrdinal(-1, 1));
        assertEquals(0, CentralMonitorHelper.clampModeOrdinal(1, 1));
        assertThrows(IllegalArgumentException.class, () -> CentralMonitorHelper.clampModeOrdinal(0, 0));
        assertThrows(IllegalArgumentException.class, () -> CentralMonitorHelper.clampModeOrdinal(0, -3));
    }

    @Test
    void resolvePreviewHeightHonorsInclusiveBoundsAndFallback() {
        assertEquals(2, CentralMonitorHelper.resolvePreviewHeight(2, 5));
        assertEquals(6, CentralMonitorHelper.resolvePreviewHeight(6, 3));
        assertEquals(9, CentralMonitorHelper.resolvePreviewHeight(9, 5));
        assertEquals(3, CentralMonitorHelper.resolvePreviewHeight(1, 3));
        assertEquals(3, CentralMonitorHelper.resolvePreviewHeight(0, 3));
        assertEquals(7, CentralMonitorHelper.resolvePreviewHeight(-4, 7));
        assertEquals(3, CentralMonitorHelper.resolvePreviewHeight(10, 3));
        assertEquals(7, CentralMonitorHelper.resolvePreviewHeight(Integer.MAX_VALUE, 7));
        assertEquals(4, CentralMonitorHelper.resolvePreviewHeight(Integer.MIN_VALUE, 4));
    }

    @Test
    void computeMonitorEnergyCostHandlesZeroNegativeNormalAndOverflow() {
        assertEquals(0L, CentralMonitorHelper.computeMonitorEnergyCost(0L, 10));
        assertEquals(0L, CentralMonitorHelper.computeMonitorEnergyCost(-8L, 10));
        assertEquals(0L, CentralMonitorHelper.computeMonitorEnergyCost(8L, 0));
        assertEquals(0L, CentralMonitorHelper.computeMonitorEnergyCost(8L, -4));
        assertEquals(96L, CentralMonitorHelper.computeMonitorEnergyCost(8L, 12));
        long halfMax = Long.MAX_VALUE / 2L;
        assertEquals(halfMax * 2L, CentralMonitorHelper.computeMonitorEnergyCost(halfMax, 2));
        assertEquals(Long.MAX_VALUE, CentralMonitorHelper.computeMonitorEnergyCost(halfMax + 1L, 2));
        assertEquals(Long.MAX_VALUE, CentralMonitorHelper.computeMonitorEnergyCost(Long.MAX_VALUE, Integer.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, CentralMonitorHelper.computeMonitorEnergyCost(Long.MAX_VALUE, 1));
    }
}
