package gregtech.loaders.recipe.handlers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WireRecipeHelperTest {

    @Test
    void wireCombiningGuardsAndCompressionCircuitHandleBoundaries() {
        assertFalse(WireRecipeHelper.canDouble(-1, 5));
        assertTrue(WireRecipeHelper.canDouble(0, 5));
        assertTrue(WireRecipeHelper.canDouble(3, 5));
        assertFalse(WireRecipeHelper.canDouble(4, 5));

        assertFalse(WireRecipeHelper.canSplit(0, 5));
        assertTrue(WireRecipeHelper.canSplit(1, 5));
        assertTrue(WireRecipeHelper.canSplit(4, 5));
        assertFalse(WireRecipeHelper.canSplit(5, 5));

        assertFalse(WireRecipeHelper.canQuadruple(-1, 5));
        assertTrue(WireRecipeHelper.canQuadruple(0, 5));
        assertTrue(WireRecipeHelper.canQuadruple(2, 5));
        assertFalse(WireRecipeHelper.canQuadruple(3, 5));

        assertEquals(2, WireRecipeHelper.compressionCountAndCircuit(1));
        assertEquals(4, WireRecipeHelper.compressionCountAndCircuit(2));
        assertEquals(8, WireRecipeHelper.compressionCountAndCircuit(3));
        assertEquals(16, WireRecipeHelper.compressionCountAndCircuit(4));
        assertThrows(IllegalArgumentException.class, () -> WireRecipeHelper.compressionCountAndCircuit(0));
        assertThrows(IllegalArgumentException.class, () -> WireRecipeHelper.compressionCountAndCircuit(5));
    }

    @Test
    void rubberPlatesVoltageDurationAndLoomFluidClampOverflow() {
        assertEquals(0, WireRecipeHelper.computeRubberPlateCount(0L, 3628800L));
        assertEquals(0, WireRecipeHelper.computeRubberPlateCount(3628800L, 0L));
        assertEquals(3, WireRecipeHelper.computeRubberPlateCount(3L * 3628800L, 3628800L));
        assertEquals(Integer.MAX_VALUE, WireRecipeHelper.computeRubberPlateCount(Long.MAX_VALUE, 1L));

        assertEquals(7L, WireRecipeHelper.getVoltageMultiplier(2799, 7L, 30L));
        assertEquals(30L, WireRecipeHelper.getVoltageMultiplier(2800, 7L, 30L));

        assertEquals(1, WireRecipeHelper.computeWireDuration(0L, 2));
        assertEquals(1, WireRecipeHelper.computeWireDuration(10L, 0));
        assertEquals(60, WireRecipeHelper.computeWireDuration(20L, 3));
        assertEquals((Integer.MAX_VALUE / 3) * 3, WireRecipeHelper.computeWireDuration(Integer.MAX_VALUE / 3L, 3));
        assertEquals(Integer.MAX_VALUE, WireRecipeHelper.computeWireDuration(Integer.MAX_VALUE / 3L + 1L, 3));

        assertEquals(0, WireRecipeHelper.computeLoomFluidAmount(0, 144));
        assertEquals(0, WireRecipeHelper.computeLoomFluidAmount(2, 0));
        assertEquals(288, WireRecipeHelper.computeLoomFluidAmount(2, 144));
        assertEquals((Integer.MAX_VALUE / 144) * 144,
                WireRecipeHelper.computeLoomFluidAmount(Integer.MAX_VALUE / 144, 144));
        assertEquals(Integer.MAX_VALUE, WireRecipeHelper.computeLoomFluidAmount(Integer.MAX_VALUE / 144 + 1, 144));
    }

    @Test
    void cablePrefixDerivationInsulationAndAmountHandleEdgeCases() {
        assertNull(WireRecipeHelper.deriveCablePrefixName(null));
        assertNull(WireRecipeHelper.deriveCablePrefixName("wire"));
        assertNull(WireRecipeHelper.deriveCablePrefixName("plate"));
        assertEquals("cableGtSingle", WireRecipeHelper.deriveCablePrefixName("wireGtSingle"));

        assertEquals(1, WireRecipeHelper.getInsulationAmount("cableGtSingle"));
        assertEquals(1, WireRecipeHelper.getInsulationAmount("cableGtDouble"));
        assertEquals(2, WireRecipeHelper.getInsulationAmount("cableGtQuadruple"));
        assertEquals(3, WireRecipeHelper.getInsulationAmount("cableGtOctal"));
        assertEquals(5, WireRecipeHelper.getInsulationAmount("cableGtHex"));
        assertEquals(-1, WireRecipeHelper.getInsulationAmount("unknown"));
        assertEquals(-1, WireRecipeHelper.getInsulationAmount(null));

        assertEquals(0, WireRecipeHelper.computeCableAmount(0L, 3628800L));
        assertEquals(0, WireRecipeHelper.computeCableAmount(3628800L, 0L));
        assertEquals(1, WireRecipeHelper.computeCableAmount(1814400L, 3628800L));
        assertEquals(4, WireRecipeHelper.computeCableAmount(7257600L, 3628800L));
        assertEquals(1, WireRecipeHelper.computeCableAmount(Long.MAX_VALUE - 1L, Long.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, WireRecipeHelper.computeCableAmount(Long.MAX_VALUE, 1L));
        assertEquals(Integer.MAX_VALUE,
                WireRecipeHelper.computeCableAmount(((long) (Integer.MAX_VALUE / 2)) * 2L + 1L, 2L));
    }

    @Test
    void cableTierPredicatesAndFluidCostsRespectExactThresholds() {
        assertTrue(WireRecipeHelper.needsManualCableRecipe(1, 1));
        assertFalse(WireRecipeHelper.needsManualCableRecipe(2, 1));
        assertTrue(WireRecipeHelper.allowsRubberCovering(4, 4));
        assertFalse(WireRecipeHelper.allowsRubberCovering(5, 4));
        assertTrue(WireRecipeHelper.needsPvcFoilForRubber(4, 4));
        assertFalse(WireRecipeHelper.needsPvcFoilForRubber(3, 4));
        assertTrue(WireRecipeHelper.needsPvcFoilForSynthetic(4, 4));
        assertFalse(WireRecipeHelper.needsPvcFoilForSynthetic(3, 4));
        assertTrue(WireRecipeHelper.needsPpsFoil(6, 6));
        assertFalse(WireRecipeHelper.needsPpsFoil(5, 6));

        assertEquals(288, WireRecipeHelper.computeRubberFluid(2, 144));
        assertEquals(144, WireRecipeHelper.computeSiliconeFluid(2, 144));
        assertEquals(72, WireRecipeHelper.computeSbrFluid(2, 144));
    }
}
