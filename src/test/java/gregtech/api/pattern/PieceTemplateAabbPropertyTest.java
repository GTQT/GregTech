package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class PieceTemplateAabbPropertyTest {

    @Provide
    Arbitrary<EnumFacing> horizontals() {
        return Arbitraries.of(EnumFacing.HORIZONTALS);
    }

    @Property(tries = 100)
    void allRotatedTemplateCellsLieInsideComputedWorldAabb(
            @ForAll("horizontals") EnumFacing front, @ForAll("horizontals") EnumFacing up,
            @ForAll boolean flipped, @ForAll @IntRange(min = 1, max = 3) int w,
            @ForAll @IntRange(min = 1, max = 3) int h, @ForAll @IntRange(min = 1, max = 3) int d,
            @ForAll @IntRange(min = 0, max = 2) int margin) {
        RelativeDirection[] dirs = {RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK};
        PieceTemplate tpl = buildTemplate(w, h, d, dirs);
        StructureOrientation orient = StructureOrientation.of(front, front, up, flipped, true);
        BlockPos origin = new BlockPos(10, 20, -5);
        BlockPos[] box = tpl.computeWorldAABB(origin, orient, margin);
        PieceTemplate.CenterOffset co = tpl.getCenterOffset();
        assertEquals(d / 2 + (d / 2 > 0 ? 2 : 0), co.maxZ());
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int z = -co.maxZ(); z < tpl.getMaxExpandedFingerLength() - co.minZ(); z++) {
            for (int y = -co.y(); y < h - co.y(); y++) {
                for (int x = -co.x(); x < w - co.x(); x++) {
                    BlockPos p = origin.add(RelativeDirection.setActualRelativeOffset(x, y, z, front, up, flipped, dirs));
                    minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX());
                    minY = Math.min(minY, p.getY()); maxY = Math.max(maxY, p.getY());
                    minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ());
                }
            }
        }
        assertEquals(new BlockPos(minX - margin, minY - margin, minZ - margin), box[0]);
        assertEquals(new BlockPos(maxX + margin, maxY + margin, maxZ + margin), box[1]);
    }

    @Test
    void recordEqualityAndEmptyTemplateAabbCoverAllFields() {
        PieceTemplate.AisleDef a1 = new PieceTemplate.AisleDef(1, 2, "c");
        assertEquals(a1, new PieceTemplate.AisleDef(1, 2, "c"));
        assertNotEquals(a1, new PieceTemplate.AisleDef(0, 2, "c"));
        assertNotEquals(a1, new PieceTemplate.AisleDef(1, 3, "c"));
        assertNotEquals(a1, new PieceTemplate.AisleDef(1, 2, "d"));
        PieceTemplate.CenterOffset o1 = new PieceTemplate.CenterOffset(1, 2, 3, 4, 5);
        assertEquals(o1, new PieceTemplate.CenterOffset(1, 2, 3, 4, 5));
        assertNotEquals(o1, new PieceTemplate.CenterOffset(0, 2, 3, 4, 5));
        assertNotEquals(o1, new PieceTemplate.CenterOffset(1, 0, 3, 4, 5));
        assertNotEquals(o1, new PieceTemplate.CenterOffset(1, 2, 0, 4, 5));
        assertNotEquals(o1, new PieceTemplate.CenterOffset(1, 2, 3, 0, 5));
        assertNotEquals(o1, new PieceTemplate.CenterOffset(1, 2, 3, 4, 0));
        RelativeDirection[] dirs = new RelativeDirection[]{
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK};
        PieceTemplate empty = new PieceTemplate(new IStructureElement<?>[0][][], dirs,
                new int[0][2], null, new int[]{0, 0, 0, 0, 0}, null);
        BlockPos origin = new BlockPos(3, 4, 5);
        BlockPos[] box = empty.computeWorldAABB(origin,
                StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false), 2);
        assertEquals(origin.add(-2, -2, -2), box[0]);
        assertEquals(origin.add(2, 2, 2), box[1]);
        assertTrue(empty.getXLength() == 0 && empty.getYLength() == 0 && empty.getZLength() == 0);
    }

    private static PieceTemplate buildTemplate(int w, int h, int d, RelativeDirection[] dirs) {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        IStructureElement<?> filler = Mockito.mock(IStructureElement.class);
        IStructureElement<?>[][][] elems = new IStructureElement<?>[d][h][w];
        int[][] reps = new int[d][2];
        int cx = w / 2, cy = h / 2, cz = d / 2;
        for (int z = 0; z < d; z++) {
            reps[z] = new int[]{1, z == 0 ? 3 : 1};
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    elems[z][y][x] = (x == cx && y == cy && z == cz) ? center : filler;
                }
            }
        }
        return new PieceTemplate(elems, dirs, reps, null, null, null);
    }
}
