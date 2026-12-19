package gregtech.api.recipes.alloyblast;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlloyBlastRecipeHelperPropertyTest {

    @Property
    void computeBaseDurationIsAlwaysAtLeastOneWithoutOverride(
            @ForAll @LongRange(min = 0, max = 10_000) long mass,
            @ForAll @IntRange(min = 0, max = 15_000) int blastTemp) {
        assertTrue(AlloyBlastRecipeHelper.computeBaseDuration(-1, mass, blastTemp) >= 1);
    }

    @Property
    void computeGasDurationIsAlwaysAtLeastOne(
            @ForAll @IntRange(min = 0, max = 100_000) int totalDuration,
            @ForAll @IntRange(min = 0, max = 12) int tierDiff) {
        assertTrue(AlloyBlastRecipeHelper.computeGasDuration(totalDuration, tierDiff) >= 1);
    }

    @Property
    void selectFreezerCoolantIsMonotonicInBlastTemp(
            @ForAll @IntRange(min = -1000, max = 20_000) int t1,
            @ForAll @IntRange(min = -1000, max = 20_000) int t2) {
        int lo = Math.min(t1, t2);
        int hi = Math.max(t1, t2);
        assertTrue(AlloyBlastRecipeHelper.selectFreezerCoolant(lo)
                <= AlloyBlastRecipeHelper.selectFreezerCoolant(hi));
    }

    @Property
    void computeTotalDurationIsNonNegativeForBoundedInputs(
            @ForAll @IntRange(min = 0, max = 100_000) int baseDuration,
            @ForAll @IntRange(min = 0, max = 1000) int outputAmount) {
        int total = AlloyBlastRecipeHelper.computeTotalDuration(baseDuration, outputAmount);
        assertTrue(total >= 0);
        assertEquals(baseDuration * outputAmount * 3 / 4, total);
    }
}
