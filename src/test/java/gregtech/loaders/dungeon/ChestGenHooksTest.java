package gregtech.loaders.dungeon;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChestGenHooksTest {

    @Test
    void fixedRollCannotProduceOversizeStacks() {
        Random random = new Random(1L);

        int stackable = ChestGenHooks.rollStackSize(random, 80, 80, 64);
        int unstackable = ChestGenHooks.rollStackSize(random, 7, 7, 1);
        int belowCapacity = ChestGenHooks.rollStackSize(random, 18, 18, 64);

        assertEquals(64, stackable);
        assertEquals(1, unstackable);
        assertEquals(18, belowCapacity);
    }

    @Test
    void fullNonnegativeRangeCanBeRolledWithoutOverflow() {
        Random random = new Random(3L);
        int first = ChestGenHooks.rollStackSize(random, 0, Integer.MAX_VALUE, 32);
        Random reference = new Random(3L);

        assertEquals(Math.min(32, reference.nextInt() & Integer.MAX_VALUE), first);
        assertTrue(first >= 0);
        assertTrue(first <= 32);
    }

    @Property
    void randomAmountsStayInsideConfiguredRangeAndStackLimit(
            @ForAll long seed,
            @ForAll @IntRange(min = 0) int min,
            @ForAll @IntRange(min = 0) int highest,
            @ForAll @IntRange(min = 1, max = 64) int capacity) {
        int max = Math.max(highest, min);
        int actual = ChestGenHooks.rollStackSize(new Random(seed), min, max, capacity);

        assertTrue(actual >= Math.min(min, capacity));
        assertTrue(actual <= Math.min(max, capacity));
    }
}
