package gregtech.loaders.recipe.handlers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialRecipeHelperTest {

    @Test
    void voltageMultiplierAndMassDurationRespectBoundaries() {
        assertEquals(7L, MaterialRecipeHelper.getVoltageMultiplier(2799, 7L, 30L));
        assertEquals(30L, MaterialRecipeHelper.getVoltageMultiplier(2800, 7L, 30L));
        assertEquals(30L, MaterialRecipeHelper.getVoltageMultiplier(5400, 7L, 30L));

        assertEquals(1, MaterialRecipeHelper.computeMassDuration(0L, 4));
        assertEquals(1, MaterialRecipeHelper.computeMassDuration(-5L, 4));
        assertEquals(1, MaterialRecipeHelper.computeMassDuration(10L, 0));
        assertEquals(1, MaterialRecipeHelper.computeMassDuration(10L, -2));
        assertEquals(48, MaterialRecipeHelper.computeMassDuration(12L, 4));
        assertEquals(Integer.MAX_VALUE, MaterialRecipeHelper.computeMassDuration(Integer.MAX_VALUE / 4L + 1L, 4));
        assertEquals((Integer.MAX_VALUE / 4) * 4, MaterialRecipeHelper.computeMassDuration(Integer.MAX_VALUE / 4L, 4));
    }

    @Test
    void mixerCalculationsHandleTotalsCircuitsOverridesAndLargeThreshold() {
        assertEquals(0, MaterialRecipeHelper.computeMixerTotalAmount(null));
        assertEquals(0, MaterialRecipeHelper.computeMixerTotalAmount(new long[0]));
        assertEquals(7, MaterialRecipeHelper.computeMixerTotalAmount(new long[] { 3L, 0L, -2L, 4L }));
        assertEquals(Integer.MAX_VALUE,
                MaterialRecipeHelper.computeMixerTotalAmount(new long[] { Integer.MAX_VALUE - 1L, 10L }));

        assertFalse(MaterialRecipeHelper.useLargeMixer(6));
        assertTrue(MaterialRecipeHelper.useLargeMixer(7));

        assertEquals(14, MaterialRecipeHelper.computeMixerCircuit(14, 3));
        assertEquals(10, MaterialRecipeHelper.computeMixerCircuit(0, 0));
        assertEquals(10, MaterialRecipeHelper.computeMixerCircuit(0, 20));
        assertEquals(7, MaterialRecipeHelper.computeMixerCircuit(0, 17));
        assertEquals(250, MaterialRecipeHelper.computeMixerDuration(250, 5));
        assertEquals(100, MaterialRecipeHelper.computeMixerDuration(0, 5));
        assertEquals(500, MaterialRecipeHelper.computeMixerEUt(500, 120));
        assertEquals(120, MaterialRecipeHelper.computeMixerEUt(0, 120));
    }

    @Test
    void ebfAndGasDurationsClampMinimumAndOverflow() {
        assertEquals(420, MaterialRecipeHelper.computeEbfDuration(420, 50L, 1800));
        assertEquals(1, MaterialRecipeHelper.computeEbfDuration(0, 0L, 1800));
        assertEquals(1, MaterialRecipeHelper.computeEbfDuration(0, 50L, 0));
        assertEquals(1, MaterialRecipeHelper.computeEbfDuration(0, 1L, 10));
        assertEquals(1800, MaterialRecipeHelper.computeEbfDuration(0, 50L, 1800));
        assertEquals(2_000_000_000, MaterialRecipeHelper.computeEbfDuration(0, 1_000_000L, 100_000));
        assertEquals(Integer.MAX_VALUE, MaterialRecipeHelper.computeEbfDuration(0, 1_000_000_000L, 2000));

        assertEquals(75, MaterialRecipeHelper.computeEbfGasDuration(100, 0));
        assertEquals(67, MaterialRecipeHelper.computeEbfGasDuration(100, 1));
        assertEquals(75, MaterialRecipeHelper.computeEbfGasDuration(100, -2));
        assertEquals(1, MaterialRecipeHelper.computeEbfGasDuration(0, 0));
        assertEquals(1, MaterialRecipeHelper.computeEbfGasDuration(1, 0));
        assertEquals(1, MaterialRecipeHelper.computeEbfGasDuration(100, 12));
    }

    @Test
    void vacuumFreezerParametersAndHeliumThresholdWork() {
        assertEquals(60, MaterialRecipeHelper.computeVacuumDuration(-1, 20L));
        assertEquals(1, MaterialRecipeHelper.computeVacuumDuration(0, 20L));
        assertEquals(95, MaterialRecipeHelper.computeVacuumDuration(95, 20L));
        assertEquals(120, MaterialRecipeHelper.computeVacuumEUt(-1, 120));
        assertEquals(480, MaterialRecipeHelper.computeVacuumEUt(480, 120));
        assertFalse(MaterialRecipeHelper.requiresLiquidHelium(4999));
        assertTrue(MaterialRecipeHelper.requiresLiquidHelium(5000));
    }

    @Test
    void blockItemFluidCountsAndHandCraftingRespectLimits() {
        assertEquals(0, MaterialRecipeHelper.computeBlockItemCount(0L, 3628800L));
        assertEquals(0, MaterialRecipeHelper.computeBlockItemCount(3628800L, 0L));
        assertEquals(9, MaterialRecipeHelper.computeBlockItemCount(9L * 3628800L, 3628800L));
        assertEquals(Integer.MAX_VALUE, MaterialRecipeHelper.computeBlockItemCount(Long.MAX_VALUE, 1L));

        assertEquals(0, MaterialRecipeHelper.computeBlockFluidAmount(0L, 144L, 3628800L));
        assertEquals(0, MaterialRecipeHelper.computeBlockFluidAmount(3628800L, 0L, 3628800L));
        assertEquals(0, MaterialRecipeHelper.computeBlockFluidAmount(3628800L, 144L, 0L));
        assertEquals(1296, MaterialRecipeHelper.computeBlockFluidAmount(9L * 3628800L, 144L, 3628800L));
        assertEquals(72, MaterialRecipeHelper.computeBlockFluidAmount(1814400L, 144L, 3628800L));
        assertEquals(72, MaterialRecipeHelper.computeBlockFluidAmount(Long.MAX_VALUE / 2L, 144L, Long.MAX_VALUE));
        assertEquals(1, MaterialRecipeHelper.computeBlockFluidAmount(Long.MAX_VALUE / 2L, 3L, Long.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE,
                MaterialRecipeHelper.computeBlockFluidAmount(3_000_000_000L, 1L << 32, 1L));
        assertEquals(Integer.MAX_VALUE,
                MaterialRecipeHelper.computeBlockFluidAmount((Integer.MAX_VALUE / 144L) * 10L + 9L, 144L, 10L));

        assertTrue(MaterialRecipeHelper.allowHandCrafting(3, 3, false, false));
        assertFalse(MaterialRecipeHelper.allowHandCrafting(4, 3, false, false));
        assertFalse(MaterialRecipeHelper.allowHandCrafting(2, 3, true, false));
        assertFalse(MaterialRecipeHelper.allowHandCrafting(2, 3, false, true));
    }
}
