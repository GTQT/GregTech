package gregtech.loaders.recipe.handlers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartsRecipeHelperTest {

    @Test
    void voltageAndRotorGearThresholdsPreserveExactBoundaries() {
        assertEquals(7L, PartsRecipeHelper.getVoltageMultiplier(2800, 7L, 30L));
        assertEquals(30L, PartsRecipeHelper.getVoltageMultiplier(2801, 7L, 30L));
        assertEquals(64L, PartsRecipeHelper.getSmallGearOrRotorBaseEUt(2799));
        assertEquals(256L, PartsRecipeHelper.getSmallGearOrRotorBaseEUt(2800));
        assertEquals(256L, PartsRecipeHelper.getSmallGearOrRotorBaseEUt(4500));
    }

    @Test
    void scaledMassDurationHandlesFractionsBoundsAndOverflow() {
        assertEquals(1, PartsRecipeHelper.computeScaledMassDuration(0L, 2, 1));
        assertEquals(1, PartsRecipeHelper.computeScaledMassDuration(10L, 0, 1));
        assertEquals(1, PartsRecipeHelper.computeScaledMassDuration(10L, 2, 0));
        assertEquals(1, PartsRecipeHelper.computeScaledMassDuration(1L, 1, 2));
        assertEquals(5, PartsRecipeHelper.computeScaledMassDuration(11L, 1, 2));
        assertEquals(20, PartsRecipeHelper.computeScaledMassDuration(10L, 2, 1));
        assertEquals(25, PartsRecipeHelper.computeScaledMassDuration(10L, 5, 2));
        assertEquals((Integer.MAX_VALUE / 3) * 3,
                PartsRecipeHelper.computeScaledMassDuration(Integer.MAX_VALUE / 3L, 3, 1));
        assertEquals(Integer.MAX_VALUE,
                PartsRecipeHelper.computeScaledMassDuration((Integer.MAX_VALUE / 3L) * 2L + 1L, 3, 2));
        assertEquals(Integer.MAX_VALUE, PartsRecipeHelper.computeScaledMassDuration(Integer.MAX_VALUE, 2, 1));
        assertEquals(Integer.MAX_VALUE - 1,
                PartsRecipeHelper.computeScaledMassDuration(Integer.MAX_VALUE - 1L, 1, 1));
    }

    @Test
    void multiPlateGuardsPreventNegativeAndOutOfRangeIngotIndex() {
        assertFalse(PartsRecipeHelper.isValidPlateMultiplier(0));
        assertFalse(PartsRecipeHelper.isValidPlateMultiplier(1));
        assertTrue(PartsRecipeHelper.isValidPlateMultiplier(2));
        assertTrue(PartsRecipeHelper.isValidPlateMultiplier(9));

        assertEquals(-1, PartsRecipeHelper.multiPlateIngotPrefixIndex(1));
        assertEquals(0, PartsRecipeHelper.multiPlateIngotPrefixIndex(2));
        assertEquals(1, PartsRecipeHelper.multiPlateIngotPrefixIndex(3));
        assertEquals(2, PartsRecipeHelper.multiPlateIngotPrefixIndex(4));
        assertEquals(3, PartsRecipeHelper.multiPlateIngotPrefixIndex(5));
        assertEquals(-1, PartsRecipeHelper.multiPlateIngotPrefixIndex(6));
        assertEquals(-1, PartsRecipeHelper.multiPlateIngotPrefixIndex(9));
    }

    @Test
    void turbineAndGearSolidificationParametersMatchValues() {
        assertEquals(5, PartsRecipeHelper.turbinePlateInputCount(true));
        assertEquals(10, PartsRecipeHelper.turbinePlateInputCount(false));
        assertEquals(20, PartsRecipeHelper.gearSolidificationDuration(true));
        assertEquals(100, PartsRecipeHelper.gearSolidificationDuration(false));

        assertEquals(0, PartsRecipeHelper.gearSolidificationFluidAmount(true, 0));
        assertEquals(0, PartsRecipeHelper.gearSolidificationFluidAmount(false, -1));
        assertEquals(144, PartsRecipeHelper.gearSolidificationFluidAmount(true, 144));
        assertEquals(576, PartsRecipeHelper.gearSolidificationFluidAmount(false, 144));
        assertEquals((Integer.MAX_VALUE / 4) * 4,
                PartsRecipeHelper.gearSolidificationFluidAmount(false, Integer.MAX_VALUE / 4));
        assertEquals(Integer.MAX_VALUE,
                PartsRecipeHelper.gearSolidificationFluidAmount(false, Integer.MAX_VALUE / 4 + 1));
    }
}
