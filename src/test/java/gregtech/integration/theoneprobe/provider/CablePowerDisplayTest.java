package gregtech.integration.theoneprobe.provider;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CablePowerDisplayTest {

    @Test
    void preservesDisplayValuesLargerThanAnInteger() {
        long voltage = 1L << 29;

        assertEquals(1L << 32, CablePowerDisplay.toWholeWatts(voltage, 8));
        assertEquals(0L, CablePowerDisplay.toWholeWatts(voltage, 0));
        assertEquals(12L, CablePowerDisplay.toWholeWatts(5, 2.5));
        assertEquals(Long.MAX_VALUE, CablePowerDisplay.toWholeWatts(Long.MAX_VALUE, 16));
    }
}
