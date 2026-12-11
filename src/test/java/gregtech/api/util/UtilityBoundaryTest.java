package gregtech.api.util;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.Arrays;
import java.util.List;
import java.util.Map.Entry;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UtilityBoundaryTest {

    @Property
    void binarySearchHandlesEmptyArraysDuplicatesAndBelowMinimum(@ForAll long[] numbers, @ForAll long value) {
        Arrays.sort(numbers);
        int less = GTUtility.nearestLesser(numbers, value);
        int atMost = GTUtility.nearestLesserOrEqual(numbers, value);
        assertTrue(less == -1 || numbers[less] < value);
        assertTrue(less + 1 == numbers.length || numbers[less + 1] >= value);
        assertTrue(atMost == -1 || numbers[atMost] <= value);
        assertTrue(atMost + 1 == numbers.length || numbers[atMost + 1] > value);
    }

    @Property
    void argbArithmeticWrapsOnlyTheSelectedChannel(@ForAll int color, @ForAll ColorUtil.ARGBHelper channel,
                                                  @ForAll @IntRange(min = 0, max = 255) int value) {
        int changed = channel.add(color, value);
        assertEquals(color, channel.subtract(changed, value));
        assertEquals(color & ~channel.overlay, changed & ~channel.overlay);
        assertEquals(value, channel.isolateAndShift(channel.replace(color, value)));
        assertEquals(color, ColorUtil.combineARGB(color >>> 24, color >>> 16 & 255, color >>> 8 & 255, color & 255));
    }

    @Test
    void weightedSelectionAcceptsLargeTotalsAndRespectsTheActivePrefix() {
        List<Entry<Integer, String>> pool = Arrays.asList(new SimpleImmutableEntry<>(Integer.MAX_VALUE, "first"),
                new SimpleImmutableEntry<>(Integer.MAX_VALUE, "second"), new SimpleImmutableEntry<>(0, "excluded"));
        Random random = new Random(17);
        int seen = 0;
        for (int i = 0; i < 100; i++) seen |= 1 << GTUtility.getRandomItem(random, pool, 2);
        assertEquals(3, seen);
        assertEquals(0, GTUtility.getRandomItem(random, pool, 1));
        assertEquals(-1, GTUtility.getRandomItem(random, pool, 0));
        assertThrows(IllegalArgumentException.class, () -> GTUtility.getRandomItem(random, pool, 3));
        assertThrows(IllegalArgumentException.class, () -> GTUtility.getRandomItem(random, pool, -1));
        assertThrows(IllegalArgumentException.class, () -> GTUtility.getRandomItem(random, pool, 4));
    }
}
