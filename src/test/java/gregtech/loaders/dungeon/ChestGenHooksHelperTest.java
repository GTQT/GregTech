package gregtech.loaders.dungeon;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChestGenHooksHelperTest {

    @Test
    void isValidLootEntryChecksEveryPreconditionAndBoundary() {
        assertTrue(ChestGenHooksHelper.isValidLootEntry(true, false, true, 0, 0, 1));
        assertTrue(ChestGenHooksHelper.isValidLootEntry(true, false, true, 2, 5, 10));
        assertFalse(ChestGenHooksHelper.isValidLootEntry(false, false, true, 1, 2, 1));
        assertFalse(ChestGenHooksHelper.isValidLootEntry(true, true, true, 1, 2, 1));
        assertFalse(ChestGenHooksHelper.isValidLootEntry(true, false, false, 1, 2, 1));
        assertFalse(ChestGenHooksHelper.isValidLootEntry(true, false, true, 1, 2, 0));
        assertFalse(ChestGenHooksHelper.isValidLootEntry(true, false, true, 1, 2, -1));
        assertFalse(ChestGenHooksHelper.isValidLootEntry(true, false, true, -1, 2, 1));
        assertFalse(ChestGenHooksHelper.isValidLootEntry(true, false, true, 3, 2, 1));
    }

    @Test
    void rollAdditionValidationAndMergingPreserveExactBounds() {
        assertTrue(ChestGenHooksHelper.isValidRollAddition(true, 0, 0));
        assertTrue(ChestGenHooksHelper.isValidRollAddition(true, 1, 4));
        assertFalse(ChestGenHooksHelper.isValidRollAddition(false, 1, 2));
        assertFalse(ChestGenHooksHelper.isValidRollAddition(true, -1, 2));
        assertFalse(ChestGenHooksHelper.isValidRollAddition(true, 3, 2));
        assertArrayEquals(new float[] { 3.5F, 7.25F },
                ChestGenHooksHelper.mergeRollBounds(1.5F, 2.25F, 2.0F, 5.0F), 1e-6F);
        assertArrayEquals(new float[] { 1.0F, 3.0F },
                ChestGenHooksHelper.mergeRollBounds(1.0F, 3.0F, 0.0F, 0.0F), 1e-6F);
    }

    @Test
    void formatEntryNameAndUniqueResolutionDisambiguateCollisions() {
        int expectedHash = Objects.hash(42, "gregtech", 5, 1, 4);
        String base = ChestGenHooksHelper.formatEntryName(42, "gregtech", 5, 1, 4);
        assertEquals("#gregtech:loot_" + expectedHash, base);
        assertEquals(base, ChestGenHooksHelper.resolveUniqueEntryName(base, null));
        assertEquals(base, ChestGenHooksHelper.resolveUniqueEntryName(base, Collections.emptySet()));

        Set<String> existing = new HashSet<>(Arrays.asList(base, base + "_2", base + "_3"));
        assertEquals(base + "_4", ChestGenHooksHelper.resolveUniqueEntryName(base, existing));
        Set<String> single = new HashSet<>(Collections.singletonList(base));
        assertEquals(base + "_1", ChestGenHooksHelper.resolveUniqueEntryName(base, single));
    }

    @Test
    void rollStackSizeHandlesInvalidRangesZeroLimitFixedAndOverflow() {
        Random fixed = new Random(7L);
        assertThrows(IllegalArgumentException.class, () -> ChestGenHooksHelper.rollStackSize(fixed, -1, 5, 64));
        assertThrows(IllegalArgumentException.class, () -> ChestGenHooksHelper.rollStackSize(fixed, 5, 4, 64));
        assertEquals(0, ChestGenHooksHelper.rollStackSize(fixed, 1, 5, 0));
        assertEquals(0, ChestGenHooksHelper.rollStackSize(fixed, 1, 5, -3));
        assertEquals(4, ChestGenHooksHelper.rollStackSize(fixed, 4, 4, 64));
        assertEquals(3, ChestGenHooksHelper.rollStackSize(fixed, 10, 10, 3));

        Random seeded = new Random(13L);
        Random ref = new Random(13L);
        int huge = ChestGenHooksHelper.rollStackSize(seeded, 0, Integer.MAX_VALUE, Integer.MAX_VALUE);
        assertEquals(ref.nextInt() & Integer.MAX_VALUE, huge);

        Random maxIntChoices = new Random(13L);
        Random maxIntRef = new Random(13L);
        assertEquals(maxIntRef.nextInt(Integer.MAX_VALUE),
                ChestGenHooksHelper.rollStackSize(maxIntChoices, 0, Integer.MAX_VALUE - 1, Integer.MAX_VALUE));

        Random narrow = new Random(19L);
        Random narrowRef = new Random(19L);
        assertEquals(2 + narrowRef.nextInt(4), ChestGenHooksHelper.rollStackSize(narrow, 2, 5, 64));
        assertEquals(3, ChestGenHooksHelper.rollStackSize(new Random(19L), 2, 5, 3));
    }

    @Property
    void rolledStackSizeRespectsBoundsAndStackLimit(
            @ForAll long seed,
            @ForAll @IntRange(min = 0, max = 1000) int min,
            @ForAll @IntRange(min = 0, max = 1000) int span,
            @ForAll @IntRange(min = 1, max = 64) int limit) {
        int max = min + span;
        int actual = ChestGenHooksHelper.rollStackSize(new Random(seed), min, max, limit);
        assertTrue(actual >= Math.min(min, limit));
        assertTrue(actual <= Math.min(max, limit));
    }
}
