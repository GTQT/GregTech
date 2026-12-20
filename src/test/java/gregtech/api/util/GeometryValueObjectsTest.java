package gregtech.api.util;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeometryValueObjectsTest {

    @Test
    void positionAndSizeSupportArithmeticEqualityAndToString() {
        Position a = new Position(3, 4);
        Position b = new Position(1, -2);
        Size s = new Size(5, 6);
        assertEquals(3, a.getX());
        assertEquals(4, a.getY());
        assertEquals(new Position(4, 2), a.add(b));
        assertEquals(new Position(2, 6), a.subtract(b));
        assertEquals(new Position(8, 10), a.add(s));
        assertEquals(5, s.getWidth());
        assertEquals(6, s.getHeight());
        assertEquals(a, a);
        assertNotEquals(a, null);
        assertEquals(s, s);
        assertNotEquals(s, null);
        assertNotEquals(a, "not a pos");
        assertNotEquals(a, new Position(3, 5));
        assertNotEquals(s, "not a size");
        assertNotEquals(s, new Size(5, 7));
        assertTrue(a.toString().contains("x=3"));
        assertTrue(s.toString().contains("width=5"));
    }

    @Test
    void positionedRectHandlesCornerOrderingContainmentAndCrossOverlap() {
        PositionedRect rect = new PositionedRect(new Position(10, 20), new Position(2, 4));
        assertEquals(new Position(2, 4), rect.getPosition());
        assertEquals(new Size(8, 16), rect.getSize());
        assertTrue(rect.intersects(new Position(2, 4)));
        assertTrue(rect.intersects(new Position(10, 20)));
        assertFalse(rect.intersects(new Position(1, 4)));
        assertFalse(rect.intersects(new Position(11, 20)));
        assertFalse(rect.intersects(new Position(2, 3)));
        assertFalse(rect.intersects(new Position(2, 21)));
        PositionedRect inner = new PositionedRect(4, 6, 2, 2);
        assertTrue(inner.intersects(rect));
        assertTrue(rect.intersects(inner));
        PositionedRect hBar = new PositionedRect(0, 5, 10, 2);
        PositionedRect vBar = new PositionedRect(4, 0, 2, 10);
        assertTrue(hBar.intersects(vBar));
        assertTrue(vBar.intersects(hBar));
        assertFalse(hBar.intersects(new PositionedRect(20, 5, 2, 2)));
        assertFalse(hBar.intersects(new PositionedRect(0, 20, 2, 2)));
        assertEquals(rect, rect);
        assertEquals(rect, new PositionedRect(2, 4, 8, 16));
        assertNotEquals(rect, new PositionedRect(3, 4, 8, 16));
        assertNotEquals(rect, new PositionedRect(2, 4, 9, 16));
        assertNotEquals(rect, "not a rect");
        assertTrue(rect.toString().contains("position="));
    }

    @Test
    void facingPosSnapshotsMutableBlockPosAndHandlesNulls() {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(1, 2, 3);
        FacingPos fp = new FacingPos(mutable, EnumFacing.NORTH);
        mutable.setPos(9, 9, 9);
        assertEquals(new BlockPos(1, 2, 3), fp.getPos());
        assertEquals(EnumFacing.NORTH, fp.getFacing());
        FacingPos nullPos = new FacingPos(null, EnumFacing.UP);
        FacingPos nullFacing = new FacingPos(new BlockPos(1, 2, 3), null);
        assertEquals(nullPos, new FacingPos(null, EnumFacing.UP));
        assertEquals(nullPos.hashCode(), new FacingPos(null, EnumFacing.UP).hashCode());
        assertNotEquals(fp, nullFacing);
        assertNotEquals(fp, null);
        assertNotEquals(fp, "other");
        assertEquals(fp, fp);
    }

    @Property
    void positionedRectEqualsHashAndIntersectsAreConsistent(@ForAll @IntRange(min = -50, max = 50) int x1,
                                                            @ForAll @IntRange(min = -50, max = 50) int y1,
                                                            @ForAll @IntRange(min = 0, max = 30) int w1,
                                                            @ForAll @IntRange(min = 0, max = 30) int h1,
                                                            @ForAll @IntRange(min = -50, max = 50) int x2,
                                                            @ForAll @IntRange(min = -50, max = 50) int y2,
                                                            @ForAll @IntRange(min = 0, max = 30) int w2,
                                                            @ForAll @IntRange(min = 0, max = 30) int h2) {
        PositionedRect r1 = new PositionedRect(x1, y1, w1, h1);
        PositionedRect r2 = new PositionedRect(x2, y2, w2, h2);
        assertEquals(r1.equals(r2), r2.equals(r1));
        assertEquals(r1.intersects(r2), r2.intersects(r1));
        assertEquals(r1.hashCode(), new PositionedRect(x1, y1, w1, h1).hashCode());
        assertEquals(r1, new PositionedRect(x1, y1, w1, h1));
        assertTrue(r1.intersects(r1));
    }
}
