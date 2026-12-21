package gregtech.loaders.recipe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UURecipeHelperTest {

    @Test
    void shouldGenerateUuRecipeChecksRegistrationDisableFlagAndComponentLimits() {
        assertTrue(UURecipeHelper.shouldGenerateUuRecipe(true, false, 1));
        assertTrue(UURecipeHelper.shouldGenerateUuRecipe(true, false, 15));
        assertFalse(UURecipeHelper.shouldGenerateUuRecipe(false, false, 2));
        assertFalse(UURecipeHelper.shouldGenerateUuRecipe(true, true, 2));
        assertFalse(UURecipeHelper.shouldGenerateUuRecipe(true, false, 0));
        assertFalse(UURecipeHelper.shouldGenerateUuRecipe(true, false, -1));
        assertFalse(UURecipeHelper.shouldGenerateUuRecipe(true, false, 16));
    }

    @Test
    void computeTotalMassHandlesInvalidArraysNonPositiveAndOverflow() {
        assertEquals(0, UURecipeHelper.computeTotalMass(null, new long[] { 1L }));
        assertEquals(0, UURecipeHelper.computeTotalMass(new long[] { 1L }, null));
        assertEquals(0, UURecipeHelper.computeTotalMass(new long[] { 1L }, new long[] { 1L, 2L }));
        assertEquals(0, UURecipeHelper.computeTotalMass(new long[0], new long[0]));
        assertEquals(56, UURecipeHelper.computeTotalMass(
                new long[] { 4L, 0L, -2L, 2L, 3L },
                new long[] { 14L, 10L, 10L, 0L, -5L }));
        assertEquals(86, UURecipeHelper.computeTotalMass(new long[] { 2L, 3L }, new long[] { 16L, 18L }));
        assertEquals((Integer.MAX_VALUE / 3) * 3, UURecipeHelper.computeTotalMass(
                new long[] { Integer.MAX_VALUE / 3L }, new long[] { 3L }));
        assertEquals(Integer.MAX_VALUE, UURecipeHelper.computeTotalMass(
                new long[] { 3_000_000_000L }, new long[] { 1L << 32 }));
        assertEquals(Integer.MAX_VALUE, UURecipeHelper.computeTotalMass(
                new long[] { Integer.MAX_VALUE - 5L, 10L }, new long[] { 1L, 1L }));
    }

    @Test
    void computeUuDurationMultipliesByHundredAndClampsOverflow() {
        assertEquals(0, UURecipeHelper.computeUuDuration(0));
        assertEquals(0, UURecipeHelper.computeUuDuration(-10));
        assertEquals(5600, UURecipeHelper.computeUuDuration(56));
        int maxSafe = Integer.MAX_VALUE / UURecipeHelper.DURATION_PER_MASS;
        assertEquals(maxSafe * 100, UURecipeHelper.computeUuDuration(maxSafe));
        assertEquals(Integer.MAX_VALUE, UURecipeHelper.computeUuDuration(maxSafe + 1));
        assertEquals(Integer.MAX_VALUE, UURecipeHelper.computeUuDuration(Integer.MAX_VALUE));
    }
}
