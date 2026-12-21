package gregtech.loaders.recipe.handlers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PolarizingRecipeHelperTest {

    @Test
    void computeDurationClampsSmallFractionsInvalidInputsAndOverflow() {
        assertEquals(1, PolarizingRecipeHelper.computeDuration(0L, 3628800L, 3628800L));
        assertEquals(1, PolarizingRecipeHelper.computeDuration(56L, 0L, 3628800L));
        assertEquals(1, PolarizingRecipeHelper.computeDuration(56L, 3628800L, 0L));
        assertEquals(1, PolarizingRecipeHelper.computeDuration(4L, 1L, 8L));
        assertEquals(28, PolarizingRecipeHelper.computeDuration(56L, 1814400L, 3628800L));
        assertEquals(112, PolarizingRecipeHelper.computeDuration(56L, 7257600L, 3628800L));
        assertEquals(70, PolarizingRecipeHelper.computeDuration(56L, 4536000L, 3628800L));
        assertEquals(Integer.MAX_VALUE, PolarizingRecipeHelper.computeDuration(3_000_000_000L, 1L << 32, 1L));
        assertEquals(Integer.MAX_VALUE,
                PolarizingRecipeHelper.computeDuration(Integer.MAX_VALUE - 1L, 15L, 10L));
        assertEquals(2, PolarizingRecipeHelper.computeDuration(5L, Long.MAX_VALUE / 2L, Long.MAX_VALUE));
        assertEquals(500_000_000,
                PolarizingRecipeHelper.computeDuration(1_000_000_000L, 10_000_000_000L, 20_000_000_000L));
    }

    @Test
    void computeEUtHandlesAllMaterialCategoriesAndBlastTempThreshold() {
        assertEquals(16, PolarizingRecipeHelper.computeEUt(
                PolarizingRecipeHelper.MATERIAL_IRON_OR_STEEL, 0, 16, 256, 4096, 30));
        assertEquals(256, PolarizingRecipeHelper.computeEUt(
                PolarizingRecipeHelper.MATERIAL_NEODYMIUM, 0, 16, 256, 4096, 30));
        assertEquals(4096, PolarizingRecipeHelper.computeEUt(
                PolarizingRecipeHelper.MATERIAL_SAMARIUM, 0, 16, 256, 4096, 30));
        assertEquals(2, PolarizingRecipeHelper.computeEUt(
                PolarizingRecipeHelper.MATERIAL_OTHER, 1199, 16, 256, 4096, 30));
        assertEquals(30, PolarizingRecipeHelper.computeEUt(
                PolarizingRecipeHelper.MATERIAL_OTHER, 1200, 16, 256, 4096, 30));
        assertEquals(30, PolarizingRecipeHelper.computeEUt(
                PolarizingRecipeHelper.MATERIAL_OTHER, 2400, 16, 256, 4096, 30));
    }
}
