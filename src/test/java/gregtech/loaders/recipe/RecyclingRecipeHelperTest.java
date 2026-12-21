package gregtech.loaders.recipe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecyclingRecipeHelperTest {

    @Test
    void crushingPrefixMatchingCoversFamiliesExactNamesAndRejections() {
        assertFalse(RecyclingRecipeHelper.isCrushingPrefixName(null));
        assertFalse(RecyclingRecipeHelper.isCrushingPrefixName(""));
        assertFalse(RecyclingRecipeHelper.isCrushingPrefixName("ore"));
        assertFalse(RecyclingRecipeHelper.isCrushingPrefixName("crushed"));

        String[] matched = {
                "toolHeadPickaxe", "gemExquisite", "cableGtHex", "wireGtSingle", "pipeLargeItem",
                "ingot", "ingotDouble", "ingotTriple", "ingotQuadruple", "ingotQuintuple",
                "stick", "plateCurved", "plate", "plateDouble", "plateTriple", "plateQuadruple",
                "plateQuintuple", "plateDense", "plank", "ring", "stickLong", "foil", "bolt",
                "screw", "nugget", "gearSmall", "gear", "frameGt", "spring", "springSmall",
                "block", "wireFine", "rotor", "lens", "turbineBlade", "round", "dust"
        };
        for (String name : matched) {
            assertTrue(RecyclingRecipeHelper.isCrushingPrefixName(name), name);
        }
    }

    @Test
    void arcSmeltingIgnoreAndSingleComponentGuardsCoverAllFlags() {
        assertFalse(RecyclingRecipeHelper.shouldIgnoreArcSmelting("plate", false, false));
        assertTrue(RecyclingRecipeHelper.shouldIgnoreArcSmelting("ingot", false, true));
        assertTrue(RecyclingRecipeHelper.shouldIgnoreArcSmelting("ingot", true, false));
        assertFalse(RecyclingRecipeHelper.shouldIgnoreArcSmelting("ingot", true, true));
        assertTrue(RecyclingRecipeHelper.shouldIgnoreArcSmelting("gem", false, false));
        assertTrue(RecyclingRecipeHelper.shouldIgnoreArcSmelting("nugget", true, false));
        assertFalse(RecyclingRecipeHelper.shouldIgnoreArcSmelting("nugget", true, true));

        assertTrue(RecyclingRecipeHelper.shouldSkipSingleComponentArc(false, false, false));
        assertTrue(RecyclingRecipeHelper.shouldSkipSingleComponentArc(true, true, false));
        assertTrue(RecyclingRecipeHelper.shouldSkipSingleComponentArc(true, false, true));
        assertFalse(RecyclingRecipeHelper.shouldSkipSingleComponentArc(true, false, false));
    }

    @Test
    void arcSmeltRuleSelectionAndAmountDivisorsCoverEveryOutcome() {
        assertEquals(RecyclingRecipeHelper.ARC_ASH_DIV_16,
                RecyclingRecipeHelper.selectArcSmeltRule(true, true, true, true, true, true, true));
        assertEquals(RecyclingRecipeHelper.ARC_ASH_DIV_8,
                RecyclingRecipeHelper.selectArcSmeltRule(false, true, true, false, false, false, false));
        assertEquals(RecyclingRecipeHelper.ARC_ASH_DIV_8,
                RecyclingRecipeHelper.selectArcSmeltRule(false, false, true, true, true, false, false));
        assertEquals(RecyclingRecipeHelper.ARC_CARBON_DIV_8,
                RecyclingRecipeHelper.selectArcSmeltRule(false, false, true, false, true, false, false));
        assertEquals(RecyclingRecipeHelper.ARC_DARK_ASH_DIV_8,
                RecyclingRecipeHelper.selectArcSmeltRule(false, false, true, false, false, false, false));
        assertEquals(RecyclingRecipeHelper.ARC_NONE,
                RecyclingRecipeHelper.selectArcSmeltRule(false, false, false, false, false, true, true));
        assertEquals(RecyclingRecipeHelper.ARC_TARGET,
                RecyclingRecipeHelper.selectArcSmeltRule(false, false, false, false, false, false, true));
        assertEquals(RecyclingRecipeHelper.ARC_SELF,
                RecyclingRecipeHelper.selectArcSmeltRule(false, false, false, false, false, false, false));

        assertEquals(0L, RecyclingRecipeHelper.computeArcSmeltAmount(RecyclingRecipeHelper.ARC_SELF, 0L));
        assertEquals(0L, RecyclingRecipeHelper.computeArcSmeltAmount(RecyclingRecipeHelper.ARC_NONE, 160L));
        assertEquals(10L, RecyclingRecipeHelper.computeArcSmeltAmount(RecyclingRecipeHelper.ARC_ASH_DIV_16, 160L));
        assertEquals(20L, RecyclingRecipeHelper.computeArcSmeltAmount(RecyclingRecipeHelper.ARC_ASH_DIV_8, 160L));
        assertEquals(20L, RecyclingRecipeHelper.computeArcSmeltAmount(RecyclingRecipeHelper.ARC_CARBON_DIV_8, 160L));
        assertEquals(20L, RecyclingRecipeHelper.computeArcSmeltAmount(RecyclingRecipeHelper.ARC_DARK_ASH_DIV_8, 160L));
        assertEquals(160L, RecyclingRecipeHelper.computeArcSmeltAmount(RecyclingRecipeHelper.ARC_TARGET, 160L));
    }

    @Test
    void voltageDurationAccumulationAndExtractorFluidPreventOverflow() {
        assertEquals(1, RecyclingRecipeHelper.computeVoltageMultiplier(0));
        assertEquals(4, RecyclingRecipeHelper.computeVoltageMultiplier(1));
        assertEquals(4, RecyclingRecipeHelper.computeVoltageMultiplier(1999));
        assertEquals(16, RecyclingRecipeHelper.computeVoltageMultiplier(2000));

        assertEquals(1, RecyclingRecipeHelper.computeRecyclingDuration(0L, 100L));
        assertEquals(1, RecyclingRecipeHelper.computeRecyclingDuration(100L, 0L));
        assertEquals(1, RecyclingRecipeHelper.computeRecyclingDuration(50L, 100L));
        assertEquals(5, RecyclingRecipeHelper.computeRecyclingDuration(500L, 100L));
        assertEquals(Integer.MAX_VALUE, RecyclingRecipeHelper.computeRecyclingDuration(Long.MAX_VALUE, 1L));

        assertEquals(10L, RecyclingRecipeHelper.accumulateWeightedDuration(10L, 0L, 5L, 2));
        assertEquals(10L, RecyclingRecipeHelper.accumulateWeightedDuration(10L, 5L, 0L, 2));
        assertEquals(10L, RecyclingRecipeHelper.accumulateWeightedDuration(10L, 5L, 5L, 0));
        assertEquals(70L, RecyclingRecipeHelper.accumulateWeightedDuration(10L, 3L, 10L, 2));
        assertEquals(Long.MAX_VALUE - 1L,
                RecyclingRecipeHelper.accumulateWeightedDuration(0L, Long.MAX_VALUE / 2L, 2L, 1));
        assertEquals((Long.MAX_VALUE / 3L) * 3L,
                RecyclingRecipeHelper.accumulateWeightedDuration(0L, Long.MAX_VALUE / 3L, 1L, 3));
        assertEquals(Long.MAX_VALUE, RecyclingRecipeHelper.accumulateWeightedDuration(0L, Long.MAX_VALUE, 2L, 1));
        assertEquals(Long.MAX_VALUE, RecyclingRecipeHelper.accumulateWeightedDuration(0L, Long.MAX_VALUE / 2L, 1L, 3));
        assertEquals(Long.MAX_VALUE, RecyclingRecipeHelper.accumulateWeightedDuration(Long.MAX_VALUE - 5L, 2L, 5L, 1));
    }

    @Test
    void extractorFluidPreventsIntAndLongOverflow() {
        assertEquals(0, RecyclingRecipeHelper.computeExtractorFluidAmount(0L, 144L, 3628800L));
        assertEquals(0, RecyclingRecipeHelper.computeExtractorFluidAmount(3628800L, 0L, 3628800L));
        assertEquals(0, RecyclingRecipeHelper.computeExtractorFluidAmount(3628800L, 144L, 0L));
        assertEquals(216, RecyclingRecipeHelper.computeExtractorFluidAmount(5443200L, 144L, 3628800L));
        assertEquals(72, RecyclingRecipeHelper.computeExtractorFluidAmount(Long.MAX_VALUE / 2L, 144L, Long.MAX_VALUE));
        assertEquals(1, RecyclingRecipeHelper.computeExtractorFluidAmount(Long.MAX_VALUE / 2L, 3L, Long.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE,
                RecyclingRecipeHelper.computeExtractorFluidAmount(3_000_000_000L, 1L << 32, 1L));
        assertEquals(Integer.MAX_VALUE,
                RecyclingRecipeHelper.computeExtractorFluidAmount((Integer.MAX_VALUE / 144L) * 10L + 9L, 144L, 10L));
    }

    @Test
    void splitChunksAndTierShrinkingCompactSmallStacksSafely() {
        assertArrayEquals(new int[0], RecyclingRecipeHelper.splitCountChunks(0));
        assertArrayEquals(new int[] { 64 }, RecyclingRecipeHelper.splitCountChunks(64));
        assertArrayEquals(new int[] { 64, 64, 5 }, RecyclingRecipeHelper.splitCountChunks(133));

        assertArrayEquals(new int[] { 0, 0, 0 }, RecyclingRecipeHelper.computeShrunkTierCounts(0L, 36L, 9L, 4L));
        assertArrayEquals(new int[] { 0, 0, 0 }, RecyclingRecipeHelper.computeShrunkTierCounts(100L, 0L, 9L, 4L));
        assertArrayEquals(new int[] { 0, 0, 0 }, RecyclingRecipeHelper.computeShrunkTierCounts(100L, 36L, 0L, 4L));
        assertArrayEquals(new int[] { 0, 0, 0 }, RecyclingRecipeHelper.computeShrunkTierCounts(100L, 36L, 9L, 0L));
        assertArrayEquals(new int[] { 2, 0, 3 }, RecyclingRecipeHelper.computeShrunkTierCounts(85L, 36L, 9L, 4L));
        assertArrayEquals(new int[] { 0, 1, 0 }, RecyclingRecipeHelper.computeShrunkTierCounts(9L, 36L, 9L, 4L));
        assertArrayEquals(new int[] { 0, 0, 64 }, RecyclingRecipeHelper.computeShrunkTierCounts(64L, 1000L, 63L, 1L));
        assertArrayEquals(new int[] { 0, 1, 1 }, RecyclingRecipeHelper.computeShrunkTierCounts(65L, 1000L, 64L, 1L));
        assertArrayEquals(new int[] { Integer.MAX_VALUE, 0, 0 },
                RecyclingRecipeHelper.computeShrunkTierCounts(Long.MAX_VALUE, 1L, 1L, 1L));
    }
}
