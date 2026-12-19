package gregtech.api.recipes.logic;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParallelLogicPropertyTest {

    @Property
    void adjustMultiplierShrinksBracketAndTerminatesAtExactTarget(
            @ForAll @IntRange(min = 0, max = 1_000_000) int maxCap,
            @ForAll @IntRange(min = 0, max = 1_000_000) int rawTarget) {
        int target = Math.min(rawTarget, maxCap);
        int min = 0;
        int current = maxCap;
        int max = maxCap;
        int steps = 0;

        while (min != max) {
            int prevSpan = max - min;
            int prevCurrent = current;
            int[] next = ParallelLogic.adjustMultiplier(current <= target, min, current, max);
            min = next[0];
            current = next[1];
            max = next[2];
            assertTrue(max - min < prevSpan || current != prevCurrent || min == max);
            assertTrue(min >= 0 && current >= min && current <= max && max <= maxCap);
            steps++;
            assertTrue(steps <= 64);
        }

        assertEquals(target, current);
    }

    @Property
    void adjustMultiplierDoesNotOverflowNearIntMax(
            @ForAll @IntRange(min = Integer.MAX_VALUE - 500, max = Integer.MAX_VALUE) int maxCap,
            @ForAll @IntRange(min = Integer.MAX_VALUE - 500, max = Integer.MAX_VALUE) int rawTarget) {
        int target = Math.min(rawTarget, maxCap);
        int min = Math.max(0, maxCap - 1000);
        int current = maxCap;
        int max = maxCap;
        int steps = 0;

        while (min != max) {
            int[] next = ParallelLogic.adjustMultiplier(current <= target, min, current, max);
            min = next[0];
            current = next[1];
            max = next[2];
            assertTrue(current >= min && current <= max);
            steps++;
            assertTrue(steps <= 32);
        }

        assertEquals(target, current);
    }

    @Property
    void adjustMultiplierSingleStepBracketCollapse(
            @ForAll @IntRange(min = 0, max = Integer.MAX_VALUE - 1) int min,
            @ForAll boolean mergedAll) {
        int max = min + 1;
        int current = mergedAll ? min : max;
        int[] next = ParallelLogic.adjustMultiplier(mergedAll, min, current, max);

        assertEquals(min, next[0]);
        assertEquals(min, next[1]);
        assertEquals(min, next[2]);
    }

    @Property
    void ocParamsAndResultRoundTripArbitraryValues(
            @ForAll @LongRange(min = 0, max = Long.MAX_VALUE / 16) long eut,
            @ForAll @IntRange(min = 1, max = 100_000) int duration,
            @ForAll @IntRange(min = 1, max = 16) int parallel) {
        OCParams params = new OCParams();
        params.initialize(eut, duration, parallel);
        assertEquals(eut, params.eut());
        assertEquals(duration, params.duration());
        assertEquals(parallel, params.ocAmount());

        OCResult result = new OCResult();
        result.init(eut, duration, parallel);
        assertEquals(eut, result.eut());
        assertEquals(duration, result.duration());
        assertEquals(parallel, result.parallel());
        assertEquals(eut * parallel, result.parallelEUt());
    }
}
