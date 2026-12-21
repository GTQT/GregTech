package gregtech.loaders.recipe.handlers;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OnceToolRecipeHelperTest {

    @Test
    void computeToolOutputCountGuardsZeroNegativeAndInsufficientDurability() {
        assertEquals(0, OnceToolRecipeHelper.computeToolOutputCount(100, 0));
        assertEquals(0, OnceToolRecipeHelper.computeToolOutputCount(100, -4));
        assertEquals(0, OnceToolRecipeHelper.computeToolOutputCount(3, 4));
        assertEquals(1, OnceToolRecipeHelper.computeToolOutputCount(4, 4));
        assertEquals(3, OnceToolRecipeHelper.computeToolOutputCount(15, 4));
        assertEquals(64, OnceToolRecipeHelper.computeToolOutputCount(256, 4));
    }

    @Test
    void splitStackCountsHandlesEmptyExactMultiplesAndRemainders() {
        assertArrayEquals(new int[0], OnceToolRecipeHelper.splitStackCounts(0, 64));
        assertArrayEquals(new int[0], OnceToolRecipeHelper.splitStackCounts(-5, 64));
        assertArrayEquals(new int[0], OnceToolRecipeHelper.splitStackCounts(10, 0));
        assertArrayEquals(new int[0], OnceToolRecipeHelper.splitStackCounts(10, -2));
        assertArrayEquals(new int[] { 15 }, OnceToolRecipeHelper.splitStackCounts(15, 64));
        assertArrayEquals(new int[] { 64 }, OnceToolRecipeHelper.splitStackCounts(64, 64));
        assertArrayEquals(new int[] { 64, 64 }, OnceToolRecipeHelper.splitStackCounts(128, 64));
        assertArrayEquals(new int[] { 64, 64, 7 }, OnceToolRecipeHelper.splitStackCounts(135, 64));
    }

    @Test
    void fitsOutputLimitAcceptsOneThroughEightOnly() {
        assertFalse(OnceToolRecipeHelper.fitsOutputLimit(-1));
        assertFalse(OnceToolRecipeHelper.fitsOutputLimit(0));
        assertTrue(OnceToolRecipeHelper.fitsOutputLimit(1));
        assertTrue(OnceToolRecipeHelper.fitsOutputLimit(8));
        assertFalse(OnceToolRecipeHelper.fitsOutputLimit(9));
        assertFalse(OnceToolRecipeHelper.fitsOutputLimit(12));
    }

    @Property
    void splitStackCountsConservesTotalAndRespectsMaxStackSize(
            @ForAll @IntRange(min = 1, max = 2000) int total,
            @ForAll @IntRange(min = 1, max = 64) int maxStackSize) {
        int[] chunks = OnceToolRecipeHelper.splitStackCounts(total, maxStackSize);
        int sum = 0;
        for (int i = 0; i < chunks.length; i++) {
            assertTrue(chunks[i] >= 1 && chunks[i] <= maxStackSize);
            if (i < chunks.length - 1) {
                assertEquals(maxStackSize, chunks[i]);
            }
            sum += chunks[i];
        }
        assertEquals(total, sum);
    }
}
