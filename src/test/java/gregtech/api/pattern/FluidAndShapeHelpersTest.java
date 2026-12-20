package gregtech.api.pattern;

import gregtech.api.util.RelativeDirection;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidAndShapeHelpersTest {

    @Test
    void fluidFillHelperCoversAllClassificationTruthTables() {
        assertEquals(FluidStructureFillHelper.CELL_STILL_MATCH,
                FluidStructureFillHelper.classifyFluidCell(true, false, false));
        assertEquals(FluidStructureFillHelper.CELL_NEEDS_FILL,
                FluidStructureFillHelper.classifyFluidCell(false, true, false));
        assertEquals(FluidStructureFillHelper.CELL_NEEDS_FILL,
                FluidStructureFillHelper.classifyFluidCell(false, false, true));
        assertEquals(FluidStructureFillHelper.CELL_MISMATCH,
                FluidStructureFillHelper.classifyFluidCell(false, false, false));

        assertEquals(FluidStructureFillHelper.FILL_WAIT_RETRY,
                FluidStructureFillHelper.classifyFillTarget(false, true, true, true));
        assertEquals(FluidStructureFillHelper.FILL_SKIP_ALREADY_STILL,
                FluidStructureFillHelper.classifyFillTarget(true, true, false, false));
        assertEquals(FluidStructureFillHelper.FILL_PLACE,
                FluidStructureFillHelper.classifyFillTarget(true, false, true, false));
        assertEquals(FluidStructureFillHelper.FILL_DROP_INVALID,
                FluidStructureFillHelper.classifyFillTarget(true, false, false, false));

        assertTrue(FluidStructureFillHelper.hasFullBucket(1000, 1000));
        assertFalse(FluidStructureFillHelper.hasFullBucket(999, 1000));
        assertFalse(FluidStructureFillHelper.hasFullBucket(1000, 0));
        assertTrue(FluidStructureFillHelper.shouldCommitRemoval(true, true));
        assertFalse(FluidStructureFillHelper.shouldCommitRemoval(true, false));
    }

    @Provide
    Arbitrary<RelativeDirection> directions() {
        return Arbitraries.of(RelativeDirection.values());
    }

    @Property(tries = 100)
    void orthogonalDirectionsMatchAxisBitDistinctness(
            @ForAll("directions") RelativeDirection a,
            @ForAll("directions") RelativeDirection b,
            @ForAll("directions") RelativeDirection c) {
        int mask = StructureShapeGeometryHelper.directionAxisBit(a)
                | StructureShapeGeometryHelper.directionAxisBit(b)
                | StructureShapeGeometryHelper.directionAxisBit(c);
        if (mask == 0x7) {
            StructureShapeGeometryHelper.validateOrthogonalDirections(a, b, c);
        } else {
            assertThrows(IllegalArgumentException.class,
                    () -> StructureShapeGeometryHelper.validateOrthogonalDirections(a, b, c));
        }
    }

    @Test
    void shapeGeometryValidatesRectangularBoundsAndExposedFacingMasks() {
        assertArrayEquals(new int[]{3, 2, 1},
                StructureShapeGeometryHelper.validateRectangularShape(new String[][]{{"AAA", "BBB"}}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(null));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(new String[0][]));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(new String[][]{null}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(new String[][]{{}}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(new String[][]{{null}}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(new String[][]{{""}}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(new String[][]{{"AA"}, null}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(new String[][]{{"AA"}, {"AA", "BB"}}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(new String[][]{{"AA", null}}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.validateRectangularShape(new String[][]{{"AA", "A"}}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureShapeGeometryHelper.directionAxisBit(null));
    }

    @Test
    void shapeGeometryComputesOffsetsBoundsAndExposedFacings() {
        assertArrayEquals(new int[]{2, 0, 0}, StructureShapeGeometryHelper.computeAdditionOffset(-3, 2, 0));
        assertArrayEquals(new int[]{3, 2, 0}, StructureShapeGeometryHelper.computeBoundExtents(-3, 2, 0));
        assertEquals(2, StructureShapeGeometryHelper.findExposedFacing(
                4, i -> i >= 1, i -> i == 1));
        for (int mask = 0; mask < 64; mask++) {
            final int m = mask;
            int found = StructureShapeGeometryHelper.findExposedFacing(
                    6, i -> (m & (1 << i)) != 0, i -> false);
            assertEquals(mask == 0 ? -1 : Integer.numberOfTrailingZeros(mask), found);
        }
    }
}
