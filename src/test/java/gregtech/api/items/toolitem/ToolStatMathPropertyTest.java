package gregtech.api.items.toolitem;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolStatMathPropertyTest {

    @Property
    void durabilityRatioAlwaysWithinUnitInterval(@ForAll int damage, @ForAll int maxDamage) {
        double ratio = ToolStatMath.durabilityRatio(damage, maxDamage);
        assertTrue(!Double.isNaN(ratio) && ratio >= 0.0D && ratio <= 1.0D);
        if (maxDamage <= 0 || damage <= 0) {
            assertEquals(0.0D, ratio);
        } else if (damage >= maxDamage) {
            assertEquals(1.0D, ratio);
        }
    }

    @Property
    void clampAndIncreaseAoEAlwaysStayWithinBounds(@ForAll int value, @ForAll int delta,
                                                   @ForAll @IntRange(min = -5, max = 100) int max) {
        int clamped = ToolStatMath.clampAoE(value, max);
        int increased = ToolStatMath.increaseAoE(value, delta, max);
        int upper = Math.max(0, max);
        assertTrue(clamped >= 0 && clamped <= upper);
        assertTrue(increased >= 0 && increased <= upper);
    }

    @Property
    void cycleAndClampSlotAlwaysRemainInRange(@ForAll int current, @ForAll @IntRange(min = -5, max = 200) int size) {
        int cycled = ToolStatMath.cycleToolIndex(current, size);
        int clamped = ToolStatMath.clampSelectedSlot(current, size);
        if (size <= 0) {
            assertEquals(0, cycled);
            assertEquals(0, clamped);
        } else {
            assertTrue(cycled >= 0 && cycled < size);
            assertTrue(clamped >= 0 && clamped < size);
        }
    }

    @Property
    void hammerFortuneBonusIsNonNegativeAndZeroWhenUnenchanted(@ForAll int fortune, @ForAll int roll) {
        int bonus = ToolStatMath.hammerFortuneBonus(fortune, roll);
        assertTrue(bonus >= 0);
        if (fortune <= 0 || roll <= 0) {
            assertEquals(0, bonus);
        } else {
            assertTrue(bonus < fortune);
        }
    }

    @Property
    void saturatingMultiplyMatchesClampedLongProduct(@ForAll int a, @ForAll int b) {
        long exact = (long) a * (long) b;
        int expected = exact >= Integer.MAX_VALUE ? Integer.MAX_VALUE :
                exact <= Integer.MIN_VALUE ? Integer.MIN_VALUE : (int) exact;
        assertEquals(expected, ToolStatMath.saturatingMultiply(a, b));
    }

    @Property
    void addDamageSaturatedNeverWrapsNegative(@ForAll int current, @ForAll int delta) {
        int result = ToolStatMath.addDamageSaturated(current, delta);
        long exact = (long) current + (long) delta;
        int expected = exact <= 0L ? 0 : exact >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) exact;
        assertEquals(expected, result);
        assertTrue(result >= 0);
    }
}
