package gregtech.api.util;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RedstoneUtilTest {

    @Test
    void redstoneBetweenValuesClampsAndInterpolates() {
        assertEquals(0, RedstoneUtil.computeRedstoneBetweenValues(0, 100f, 10f, false));
        assertEquals(15, RedstoneUtil.computeRedstoneBetweenValues(10, 100f, 10f, true));
        assertEquals(15, RedstoneUtil.computeRedstoneBetweenValues(100, 100f, 10f, false));
        assertEquals(0, RedstoneUtil.computeRedstoneBetweenValues(120, 100f, 10f, true));
        assertEquals(8, RedstoneUtil.computeRedstoneBetweenValues(55, 100f, 10f, false));
        assertEquals(8, RedstoneUtil.computeRedstoneBetweenValues(55, 100f, 10f, true));
    }

    @Test
    void latchedRedstoneHoldsPreviousStateInsideHysteresisBand() {
        assertEquals(0, RedstoneUtil.computeLatchedRedstoneBetweenValues(100f, 100f, 10f, false, 7));
        assertEquals(15, RedstoneUtil.computeLatchedRedstoneBetweenValues(100f, 100f, 10f, true, 7));
        assertEquals(15, RedstoneUtil.computeLatchedRedstoneBetweenValues(10f, 100f, 10f, false, 7));
        assertEquals(0, RedstoneUtil.computeLatchedRedstoneBetweenValues(10f, 100f, 10f, true, 7));
        assertEquals(7, RedstoneUtil.computeLatchedRedstoneBetweenValues(50f, 100f, 10f, false, 7));
    }

    @Test
    void computeRedstoneValueAvoidsOverflowAndThrowsOnZeroMax() {
        assertThrows(ArithmeticException.class, () -> RedstoneUtil.computeRedstoneValue(10L, 0L, false));
        assertEquals(15, RedstoneUtil.computeRedstoneValue(Long.MAX_VALUE, Long.MAX_VALUE, false));
        assertEquals(0, RedstoneUtil.computeRedstoneValue(Long.MAX_VALUE, Long.MAX_VALUE, true));
        assertEquals(7, RedstoneUtil.computeRedstoneValue(Long.MAX_VALUE / 2, Long.MAX_VALUE, false));
        assertEquals(15, RedstoneUtil.computeRedstoneValue(Long.MIN_VALUE, Long.MIN_VALUE, false));
        assertEquals(0, RedstoneUtil.computeRedstoneValue(0L, 100L, false));
        assertEquals(15, RedstoneUtil.computeRedstoneValue(0L, 100L, true));
    }

    @Property
    void computeRedstoneValueStaysBoundedAndInvertsExactly(@ForAll @LongRange(min = 0, max = Long.MAX_VALUE) long max,
                                                          @ForAll @LongRange(min = 0, max = Long.MAX_VALUE) long cur) {
        if (max == 0) {
            assertThrows(ArithmeticException.class, () -> RedstoneUtil.computeRedstoneValue(cur, 0L, false));
            return;
        }
        long bounded = Math.min(cur, max);
        int normal = RedstoneUtil.computeRedstoneValue(bounded, max, false);
        int inverted = RedstoneUtil.computeRedstoneValue(bounded, max, true);
        assertTrue(normal >= 0 && normal <= 15);
        assertEquals(15, normal + inverted);
    }

    @Property
    void betweenValuesStaysInZeroToFifteen(@ForAll @IntRange(min = -50, max = 150) int value,
                                           @ForAll boolean inverted) {
        int out = RedstoneUtil.computeRedstoneBetweenValues(value, 100f, 0f, inverted);
        assertTrue(out >= 0 && out <= 15);
    }
}
