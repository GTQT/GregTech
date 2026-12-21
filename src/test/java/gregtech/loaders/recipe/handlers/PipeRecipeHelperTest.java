package gregtech.loaders.recipe.handlers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PipeRecipeHelperTest {

    @Test
    void voltageAndRestrictivePipeNameMappingCoverAllVariants() {
        assertEquals(7L, PipeRecipeHelper.getVoltageMultiplier(2799, 7L, 30L));
        assertEquals(30L, PipeRecipeHelper.getVoltageMultiplier(2800, 7L, 30L));

        assertEquals("pipeSmallItem", PipeRecipeHelper.resolveUnrestrictivePipeName("pipeSmallRestrictive"));
        assertEquals("pipeNormalItem", PipeRecipeHelper.resolveUnrestrictivePipeName("pipeNormalRestrictive"));
        assertEquals("pipeLargeItem", PipeRecipeHelper.resolveUnrestrictivePipeName("pipeLargeRestrictive"));
        assertEquals("pipeHugeItem", PipeRecipeHelper.resolveUnrestrictivePipeName("pipeHugeRestrictive"));
        assertNull(PipeRecipeHelper.resolveUnrestrictivePipeName("pipeTinyItem"));
        assertNull(PipeRecipeHelper.resolveUnrestrictivePipeName(null));
    }

    @Test
    void ingotCountAndFluidAmountCoverAllSizesOverflowAndValidation() {
        int[] expectedIngots = { 1, 1, 3, 6, 12 };
        int[] expectedFluids = { 72, 144, 432, 864, 1728 };
        for (int size = 0; size <= 4; size++) {
            assertEquals(expectedIngots[size], PipeRecipeHelper.getIngotCount(size));
            assertEquals(expectedFluids[size], PipeRecipeHelper.getFluidAmount(size, 144));
        }
        assertEquals(Integer.MAX_VALUE, PipeRecipeHelper.getFluidAmount(PipeRecipeHelper.SIZE_NORMAL, Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, PipeRecipeHelper.getFluidAmount(PipeRecipeHelper.SIZE_LARGE, Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, PipeRecipeHelper.getFluidAmount(PipeRecipeHelper.SIZE_HUGE, Integer.MAX_VALUE));
        assertEquals((Integer.MAX_VALUE / 3) * 3,
                PipeRecipeHelper.getFluidAmount(PipeRecipeHelper.SIZE_NORMAL, Integer.MAX_VALUE / 3));
        assertEquals((Integer.MAX_VALUE / 6) * 6,
                PipeRecipeHelper.getFluidAmount(PipeRecipeHelper.SIZE_LARGE, Integer.MAX_VALUE / 6));
        assertEquals((Integer.MAX_VALUE / 12) * 12,
                PipeRecipeHelper.getFluidAmount(PipeRecipeHelper.SIZE_HUGE, Integer.MAX_VALUE / 12));
        assertThrows(IllegalArgumentException.class, () -> PipeRecipeHelper.getIngotCount(-1));
        assertThrows(IllegalArgumentException.class, () -> PipeRecipeHelper.getIngotCount(5));
        assertThrows(IllegalArgumentException.class, () -> PipeRecipeHelper.getFluidAmount(0, 0));
        assertThrows(IllegalArgumentException.class, () -> PipeRecipeHelper.getFluidAmount(5, 144));
    }

    @Test
    void extruderAndSolidificationDurationsHandleAllSizesZeroAndOverflow() {
        assertEquals(1, PipeRecipeHelper.computeExtruderDuration(0L, PipeRecipeHelper.SIZE_NORMAL));
        assertEquals(10, PipeRecipeHelper.computeExtruderDuration(10L, PipeRecipeHelper.SIZE_TINY));
        assertEquals(10, PipeRecipeHelper.computeExtruderDuration(10L, PipeRecipeHelper.SIZE_SMALL));
        assertEquals(30, PipeRecipeHelper.computeExtruderDuration(10L, PipeRecipeHelper.SIZE_NORMAL));
        assertEquals(60, PipeRecipeHelper.computeExtruderDuration(10L, PipeRecipeHelper.SIZE_LARGE));
        assertEquals(240, PipeRecipeHelper.computeExtruderDuration(10L, PipeRecipeHelper.SIZE_HUGE));
        assertEquals(Integer.MAX_VALUE,
                PipeRecipeHelper.computeExtruderDuration(Integer.MAX_VALUE / 24L + 1L, PipeRecipeHelper.SIZE_HUGE));
        assertEquals((Integer.MAX_VALUE / 24) * 24,
                PipeRecipeHelper.computeExtruderDuration(Integer.MAX_VALUE / 24L, PipeRecipeHelper.SIZE_HUGE));
        assertThrows(IllegalArgumentException.class, () -> PipeRecipeHelper.computeExtruderDuration(10L, 9));

        assertEquals(1, PipeRecipeHelper.computeSolidificationDuration(0L, PipeRecipeHelper.SIZE_SMALL));
        assertEquals(1, PipeRecipeHelper.computeSolidificationDuration(1L, PipeRecipeHelper.SIZE_TINY));
        assertEquals(47, PipeRecipeHelper.computeSolidificationDuration(100L, PipeRecipeHelper.SIZE_TINY));
        assertEquals(95, PipeRecipeHelper.computeSolidificationDuration(100L, PipeRecipeHelper.SIZE_SMALL));
        assertEquals(285, PipeRecipeHelper.computeSolidificationDuration(100L, PipeRecipeHelper.SIZE_NORMAL));
        assertEquals(570, PipeRecipeHelper.computeSolidificationDuration(100L, PipeRecipeHelper.SIZE_LARGE));
        assertEquals(2280, PipeRecipeHelper.computeSolidificationDuration(100L, PipeRecipeHelper.SIZE_HUGE));
        assertEquals(Integer.MAX_VALUE,
                PipeRecipeHelper.computeSolidificationDuration(Integer.MAX_VALUE, PipeRecipeHelper.SIZE_NORMAL));
        assertThrows(IllegalArgumentException.class, () -> PipeRecipeHelper.computeSolidificationDuration(10L, -1));
    }

    @Test
    void woodenPipeGlueCircuitAndAssemblerDurationCoverAllSizes() {
        int[] expectedGlue = { 10, 10, 20, 50, 100 };
        int[] expectedCircuits = { 18, 12, 6, 2, 24 };
        int[] expectedDurations = { 200, 200, 200, 100, 100 };
        for (int size = 0; size <= 4; size++) {
            assertEquals(expectedGlue[size], PipeRecipeHelper.getWoodGlueAmount(size));
            assertEquals(expectedCircuits[size], PipeRecipeHelper.getWoodCircuitMeta(size));
            assertEquals(expectedDurations[size], PipeRecipeHelper.getWoodAssemblerDuration(size));
        }
        assertThrows(IllegalArgumentException.class, () -> PipeRecipeHelper.getWoodGlueAmount(5));
        assertThrows(IllegalArgumentException.class, () -> PipeRecipeHelper.getWoodCircuitMeta(5));
        assertThrows(IllegalArgumentException.class, () -> PipeRecipeHelper.getWoodAssemblerDuration(5));
    }
}
