package gregtech.api.pattern.element;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureCompilerGeometryHelperTest {

    @Test
    void dimensionsAndRectangularValidation() {
        assertArrayEquals(new int[]{0, 0, 0}, StructureCompilerGeometryHelper.dimensions(null));
        assertArrayEquals(new int[]{0, 0, 0}, StructureCompilerGeometryHelper.dimensions(new String[0][]));
        assertArrayEquals(new int[]{0, 0, 0}, StructureCompilerGeometryHelper.dimensions(new String[][]{null}));
        assertArrayEquals(new int[]{0, 1, 1}, StructureCompilerGeometryHelper.dimensions(new String[][]{{null}}));
        assertArrayEquals(new int[]{3, 2, 1},
                StructureCompilerGeometryHelper.dimensions(new String[][]{{"AAA", "BBB"}}));
        assertFalse(StructureCompilerGeometryHelper.isRectangular(null));
        assertFalse(StructureCompilerGeometryHelper.isRectangular(new String[][]{{"AA", "A"}}));
        assertTrue(StructureCompilerGeometryHelper.isRectangular(new String[][]{{"AA", "BB"}}));
    }

    @Test
    void analyzeShapeFlagsClassifiesUniformShellLayeredRaggedAndEmpty() {
        assertEquals(StructureCompilerGeometryHelper.MASK_TENSOR_PRODUCT
                | StructureCompilerGeometryHelper.MASK_AXIS_SEPARABLE,
                StructureCompilerGeometryHelper.analyzeShapeFlags(new String[0][], new int[]{0}, c -> true));
        assertEquals(0, StructureCompilerGeometryHelper.analyzeShapeFlags(
                new String[][]{{"AA", "A"}}, new int[]{0}, c -> true));
        assertEquals(0, StructureCompilerGeometryHelper.analyzeShapeFlags(
                new String[][]{{"  ", "  "}}, new int[]{0}, c -> true));

        int uniform = StructureCompilerGeometryHelper.analyzeShapeFlags(
                new String[][]{{"AA", "AA"}, {"AA", "AA"}}, new int[]{0, 2}, c -> true);
        assertTrue(StructureCompilerGeometryHelper.isTensorProductFlag(uniform));
        assertTrue(StructureCompilerGeometryHelper.isAxisSeparableFlag(uniform));

        String[][] shell = new String[][]{
                {"AAA", "AAA", "AAA"},
                {"AAA", "A A", "AAA"},
                {"AAA", "AAA", "AAA"}
        };
        int shellFlags = StructureCompilerGeometryHelper.analyzeShapeFlags(shell, new int[]{0, 1, 2}, c -> true);
        assertFalse(StructureCompilerGeometryHelper.isTensorProductFlag(shellFlags));
        assertTrue(StructureCompilerGeometryHelper.isAxisSeparableFlag(shellFlags));

        String[][] layered = new String[][]{{"AA", "AA"}, {"  ", "  "}, {"BB", "BB"}};
        int layeredFlags = StructureCompilerGeometryHelper.analyzeShapeFlags(layered, new int[]{2}, c -> true);
        assertTrue(StructureCompilerGeometryHelper.isAxisSeparableFlag(layeredFlags));
    }

    @Test
    void pickStrategyAndMergeAbilityLimitPreserveFiniteMax() {
        assertEquals(StructureCompilerGeometryHelper.STRATEGY_SLIDING_1D,
                StructureCompilerGeometryHelper.pickStrategyCode(1, false));
        assertEquals(StructureCompilerGeometryHelper.STRATEGY_INDEPENDENT_1D,
                StructureCompilerGeometryHelper.pickStrategyCode(2, true));
        assertEquals(StructureCompilerGeometryHelper.STRATEGY_NESTED_BACKTRACKING,
                StructureCompilerGeometryHelper.pickStrategyCode(2, false));

        assertArrayEquals(new int[]{0, -1}, StructureCompilerGeometryHelper.mergeAbilityLimit(null, -2, -1));
        assertArrayEquals(new int[]{2, 4}, StructureCompilerGeometryHelper.mergeAbilityLimit(new int[]{1, 4}, 2, -1));
        assertArrayEquals(new int[]{2, 0}, StructureCompilerGeometryHelper.mergeAbilityLimit(new int[]{1, 0}, 2, -1));
        assertArrayEquals(new int[]{2, -1}, StructureCompilerGeometryHelper.mergeAbilityLimit(new int[]{1, -1}, 2, -1));
        assertArrayEquals(new int[]{2, 3}, StructureCompilerGeometryHelper.mergeAbilityLimit(new int[]{1, -1}, 2, 3));
        assertArrayEquals(new int[]{2, 6}, StructureCompilerGeometryHelper.mergeAbilityLimit(new int[]{2, 5}, 1, 6));
    }

    @Test
    void centerOffsetAndSignedExpandLocalPieceBounds() {
        int[] zero = new int[]{0, 0, 0};
        int[] ref = new int[]{1, 2, 3};
        assertArrayEquals(ref, StructureCompilerGeometryHelper.resolveEffectiveCenterOffset(false, zero, ref));
        assertArrayEquals(zero, StructureCompilerGeometryHelper.resolveEffectiveCenterOffset(true, zero, ref));
        assertArrayEquals(new int[]{0, 1, 0},
                StructureCompilerGeometryHelper.resolveEffectiveCenterOffset(false, new int[]{0, 1, 0}, ref));

        int[] bounds = StructureCompilerGeometryHelper.expandLocalPieceBounds(
                10, 20, 30, 3, 2, 4, 1, 0, 1, 2,
                new int[]{0, 1, 2}, new int[][]{{1, 3}, {1, 2}, {1, 1}}, new int[]{-2, 5, 3});
        assertArrayEquals(new int[]{5, 20, 28, 11, 26, 32}, bounds);
    }

    @Test
    void coordinateForAxisAndMaskHelpersCoverEdgeCases() {
        assertEquals(1, StructureCompilerGeometryHelper.coordinateForAxis(0, 1, 2, 3));
        assertEquals(2, StructureCompilerGeometryHelper.coordinateForAxis(1, 1, 2, 3));
        assertEquals(3, StructureCompilerGeometryHelper.coordinateForAxis(2, 1, 2, 3));
        assertEquals(-1, StructureCompilerGeometryHelper.coordinateForAxis(9, 1, 2, 3));
        assertFalse(StructureCompilerGeometryHelper.axisSharesSliceMask(new String[][]{{" "}}, 0));
        assertFalse(StructureCompilerGeometryHelper.hasOnlyFullOrEmptySlices(new String[][]{{"A"}}, 0));
        assertFalse(StructureCompilerGeometryHelper.isBoundaryShellMask(new String[][]{{"A"}}));
    }

    @Test
    void rectangularAndShapeFlagsCoverNullRowsAndNonProbeableSymbols() {
        assertArrayEquals(new int[]{0, 0, 1},
                StructureCompilerGeometryHelper.dimensions(new String[][]{new String[0]}));
        assertFalse(StructureCompilerGeometryHelper.isRectangular(new String[0][]));
        assertFalse(StructureCompilerGeometryHelper.isRectangular(new String[][]{{""}}));
        assertFalse(StructureCompilerGeometryHelper.isRectangular(new String[][]{new String[0]}));
        assertFalse(StructureCompilerGeometryHelper.isRectangular(new String[][]{{"A"}, null}));
        assertFalse(StructureCompilerGeometryHelper.isRectangular(new String[][]{{"A"}, {"A", "B"}}));
        assertFalse(StructureCompilerGeometryHelper.isRectangular(new String[][]{{"AA"}, {null}}));
        assertEquals(StructureCompilerGeometryHelper.MASK_TENSOR_PRODUCT
                        | StructureCompilerGeometryHelper.MASK_AXIS_SEPARABLE,
                StructureCompilerGeometryHelper.analyzeShapeFlags(null, new int[]{0}, c -> true));
        assertEquals(0, StructureCompilerGeometryHelper.analyzeShapeFlags(
                new String[][]{{"AA"}}, new int[]{0}, c -> false));
        assertFalse(StructureCompilerGeometryHelper.isAxisSeparableFlag(0));
        assertFalse(StructureCompilerGeometryHelper.repeatAxesHaveBoundaryCells(
                new String[][]{{"AA"}}, new int[]{-1}));
        assertFalse(StructureCompilerGeometryHelper.repeatAxesHaveBoundaryCells(
                new String[][]{{"AA"}}, new int[]{3}));
        assertFalse(StructureCompilerGeometryHelper.repeatAxesHaveBoundaryCells(
                new String[][]{{""}}, new int[]{0}));
        assertFalse(StructureCompilerGeometryHelper.repeatAxesHaveBoundaryCells(
                new String[][]{{"A "}}, new int[]{0}));
    }

    @Test
    void sliceMasksBoundaryCoordinatesAndCenterOffsetBranches() {
        String[][] sharedZ = new String[][]{{"A ", " A"}, {"  ", "  "}, {"A ", " A"}};
        int flags = StructureCompilerGeometryHelper.analyzeShapeFlags(sharedZ, new int[]{2}, c -> true);
        assertTrue(StructureCompilerGeometryHelper.isAxisSeparableFlag(flags));
        assertFalse(StructureCompilerGeometryHelper.axisSharesSliceMask(new String[][]{{""}}, 0));
        assertTrue(StructureCompilerGeometryHelper.sameSliceMask(new String[][]{{"AB", "CD"}}, 0, 0, 1));
        assertTrue(StructureCompilerGeometryHelper.sameSliceMask(new String[][]{{"AA", "BB"}}, 1, 0, 1));
        assertFalse(StructureCompilerGeometryHelper.sameSliceMask(new String[][]{{"A ", " A"}}, 1, 0, 1));
        assertFalse(StructureCompilerGeometryHelper.isBoundaryCoordinate(0, 1));
        assertFalse(StructureCompilerGeometryHelper.isBoundaryCoordinate(1, 3));
        assertTrue(StructureCompilerGeometryHelper.isBoundaryCoordinate(2, 3));
        assertFalse(StructureCompilerGeometryHelper.hasOnlyFullOrEmptySlices(new String[][]{{"A"}, {"A"}}, 2));
        assertFalse(StructureCompilerGeometryHelper.hasOnlyFullOrEmptySlices(new String[][]{{" "}, {" "}}, 2));

        int[] zero = new int[]{0, 0, 0};
        assertArrayEquals(zero, StructureCompilerGeometryHelper.resolveEffectiveCenterOffset(false, zero, null));
        assertArrayEquals(new int[]{1, 0, 0}, StructureCompilerGeometryHelper.resolveEffectiveCenterOffset(
                false, new int[]{1, 0, 0}, new int[]{9, 9, 9}));
        assertArrayEquals(new int[]{0, 0, 1}, StructureCompilerGeometryHelper.resolveEffectiveCenterOffset(
                false, new int[]{0, 0, 1}, new int[]{9, 9, 9}));
        assertArrayEquals(new int[]{9, 20, 28, 11, 21, 36}, StructureCompilerGeometryHelper.expandLocalPieceBounds(
                10, 20, 30, 3, 2, 4, 1, 0, 1, 2, new int[]{2, 9}, new int[][]{{1, 2}, {1, 2}}, new int[]{4, 5}));
    }

    @Test
    void helperPredicatesCountAndMergeBoundariesKillMutants() {
        assertEquals(2, StructureCompilerGeometryHelper.countFilledInSlice(new String[][]{{"A ", " B"}}, 2, 0));
        assertEquals(0, StructureCompilerGeometryHelper.countFilledInSlice(new String[][]{{"  "}}, 0, 0));
        assertEquals(4, StructureCompilerGeometryHelper.sliceArea(new int[]{2, 2, 3}, 2));
        assertEquals(6, StructureCompilerGeometryHelper.sliceArea(new int[]{2, 2, 3}, 0));
        assertEquals(1, StructureCompilerGeometryHelper.firstNonEmptySlice(new String[][]{{" "}, {"A"}}, 2, 2));
        assertEquals(-1, StructureCompilerGeometryHelper.firstNonEmptySlice(new String[][]{{" "}}, 2, 1));
        assertTrue(StructureCompilerGeometryHelper.isLayeredMask(new String[][]{{"A"}, {" "}, {"B"}}));
        assertFalse(StructureCompilerGeometryHelper.isLayeredMask(new String[][]{{"A "}, {"AB"}}));
        assertTrue(StructureCompilerGeometryHelper.isUniformFilledMask(new String[][]{{"AA", "AA"}}));
        assertFalse(StructureCompilerGeometryHelper.isUniformFilledMask(new String[][]{{"A ", "AA"}}));
        assertTrue(StructureCompilerGeometryHelper.isBoundaryShellMask(
                new String[][]{{"AAA", "AAA", "AAA"}, {"AAA", "A A", "AAA"}, {"AAA", "AAA", "AAA"}}));
        assertFalse(StructureCompilerGeometryHelper.isBoundaryShellMask(
                new String[][]{{"AAA", "A A", "AAA"}, {"A A", "A A", "A A"}, {"AAA", "A A", "AAA"}}));
        assertTrue(StructureCompilerGeometryHelper.hasOnlyFullOrEmptySlices(new String[][]{{"AA"}, {"  "}}, 2));
        assertTrue(StructureCompilerGeometryHelper.repeatAxesShareSliceMasks(
                new String[][]{{"A "}, {"A "}}, new int[]{2}));
        assertFalse(StructureCompilerGeometryHelper.repeatAxesShareSliceMasks(
                new String[][]{{"A "}, {" A"}}, new int[]{2}));
        assertArrayEquals(new int[]{2, 5}, StructureCompilerGeometryHelper.mergeAbilityLimit(new int[]{2, 5}, 2, 5));
        assertArrayEquals(new int[]{2, -1}, StructureCompilerGeometryHelper.mergeAbilityLimit(new int[]{2, -1}, 1, -1));
        assertArrayEquals(new int[]{3, 4}, StructureCompilerGeometryHelper.mergeAbilityLimit(new int[]{2, 4}, 3, 4));
    }
}
