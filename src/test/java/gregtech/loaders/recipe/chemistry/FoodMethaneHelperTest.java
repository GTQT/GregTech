package gregtech.loaders.recipe.chemistry;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoodMethaneHelperTest {

    @Test
    void computeMethaneAmountRejectsNonPositiveHealNonFiniteAndNegativeFactor() {
        assertEquals(0, FoodMethaneHelper.computeMethaneAmount(0, 0.5F));
        assertEquals(0, FoodMethaneHelper.computeMethaneAmount(-4, 0.5F));
        assertEquals(0, FoodMethaneHelper.computeMethaneAmount(4, Float.NaN));
        assertEquals(0, FoodMethaneHelper.computeMethaneAmount(4, Float.POSITIVE_INFINITY));
        assertEquals(0, FoodMethaneHelper.computeMethaneAmount(4, Float.NEGATIVE_INFINITY));
        assertEquals(0, FoodMethaneHelper.computeMethaneAmount(4, -1.0F));
        assertEquals(0, FoodMethaneHelper.computeMethaneAmount(4, -1.5F));
        assertEquals(0, FoodMethaneHelper.computeMethaneAmount(1, -0.99999994F));
    }

    @Test
    void computeMethaneAmountRoundsAccuratelyAndClampsOverflow() {
        assertEquals(9, FoodMethaneHelper.computeMethaneAmount(1, 0.0F));
        assertEquals(58, FoodMethaneHelper.computeMethaneAmount(4, 0.6F));
        assertEquals(115, FoodMethaneHelper.computeMethaneAmount(8, 0.6F));
        assertEquals(5, FoodMethaneHelper.computeMethaneAmount(1, -0.5F));
        assertEquals(Integer.MAX_VALUE, FoodMethaneHelper.computeMethaneAmount(Integer.MAX_VALUE, 1.0F));
        assertEquals(Integer.MAX_VALUE, FoodMethaneHelper.computeMethaneAmount(100, 1e9F));
    }

    @Property
    void validFoodYieldsPositiveBoundedMethaneAmount(
            @ForAll @IntRange(min = 1, max = 100) int heal,
            @ForAll @FloatRange(min = 0.0F, max = 10.0F) float saturation) {
        int amount = FoodMethaneHelper.computeMethaneAmount(heal, saturation);
        long expected = Math.round(9.0D * heal * (1.0D + saturation));
        assertTrue(amount >= 9);
        assertEquals((int) expected, amount);
    }
}
