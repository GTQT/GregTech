package gregtech.common.items.behaviors;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemBehaviorMathPropertyTest {

    @Property
    void clampPage_alwaysStaysInBounds(@ForAll int current, @ForAll int delta,
                                       @ForAll @IntRange(min = 1, max = 1000) int maxPages) {
        int result = ItemBehaviorMath.clampPage(current, delta, maxPages);
        assertTrue(result >= 0);
        assertTrue(result < maxPages);
        long expected = (long) current + (long) delta;
        if (expected <= 0L) {
            assertEquals(0, result);
        } else if (expected >= maxPages - 1L) {
            assertEquals(maxPages - 1, result);
        } else {
            assertEquals((int) expected, result);
        }
    }

    @Property
    void buttonBits_roundTripsTargetSlotWithoutAffectingOthers(
            @ForAll short initial,
            @ForAll @IntRange(min = 0, max = 7) int slot,
            @ForAll int rawState) {
        short updated = ItemBehaviorMath.setButtonBits(initial, slot, rawState);
        assertEquals(rawState & 3, ItemBehaviorMath.getButtonBits(updated, slot));
        for (int other = 0; other < 8; other++) {
            if (other != slot) {
                assertEquals(ItemBehaviorMath.getButtonBits(initial, other),
                        ItemBehaviorMath.getButtonBits(updated, other));
            }
        }
    }

    @Property
    void modeHelpers_alwaysStayWithinValidRange(
            @ForAll int raw,
            @ForAll @IntRange(min = 1, max = 64) int count) {
        int clamped = ItemBehaviorMath.clampModeIndex(raw, count);
        int next = ItemBehaviorMath.nextMode(raw, count);
        assertTrue(clamped >= 0 && clamped < count);
        assertTrue(next >= 0 && next < count);
        if (raw >= 0 && raw < count) {
            assertEquals(raw, clamped);
            assertEquals((raw + 1) % count, next);
        } else {
            assertEquals(0, clamped);
        }
    }

    @Property
    void usesLeftAfterConsume_neverWrapsOrIncreases(@ForAll int usesLeft, @ForAll int consumed) {
        int remaining = ItemBehaviorMath.usesLeftAfterConsume(usesLeft, consumed);
        assertTrue(remaining >= 0);
        if (usesLeft <= 0) {
            assertEquals(0, remaining);
        } else if (consumed <= 0) {
            assertEquals(usesLeft, remaining);
        } else {
            assertTrue(remaining < usesLeft);
        }
    }

    @Property
    void chunkCoordFromBlock_bracketsBlockCoordinate(@ForAll int coord) {
        int chunk = ItemBehaviorMath.chunkCoordFromBlock(coord);
        long low = (long) chunk * 16L;
        assertTrue(low <= (long) coord);
        assertTrue((long) coord < low + 16L);
    }

    @Property
    void applyPartDamage_andAdvanceExposure_stayBounded(
            @ForAll int current,
            @ForAll int delta,
            @ForAll @IntRange(min = 1, max = 1_000_000) int max) {
        int damaged = ItemBehaviorMath.applyPartDamage(current, delta, max);
        int exposed = ItemBehaviorMath.advanceExposure(current, delta, max);
        assertTrue(damaged >= 0 && damaged <= max);
        assertTrue(exposed >= 0 && exposed <= max);
        if (delta >= 0) {
            assertTrue(exposed >= Math.min(max, Math.max(0, current)));
        }
    }

    @Property
    void clampUnitFloat_rejectsNanAndClampsToUnitRange(@ForAll float value) {
        float clamped = ItemBehaviorMath.clampUnitFloat(value);
        assertFalse(Float.isNaN(clamped));
        assertTrue(clamped >= 0.0F && clamped <= 1.0F);
        if (Float.isFinite(value) && value >= 0.0F && value <= 1.0F) {
            assertEquals(value, clamped);
        }
    }

    @Property
    void durabilityHelpers_stayWithinUnitRanges(
            @ForAll int value,
            @ForAll @IntRange(min = 1, max = 1_000_000) int max) {
        int percent = ItemBehaviorMath.rotorDurabilityPercent(value, max);
        double display = ItemBehaviorMath.durabilityFromRemaining(value, max);
        assertTrue(percent >= 0 && percent <= 100);
        assertFalse(Double.isNaN(display));
        assertTrue(display >= 0.0D && display <= 1.0D);
    }
}
