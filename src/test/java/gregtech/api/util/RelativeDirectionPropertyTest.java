package gregtech.api.util;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class RelativeDirectionPropertyTest {

    private static int crossDot(EnumFacing a, EnumFacing b, EnumFacing c) {
        int cx = a.getYOffset() * b.getZOffset() - a.getZOffset() * b.getYOffset();
        int cy = a.getZOffset() * b.getXOffset() - a.getXOffset() * b.getZOffset();
        int cz = a.getXOffset() * b.getYOffset() - a.getYOffset() * b.getXOffset();
        return cx * c.getXOffset() + cy * c.getYOffset() + cz * c.getZOffset();
    }

    @Property
    void relativeBasisIsOrthogonalAndFlippedInvertsHandedness(@ForAll EnumFacing front,
                                                              @ForAll @IntRange(min = 0, max = 3) int upIndex,
                                                              @ForAll boolean flipped) {
        EnumFacing up = EnumFacing.HORIZONTALS[upIndex];
        EnumFacing relUp = RelativeDirection.UP.getRelativeFacing(front, up, flipped);
        EnumFacing relDown = RelativeDirection.DOWN.getRelativeFacing(front, up, flipped);
        EnumFacing relLeft = RelativeDirection.LEFT.getRelativeFacing(front, up, flipped);
        EnumFacing relRight = RelativeDirection.RIGHT.getRelativeFacing(front, up, flipped);
        EnumFacing relFront = RelativeDirection.FRONT.getRelativeFacing(front, up, flipped);
        EnumFacing relBack = RelativeDirection.BACK.getRelativeFacing(front, up, flipped);
        assertEquals(relUp.getOpposite(), relDown);
        assertEquals(relLeft.getOpposite(), relRight);
        assertEquals(relFront.getOpposite(), relBack);
        assertNotEquals(relUp.getAxis(), relLeft.getAxis());
        assertNotEquals(relUp.getAxis(), relFront.getAxis());
        assertNotEquals(relLeft.getAxis(), relFront.getAxis());
        int det = crossDot(relRight, relUp, relFront);
        assertEquals(flipped ? 1 : -1, Math.abs(det) == 1 ? det : 0);
    }

    @Property
    void setActualRelativeOffsetMatchesRelativeFacingBasis(@ForAll EnumFacing front,
                                                           @ForAll @IntRange(min = 0, max = 3) int upIndex,
                                                           @ForAll boolean flipped,
                                                           @ForAll @IntRange(min = -4, max = 4) int x,
                                                           @ForAll @IntRange(min = -4, max = 4) int y,
                                                           @ForAll @IntRange(min = -4, max = 4) int z) {
        EnumFacing up = EnumFacing.HORIZONTALS[upIndex];
        EnumFacing effUp = (front.getAxis() != EnumFacing.Axis.Y && up.getAxis() == EnumFacing.Axis.X) ?
                up.getOpposite() : up;
        RelativeDirection[] dirs = { RelativeDirection.RIGHT, RelativeDirection.DOWN, RelativeDirection.BACK };
        EnumFacing d0 = dirs[0].getRelativeFacing(front, effUp, flipped);
        EnumFacing d1 = dirs[1].getRelativeFacing(front, effUp, flipped);
        EnumFacing d2 = dirs[2].getRelativeFacing(front, effUp, flipped);
        BlockPos combined = RelativeDirection.setActualRelativeOffset(x, y, z, front, up, flipped, dirs);
        assertEquals(d0.getXOffset() * x + d1.getXOffset() * y + d2.getXOffset() * z, combined.getX());
        assertEquals(d0.getYOffset() * x + d1.getYOffset() * y + d2.getYOffset() * z, combined.getY());
        assertEquals(d0.getZOffset() * x + d1.getZOffset() * y + d2.getZOffset() * z, combined.getZ());
        BlockPos origin = new BlockPos(1, 2, 3);
        EnumFacing rUp = RelativeDirection.UP.getRelativeFacing(front, up, flipped);
        EnumFacing rLeft = RelativeDirection.LEFT.getRelativeFacing(front, up, flipped);
        EnumFacing rFront = RelativeDirection.FRONT.getRelativeFacing(front, up, flipped);
        BlockPos expected = origin.offset(rUp, x).offset(rLeft, y).offset(rFront, z);
        assertEquals(expected, RelativeDirection.offsetPos(origin, front, up, flipped, x, y, z));
    }
}
