package gregtech.common.covers;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoboticArmQuotaTest {

    @Test
    void lowThroughputKeepsAFullBatchForBuffering() {
        int recipeAmount = 64;
        int availableItems = 1000;
        int limitPerInterval = 8;

        assertEquals(recipeAmount, CoverRoboticArm.smartFilterAmount(recipeAmount, availableItems, limitPerInterval, 4));
        assertEquals(128, CoverRoboticArm.smartFilterAmount(recipeAmount, availableItems, 130, 4));
        assertEquals(128, CoverRoboticArm.smartFilterAmount(recipeAmount, 150, 400, 4));
        assertEquals(0, CoverRoboticArm.smartFilterAmount(0, availableItems, limitPerInterval, 4));
    }

    @Property
    void dynamicBatchIsAWholeMultipleOfTheRecipeAmount(
            @ForAll @IntRange(min = 1) int recipe,
            @ForAll @IntRange(min = 0) int available,
            @ForAll @IntRange(min = 0) int throughput,
            @ForAll @IntRange(min = 1) int configured) {
        int batch = CoverRoboticArm.smartFilterAmount(recipe, available, throughput, configured);
        assertTrue(batch >= recipe);
        assertEquals(0, batch % recipe);
        assertTrue(batch / recipe <= configured);
        if (batch > recipe) {
            assertTrue(batch <= available);
            assertTrue(batch <= throughput);
        }
    }
}
