package gregtech.api.pattern;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureSizeDescriptorPropertyTest {

    @Test
    void validatesBoundsDefensivelyCopiesListAndImplementsValueEquality() {
        StructureSizeDescriptor.PieceSize fixed = new StructureSizeDescriptor.PieceSize("core", 5, 3, 9, 9);
        assertThrows(IllegalArgumentException.class,
                () -> new StructureSizeDescriptor.PieceSize("bad", -1, 1, 1, 1, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new StructureSizeDescriptor.PieceSize("bad", 2, 1, 1, 1, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> StructureSizeDescriptor.of(Collections.emptyList()));

        List<StructureSizeDescriptor.PieceSize> list = new ArrayList<>(Collections.singletonList(fixed));
        StructureSizeDescriptor desc = StructureSizeDescriptor.of(list);
        list.clear();
        assertEquals(1, desc.getPieceSizes().size());
        assertTrue(desc.isFixed());
        assertEquals(desc, desc);
        assertNotEquals(desc, "x");
        assertNotEquals(desc, null);
        assertEquals(5, desc.getPalmMin());
        assertEquals(3, desc.getThumbMin());
        assertEquals("5", desc.getFormattedPalm());
        assertEquals("3", desc.getFormattedThumb());
        assertEquals("9", desc.getFormattedFinger());
        assertEquals("5 x 3 x 9", desc.formatTooltip());
        assertEquals(desc, StructureSizeDescriptor.of(Collections.singletonList(
                new StructureSizeDescriptor.PieceSize("core", 5, 3, 9, 9))));
        assertEquals(desc.hashCode(), StructureSizeDescriptor.of(Collections.singletonList(fixed)).hashCode());
        assertNotEquals(desc, StructureSizeDescriptor.of(Collections.singletonList(
                new StructureSizeDescriptor.PieceSize("other", 5, 3, 9, 9))));
    }

    @Test
    void formatsRangesAndValidatesPieceSizeIsFixed() {
        StructureSizeDescriptor ranged = StructureSizeDescriptor.of(Collections.singletonList(
                new StructureSizeDescriptor.PieceSize("r", 2, 5, 3, 4, 6, 9)));
        assertFalse(ranged.isFixed());
        assertEquals("2..5", ranged.getFormattedPalm());
        assertEquals("3..4", ranged.getFormattedThumb());
        assertEquals("6..9", ranged.getFormattedFinger());
        assertEquals("2..5 x 3..4 x 6..9", ranged.formatTooltip());
        assertFalse(StructureSizeDescriptor.of(Collections.singletonList(
                new StructureSizeDescriptor.PieceSize("t", 2, 2, 3, 4, 6, 6))).isFixed());
        assertFalse(StructureSizeDescriptor.of(Arrays.asList(
                new StructureSizeDescriptor.PieceSize("a", 1, 1, 1, 1),
                new StructureSizeDescriptor.PieceSize("b", 1, 1, 1, 1))).isFixed());
        StructureSizeDescriptor saturated = StructureSizeDescriptor.of(Arrays.asList(
                new StructureSizeDescriptor.PieceSize("a", 1, 1, Integer.MAX_VALUE, Integer.MAX_VALUE),
                new StructureSizeDescriptor.PieceSize("b", 1, 1, 10, 10)));
        assertEquals(Integer.MAX_VALUE, saturated.getFingerMin());
        assertEquals(Integer.MAX_VALUE, saturated.getFingerMax());
    }

    @Test
    void pieceSizeCoversGettersInvalidBoundsAndEquality() {
        StructureSizeDescriptor.PieceSize ps = new StructureSizeDescriptor.PieceSize("core", 2, 5, 3, 4, 6, 9);
        assertEquals("core", ps.getPieceName());
        assertEquals(2, ps.getPalmMin());
        assertEquals(5, ps.getPalmMax());
        assertEquals(5, ps.getPalm());
        assertEquals(3, ps.getThumbMin());
        assertEquals(4, ps.getThumbMax());
        assertEquals(4, ps.getThumb());
        assertEquals(6, ps.getFingerMin());
        assertEquals(9, ps.getFingerMax());
        assertEquals(ps, ps);
        assertNotEquals(ps, "core");
        assertNotEquals(ps, null);
        assertNotEquals(ps, new StructureSizeDescriptor.PieceSize("x", 2, 5, 3, 4, 6, 9));
        assertNotEquals(ps, new StructureSizeDescriptor.PieceSize("core", 1, 5, 3, 4, 6, 9));
        assertNotEquals(ps, new StructureSizeDescriptor.PieceSize("core", 2, 6, 3, 4, 6, 9));
        assertNotEquals(ps, new StructureSizeDescriptor.PieceSize("core", 2, 5, 2, 4, 6, 9));
        assertNotEquals(ps, new StructureSizeDescriptor.PieceSize("core", 2, 5, 3, 5, 6, 9));
        assertNotEquals(ps, new StructureSizeDescriptor.PieceSize("core", 2, 5, 3, 4, 5, 9));
        assertNotEquals(ps, new StructureSizeDescriptor.PieceSize("core", 2, 5, 3, 4, 6, 8));
        assertThrows(IllegalArgumentException.class, () -> new StructureSizeDescriptor.PieceSize("b", 0, 0, -1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new StructureSizeDescriptor.PieceSize("b", 0, 0, 2, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new StructureSizeDescriptor.PieceSize("b", 0, 0, 0, 0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new StructureSizeDescriptor.PieceSize("b", 0, 0, 0, 0, 2, 1));
    }

    @Property(tries = 100)
    void aggregateBoundsTakeAxisMaxAndFingerSum(
            @ForAll @Size(min = 1, max = 5) List<@IntRange(min = 1, max = 50) Integer> palms,
            @ForAll @Size(min = 1, max = 5) List<@IntRange(min = 1, max = 50) Integer> thumbs,
            @ForAll @Size(min = 1, max = 5) List<@IntRange(min = 0, max = 50) Integer> fingers) {
        int count = Math.min(palms.size(), Math.min(thumbs.size(), fingers.size()));
        List<StructureSizeDescriptor.PieceSize> sizes = new ArrayList<>(count);
        int expPalm = 0, expThumb = 0, expFinger = 0;
        for (int i = 0; i < count; i++) {
            sizes.add(new StructureSizeDescriptor.PieceSize(
                    "p" + i, palms.get(i), thumbs.get(i), fingers.get(i), fingers.get(i) + 1));
            expPalm = Math.max(expPalm, palms.get(i));
            expThumb = Math.max(expThumb, thumbs.get(i));
            expFinger += fingers.get(i);
        }
        StructureSizeDescriptor desc = StructureSizeDescriptor.of(sizes);
        assertEquals(expPalm, desc.getPalmMax());
        assertEquals(expThumb, desc.getThumbMax());
        assertEquals(expFinger, desc.getFingerMin());
        assertEquals(expFinger + count, desc.getFingerMax());
    }
}
