package gregtech.integration.jei.recipe;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiOverclockPropertyTest {

    @Property
    void cycleTierForValidButtonsStaysWithinBounds(
            @ForAll @IntRange(min = 1, max = 30) int current,
            @ForAll @IntRange(min = 1, max = 15) int minTier,
            @ForAll @IntRange(min = 1, max = 30) int maxTier,
            @ForAll @IntRange(min = 0, max = 2) int button) {
        int effectiveMax = Math.max(minTier, maxTier);
        int start = Math.max(minTier, Math.min(effectiveMax, current));
        int next = JeiOverclockHelper.cycleTier(start, minTier, maxTier, button);
        assertTrue(next >= minTier && next <= effectiveMax);
    }

    @Property
    void calculateJeiOverclockNeverProducesNegativeEuOrZeroDuration(
            @ForAll @LongRange(min = 1L, max = 10_000_000L) long recipeEUt,
            @ForAll @IntRange(min = 1, max = 10_000) int duration,
            @ForAll @IntRange(min = 1, max = 30) int displayTier) {
        long[] res = JeiOverclockHelper.calculateJeiOverclock(recipeEUt, duration, displayTier);
        assertTrue(res[0] >= recipeEUt);
        assertTrue(res[1] >= 1L && res[1] <= duration);
        assertTrue(res[2] == JeiOverclockHelper.COLOR_DEFAULT
                || res[2] == JeiOverclockHelper.COLOR_OVERCLOCK_WARNING);
    }

    @Property
    void totalChanceNeverExceedsHundredPercent(
            @ForAll @IntRange(min = 0, max = 10_000) int baseChance,
            @ForAll @IntRange(min = 0, max = 5_000) int boost,
            @ForAll @IntRange(min = 1, max = 30) int displayTier,
            @ForAll @IntRange(min = 1, max = 30) int recipeTier) {
        double total = JeiOverclockHelper.calculateTotalChance(baseChance, boost, displayTier, recipeTier);
        assertTrue(total >= 0.0D && total <= 100.0D);
    }

    @Property
    void scrollStartIndexAlwaysInsideModuloRange(
            @ForAll int rawOffset,
            @ForAll @IntRange(min = 1, max = 50) int totalTiers) {
        int idx = JeiOverclockHelper.computeScrollStartIndex(rawOffset, totalTiers);
        assertTrue(idx >= 0 && idx < totalTiers);
    }
}
