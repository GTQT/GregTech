package gregtech.api.metatileentity.multiblock.ui;

import gregtech.api.GTValues;

import org.junit.jupiter.api.Test;

import static gregtech.api.metatileentity.multiblock.ui.RunSettingsPanel.adjustRowValue;
import static gregtech.api.metatileentity.multiblock.ui.RunSettingsPanel.adjustedValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RunSettingsPanelTest {

    @Test
    void serialModeDoesNotLatchManualCapToOneWhileStillAllowingReset() {
        assertEquals(0, adjustRowValue("limit", 0, 1, 0, 1, 0));
        assertEquals(0, adjustRowValue("limit", 0, -1, 0, 1, 0));
        assertEquals(0, adjustRowValue("limit", 16, 0, 0, 1, 0));
        assertEquals(2, adjustRowValue("limit", 0, 2, 0, 56, 0));
    }

    @Test
    void overclockSelectionKeepsAutomaticAndOffDistinct() {
        int automatic = -1;
        int max = GTValues.MAX_TRUE;
        int off = adjustedValue(automatic, 1, automatic, max, automatic);
        assertEquals(0, off);
        assertEquals(GTValues.LV, adjustedValue(off, 1, automatic, max, automatic));
        assertEquals(automatic, adjustedValue(off, -1, automatic, max, automatic));
        assertEquals(automatic, adjustedValue(max, 0, automatic, max, automatic));
        assertEquals(max, adjustedValue(max, 4096, automatic, max, automatic));
        assertEquals(automatic, adjustedValue(automatic, -4096, automatic, max, automatic));
    }

    @Test
    void largeParallelLimitsCanBeAdjustedFromEitherEndWithoutOverflow() {
        int automatic = 0;
        int max = Integer.MAX_VALUE;
        int first = adjustedValue(automatic, 1, 0, max, automatic);
        int last = adjustedValue(automatic, -1, 0, max, automatic);
        assertEquals(1, first);
        assertEquals(max, last);
        assertEquals(max, adjustedValue(last, 4096, 0, max, automatic));
        assertEquals(automatic, adjustedValue(first, -4096, 0, max, automatic));
        assertEquals(automatic, adjustedValue(last, 0, 0, max, automatic));
    }
}
