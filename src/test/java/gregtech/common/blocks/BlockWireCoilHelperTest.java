package gregtech.common.blocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockWireCoilHelperTest {

    @Test
    void clampTierPreventsNegativeValuesAndPreservesNonNegativeTiers() {
        assertEquals(0, BlockWireCoilHelper.clampTier(Integer.MIN_VALUE));
        assertEquals(0, BlockWireCoilHelper.clampTier(-5));
        assertEquals(0, BlockWireCoilHelper.clampTier(-1));
        assertEquals(0, BlockWireCoilHelper.clampTier(0));
        assertEquals(1, BlockWireCoilHelper.clampTier(1));
        assertEquals(8, BlockWireCoilHelper.clampTier(8));
        assertEquals(Integer.MAX_VALUE, BlockWireCoilHelper.clampTier(Integer.MAX_VALUE));
    }

    @Test
    void compareTierDescendingOrdersHigherTierFirst() {
        assertTrue(BlockWireCoilHelper.compareTierDescending(5, 2) < 0);
        assertTrue(BlockWireCoilHelper.compareTierDescending(2, 5) > 0);
        assertEquals(0, BlockWireCoilHelper.compareTierDescending(3, 3));
        assertTrue(BlockWireCoilHelper.compareTierDescending(1, 0) < 0);
        assertTrue(BlockWireCoilHelper.compareTierDescending(0, 1) > 0);
        assertTrue(BlockWireCoilHelper.compareTierDescending(Integer.MAX_VALUE, Integer.MIN_VALUE) < 0);
        assertTrue(BlockWireCoilHelper.compareTierDescending(Integer.MIN_VALUE, Integer.MAX_VALUE) > 0);
    }

    @Test
    void formatModelVariantFormatsInactiveAndActiveStateStrings() {
        assertEquals("active=false,variant=cupronickel",
                BlockWireCoilHelper.formatModelVariant(false, "cupronickel"));
        assertEquals("active=true,variant=cupronickel",
                BlockWireCoilHelper.formatModelVariant(true, "cupronickel"));
        assertEquals("active=false,variant=hss_g",
                BlockWireCoilHelper.formatModelVariant(false, "hss_g"));
        assertEquals("active=true,variant=tritanium",
                BlockWireCoilHelper.formatModelVariant(true, "tritanium"));
    }

    @Test
    void smelterParallelDisplayAndPyrolyseSpeedFollowTierFormulas() {
        assertEquals(0, BlockWireCoilHelper.computeSmelterMaxParallelDisplay(0));
        assertEquals(32, BlockWireCoilHelper.computeSmelterMaxParallelDisplay(1));
        assertEquals(64, BlockWireCoilHelper.computeSmelterMaxParallelDisplay(2));
        assertEquals(128, BlockWireCoilHelper.computeSmelterMaxParallelDisplay(4));
        assertEquals(256, BlockWireCoilHelper.computeSmelterMaxParallelDisplay(8));
        assertEquals(512, BlockWireCoilHelper.computeSmelterMaxParallelDisplay(16));

        assertEquals(75, BlockWireCoilHelper.computePyrolyseSpeedPercent(0));
        assertEquals(100, BlockWireCoilHelper.computePyrolyseSpeedPercent(1));
        assertEquals(150, BlockWireCoilHelper.computePyrolyseSpeedPercent(2));
        assertEquals(200, BlockWireCoilHelper.computePyrolyseSpeedPercent(3));
        assertEquals(450, BlockWireCoilHelper.computePyrolyseSpeedPercent(8));
    }
}
