package gregtech.loaders.recipe.handlers;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidRecipeHelperTest {

    @Test
    void computeCoolantAmountRejectsInvalidParameters() {
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(0, 1.0D, 4168.0D, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(-10, 1.0D, 4168.0D, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, 0.0D, 4168.0D, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, -0.5D, 4168.0D, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, Double.NaN, 4168.0D, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, Double.POSITIVE_INFINITY, 4168.0D, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, 1.0D, 0.0D, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, 1.0D, -2.0D, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, 1.0D, Double.NaN, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, 1.0D, Double.POSITIVE_INFINITY, 600, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, 1.0D, 4168.0D, 300, 300));
        assertEquals(-1, FluidRecipeHelper.computeCoolantAmount(100, 1.0D, 4168.0D, 250, 300));
    }

    @Test
    void computeCoolantAmountHandlesExactRoundingUnderflowAndOverflow() {
        assertEquals(100, FluidRecipeHelper.computeCoolantAmount(100, 1.0D, 4168.0D, 400, 300));
        assertEquals(50, FluidRecipeHelper.computeCoolantAmount(100, 1.0D, 4168.0D, 500, 300));
        assertEquals(67, FluidRecipeHelper.computeCoolantAmount(100, 2.0D, 4168.0D, 600, 300));
        assertEquals(1, FluidRecipeHelper.computeCoolantAmount(1, 1e-200D, 1e200D, 400, 300));
        assertEquals(Integer.MAX_VALUE, FluidRecipeHelper.computeCoolantAmount(1_000_000, 1e6D, 0.01D, 301, 300));
        assertEquals(Integer.MAX_VALUE, FluidRecipeHelper.computeCoolantAmount(100, 1e300D, 1e-200D, 301, 300));
        assertEquals(4168, FluidRecipeHelper.computeCoolantAmount(100, 1.0D, 1.0D, Integer.MAX_VALUE, Integer.MAX_VALUE - 10_000));
    }

    @Test
    void computeSteamAmountClampsNonPositiveAndOverflow() {
        assertEquals(0, FluidRecipeHelper.computeSteamAmount(0));
        assertEquals(0, FluidRecipeHelper.computeSteamAmount(-1));
        assertEquals(160, FluidRecipeHelper.computeSteamAmount(1));
        assertEquals(16_000, FluidRecipeHelper.computeSteamAmount(100));
        int maxSafe = Integer.MAX_VALUE / FluidRecipeHelper.STEAM_PER_WATER_MB;
        assertEquals(maxSafe * 160, FluidRecipeHelper.computeSteamAmount(maxSafe));
        assertEquals(Integer.MAX_VALUE, FluidRecipeHelper.computeSteamAmount(maxSafe + 1));
        assertEquals(Integer.MAX_VALUE, FluidRecipeHelper.computeSteamAmount(Integer.MAX_VALUE));
    }

    @Property
    void coolantAmountIsAlwaysPositiveForValidThermalInputs(
            @ForAll @IntRange(min = 1, max = 10_000) int waterAmount,
            @ForAll @IntRange(min = 1, max = 5000) int tempDelta) {
        int cold = 300;
        int hot = cold + tempDelta;
        int coolant = FluidRecipeHelper.computeCoolantAmount(waterAmount, 1.0D, 2084.0D, hot, cold);
        assertTrue(coolant >= 1);
        assertTrue(coolant <= Integer.MAX_VALUE);
        assertEquals(waterAmount * 160, FluidRecipeHelper.computeSteamAmount(waterAmount));
    }
}
