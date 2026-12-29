package gregtech.common.mui.clipboard;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ClipboardLayoutTest {

    @Test
    void allRowsFaceTheViewerOnEveryWall() {
        double u = (3 + 13.5 / 17) / 16;
        for (int row = 0; row < 8; row++) {
            double y = (14.25 - (44.5 + 20 * row) / 17) / 16;
            assertEquals(row, ClipboardLayout.hit(EnumFacing.SOUTH, u, y, 0.02));
            assertEquals(row, ClipboardLayout.hit(EnumFacing.NORTH, 1 - u, y, 0.98));
            assertEquals(row, ClipboardLayout.hit(EnumFacing.EAST, 0.02, y, 1 - u));
            assertEquals(row, ClipboardLayout.hit(EnumFacing.WEST, 0.98, y, u));
        }
    }

    @Test
    void arrowsRemainDistinctAndPaperGapsDoNothing() {
        assertEquals(ClipboardLayout.PREVIOUS, south(30.5, 200.5));
        assertEquals(ClipboardLayout.PREVIOUS, south(45.5, 215.5));
        assertEquals(ClipboardLayout.NEXT, south(124.5, 200.5));
        assertEquals(ClipboardLayout.NEXT, south(139.5, 215.5));
        assertEquals(ClipboardLayout.MISS, south(85, 208));
        assertEquals(ClipboardLayout.MISS, south(13, 53));
        assertEquals(ClipboardLayout.MISS, south(23, 44));
        assertEquals(ClipboardLayout.MISS, south(13, 198));
        assertEquals(ClipboardLayout.MISS, south(131, 216.5));
        assertEquals(ClipboardLayout.MISS, ClipboardLayout.hit(EnumFacing.UP, 0.24, 0.73, 0.02));
    }

    @Test
    void hitRectanglesIncludeOnlyTheirTopAndLeftEdges() {
        assertEquals(0, south(6, 37));
        assertEquals(0, south(20.999, 51.999));
        assertEquals(ClipboardLayout.MISS, south(21, 37));
        assertEquals(ClipboardLayout.MISS, south(6, 52));
        assertEquals(ClipboardLayout.PREVIOUS, south(30, 200));
        assertEquals(ClipboardLayout.MISS, south(46, 200));
        assertEquals(ClipboardLayout.NEXT, south(124, 200));
        assertEquals(ClipboardLayout.MISS, south(140, 200));
        assertEquals(ClipboardLayout.MISS, south(124, 216));
    }

    @Test
    void raysFromTheRoomHitTheExposedFaceOfEachPaper() {
        Vec3d center = new Vec3d(0.5, 0.5, 0.5);
        for (EnumFacing support : EnumFacing.HORIZONTALS) {
            AxisAlignedBB paper = ClipboardLayout.paper(support);
            Vec3d end = center.add(support.getXOffset(), 0, support.getZOffset());
            RayTraceResult hit = paper.calculateIntercept(center, end);
            assertNotNull(hit);
            assertEquals(support.getOpposite(), hit.sideHit);
            assertEquals(0.5 - ClipboardLayout.DEPTH, center.distanceTo(hit.hitVec), 1e-6);
        }
    }

    private static int south(double x, double y) {
        return ClipboardLayout.hit(EnumFacing.SOUTH, (3 + x / 17) / 16, (14.25 - y / 17) / 16, 0.02);
    }
}
