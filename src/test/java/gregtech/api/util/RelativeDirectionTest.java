package gregtech.api.util;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RelativeDirectionTest {

    @Test
    void actualFacingAndVec3iMatchCardinalDirections() {
        assertEquals(6, RelativeDirection.ALL_FACINGS.length);
        assertEquals(EnumFacing.UP, RelativeDirection.UP.getActualFacing(EnumFacing.NORTH));
        assertEquals(EnumFacing.DOWN, RelativeDirection.DOWN.apply(EnumFacing.EAST));
        assertEquals(EnumFacing.WEST, RelativeDirection.LEFT.apply(EnumFacing.NORTH));
        assertEquals(EnumFacing.EAST, RelativeDirection.RIGHT.apply(EnumFacing.NORTH));
        assertEquals(EnumFacing.NORTH, RelativeDirection.FRONT.apply(EnumFacing.NORTH));
        assertEquals(EnumFacing.SOUTH, RelativeDirection.BACK.apply(EnumFacing.NORTH));
        assertEquals(EnumFacing.EAST.getDirectionVec(), RelativeDirection.RIGHT.applyVec3i(EnumFacing.NORTH));
    }

    @Test
    void offsetPosReturnsSameInstanceForZeroAndOffsetsOtherwise() {
        BlockPos origin = new BlockPos(5, 6, 7);
        assertEquals(origin, RelativeDirection.offsetPos(origin, EnumFacing.NORTH, EnumFacing.NORTH, false, 0, 0, 0));
        BlockPos moved = RelativeDirection.offsetPos(origin, EnumFacing.NORTH, EnumFacing.NORTH, false, 2, 3, 4);
        assertEquals(new BlockPos(2, 8, 3), moved);
    }

    @Test
    void simulateAxisRotationCoversHorizontalVerticalAndFlipTransitions() {
        assertEquals(EnumFacing.EAST,
                RelativeDirection.simulateAxisRotation(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.EAST));
        assertEquals(EnumFacing.WEST,
                RelativeDirection.simulateAxisRotation(EnumFacing.EAST, EnumFacing.NORTH, EnumFacing.WEST));
        assertEquals(EnumFacing.SOUTH,
                RelativeDirection.simulateAxisRotation(EnumFacing.UP, EnumFacing.NORTH, EnumFacing.NORTH));
        assertEquals(EnumFacing.NORTH,
                RelativeDirection.simulateAxisRotation(EnumFacing.DOWN, EnumFacing.NORTH, EnumFacing.NORTH));
        assertEquals(EnumFacing.NORTH,
                RelativeDirection.simulateAxisRotation(EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH));
        assertEquals(EnumFacing.WEST,
                RelativeDirection.simulateAxisRotation(EnumFacing.UP, EnumFacing.NORTH, EnumFacing.EAST));
        assertEquals(EnumFacing.EAST,
                RelativeDirection.simulateAxisRotation(EnumFacing.UP, EnumFacing.NORTH, EnumFacing.WEST));
        assertEquals(EnumFacing.SOUTH,
                RelativeDirection.simulateAxisRotation(EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH));
    }

    @Test
    void simulateAxisRotationInvertsVerticalToHorizontalTransitions() {
        for (EnumFacing vertical : new EnumFacing[] { EnumFacing.UP, EnumFacing.DOWN }) {
            for (EnumFacing horiz : EnumFacing.HORIZONTALS) {
                for (EnumFacing up : EnumFacing.HORIZONTALS) {
                    EnumFacing rotated = RelativeDirection.simulateAxisRotation(vertical, horiz, up);
                    EnumFacing restored = RelativeDirection.simulateAxisRotation(horiz, vertical, rotated);
                    assertEquals(up, restored);
                }
            }
        }
    }

    @Test
    void getSorterOrdersCoordinatesAlongRelativeFacing() {
        BlockPos a = new BlockPos(1, 2, 3);
        BlockPos b = new BlockPos(4, 5, 6);
        assertEquals(2, RelativeDirection.UP.getSorter(EnumFacing.NORTH, EnumFacing.NORTH, false).apply(a));
        assertEquals(-2, RelativeDirection.DOWN.getSorter(EnumFacing.NORTH, EnumFacing.NORTH, false).apply(a));
        assertEquals(4, RelativeDirection.RIGHT.getSorter(EnumFacing.NORTH, EnumFacing.NORTH, false).apply(b));
        assertEquals(-4, RelativeDirection.LEFT.getSorter(EnumFacing.NORTH, EnumFacing.NORTH, false).apply(b));
        assertEquals(-3, RelativeDirection.FRONT.getSorter(EnumFacing.NORTH, EnumFacing.NORTH, false).apply(a));
        assertEquals(6, RelativeDirection.BACK.getSorter(EnumFacing.NORTH, EnumFacing.NORTH, false).apply(b));
    }
}
