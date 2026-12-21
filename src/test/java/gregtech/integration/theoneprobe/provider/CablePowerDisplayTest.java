package gregtech.integration.theoneprobe.provider;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CablePowerDisplayTest {

    @Test
    void preservesDisplayValuesLargerThanAnInteger() {
        long voltage = 1L << 29;

        assertEquals(1L << 32, CablePowerDisplay.toWholeWatts(voltage, 8));
        assertEquals(0L, CablePowerDisplay.toWholeWatts(voltage, 0));
        assertEquals(12L, CablePowerDisplay.toWholeWatts(5, 2.5));
        assertEquals(Long.MAX_VALUE, CablePowerDisplay.toWholeWatts(Long.MAX_VALUE, 16));
    }

    @Test
    void rejectsNegativeAndNanInputsInsteadOfMultiplyingNegativesPositive() {
        assertEquals(0L, CablePowerDisplay.toWholeWatts(-32.0D, -4.0D));
        assertEquals(0L, CablePowerDisplay.toWholeWatts(-32.0D, 4.0D));
        assertEquals(0L, CablePowerDisplay.toWholeWatts(32.0D, -4.0D));
        assertEquals(0L, CablePowerDisplay.toWholeWatts(Double.NaN, 4.0D));
        assertEquals(0L, CablePowerDisplay.toWholeWatts(32.0D, Double.NaN));
        assertEquals(0L, CablePowerDisplay.toWholeWatts(0.0D, 16.0D));
    }

    @Property
    void wholeWattsIsAlwaysNonNegative(@ForAll double voltage, @ForAll double amperage) {
        long watts = CablePowerDisplay.toWholeWatts(voltage, amperage);
        assertTrue(watts >= 0L);
        if (Double.isNaN(voltage) || Double.isNaN(amperage) || voltage <= 0.0D || amperage <= 0.0D) {
            assertEquals(0L, watts);
        }
    }
}
