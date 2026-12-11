package gregtech.common.metatileentities.multi.electric.godforge.util;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GodforgeMachineMathTest {

    @Test
    void fuelFormulasMatchTheSelectedFuelAndApplyTheDiscount() {
        assertEquals(600 * Math.pow(1.15, 2), GodforgeMath.calculateFuelConsumption(2, 0, false), 1e-9);
        assertEquals(3.2 * Math.pow(1.08, 2), GodforgeMath.calculateFuelConsumption(2, 1, true), 1e-9);
        assertEquals(4, GodforgeMath.calculateFuelConsumption(100, 2, false), 1e-9);
        assertEquals(3.2, GodforgeMath.calculateFuelConsumption(100, 2, true), 1e-9);
        assertTrue(GodforgeMath.calculateFuelConsumption(Integer.MAX_VALUE, 0, false) > 0);
        assertEquals(1, GodforgeMath.calculateStartupFuelConsumption(0));
        assertEquals(30, GodforgeMath.calculateStartupFuelConsumption(1));
        assertEquals(Integer.MAX_VALUE, GodforgeMath.calculateStartupFuelConsumption(Integer.MAX_VALUE));
    }

    @Property
    void compressedFuelFactorNeverDecreases(@ForAll @IntRange(min = 1, max = Integer.MAX_VALUE - 1) int fuelFactor) {
        int current = GodforgeMath.calculateEffectiveFuelFactor(fuelFactor);
        int next = GodforgeMath.calculateEffectiveFuelFactor(fuelFactor + 1);
        assertTrue(current > 0 && current <= fuelFactor);
        assertTrue(next >= current);
    }

    @Test
    void batteryDiscountUsesCapacityAndModuleType() {
        assertEquals(1, GodforgeMath.calculateBatteryFillDiscount(1, 0, false));
        assertEquals(1, GodforgeMath.calculateBatteryFillDiscount(0, 100, false));
        assertEquals(1, GodforgeMath.calculateBatteryFillDiscount(-1, 100, true));
        assertEquals(1, GodforgeMath.calculateBatteryFillDiscount(120, 100, true));
        assertEquals(0.85, GodforgeMath.calculateBatteryFillDiscount(50, 100, true), 1e-9);
        assertEquals(0.90, GodforgeMath.calculateBatteryFillDiscount(50, 100, false), 1e-9);
    }
}
