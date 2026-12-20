package gregtech.api.pattern.casing;

import gregtech.api.util.RelativeDirection;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeclarativePatternHelperTest {

    @Test
    void aisleUnitVectorCoversAllSixDirectionsAndRejectsNull() {
        assertArrayEquals(new int[]{0, 1, 0}, DeclarativePatternHelper.aisleUnitVector(RelativeDirection.UP));
        assertArrayEquals(new int[]{0, -1, 0}, DeclarativePatternHelper.aisleUnitVector(RelativeDirection.DOWN));
        assertArrayEquals(new int[]{1, 0, 0}, DeclarativePatternHelper.aisleUnitVector(RelativeDirection.RIGHT));
        assertArrayEquals(new int[]{-1, 0, 0}, DeclarativePatternHelper.aisleUnitVector(RelativeDirection.LEFT));
        assertArrayEquals(new int[]{0, 0, 1}, DeclarativePatternHelper.aisleUnitVector(RelativeDirection.BACK));
        assertArrayEquals(new int[]{0, 0, -1}, DeclarativePatternHelper.aisleUnitVector(RelativeDirection.FRONT));
        assertThrows(IllegalArgumentException.class, () -> DeclarativePatternHelper.aisleUnitVector(null));
    }

    @Test
    void countSymbolsAndExpandedDepthMultiplyByRepeatsAndSaturate() {
        String[] aisle = new String[]{"ABA", null, "AA"};
        assertEquals(0, DeclarativePatternHelper.countSymbolInAisle(null, 3, 'A'));
        assertEquals(0, DeclarativePatternHelper.countSymbolInAisle(aisle, 0, 'A'));
        assertEquals(12, DeclarativePatternHelper.countSymbolInAisle(aisle, 3, 'A'));
        assertEquals(Integer.MAX_VALUE, DeclarativePatternHelper.countSymbolInAisle(
                new String[]{"AA"}, Integer.MAX_VALUE, 'A'));
        assertEquals(0, DeclarativePatternHelper.countSymbolInPattern(null, 'A'));
        assertEquals(5, DeclarativePatternHelper.countSymbolInPattern(
                new String[][]{aisle, {"A"}}, 'A'));
        assertEquals(7, DeclarativePatternHelper.computeExpandedDepth(new int[]{2, -3, 0, 5}));
        assertEquals(Integer.MAX_VALUE, DeclarativePatternHelper.computeExpandedDepth(
                new int[]{Integer.MAX_VALUE, 10}));
    }

    @Test
    void traversalStepAndBackwardBaseOffsetFollowDirectionSign() {
        assertArrayEquals(new int[]{0, 0, -6},
                DeclarativePatternHelper.computeTraversalStep(RelativeDirection.FRONT, 3, 2));
        assertArrayEquals(new int[]{-4, 0, 0},
                DeclarativePatternHelper.computeTraversalStep(RelativeDirection.LEFT, 4, 1));
        assertEquals(2, DeclarativePatternHelper.computeBackwardBaseOffset(5, 3));
        assertEquals(-4, DeclarativePatternHelper.computeBackwardBaseOffset(1, 5));
    }

    @Test
    void resolveUniformAisleChannelHandlesNullsAndRejectsConflicts() {
        assertNull(DeclarativePatternHelper.resolveUniformAisleChannel(null));
        assertNull(DeclarativePatternHelper.resolveUniformAisleChannel(new String[0]));
        assertNull(DeclarativePatternHelper.resolveUniformAisleChannel(new String[]{null, null}));
        assertEquals("height", DeclarativePatternHelper.resolveUniformAisleChannel(
                new String[]{null, "height", "height", null}));
        assertThrows(IllegalArgumentException.class, () -> DeclarativePatternHelper.resolveUniformAisleChannel(
                new String[]{"height", "width"}));
    }

    @Test
    void unpackFlatRepeatRangesValidatesEvenLengthAndBounds() {
        int[][] unpacked = DeclarativePatternHelper.unpackFlatRepeatRanges(new int[]{0, 0, 1, 5});
        assertArrayEquals(new int[]{0, 0}, unpacked[0]);
        assertArrayEquals(new int[]{1, 5}, unpacked[1]);
        assertThrows(IllegalArgumentException.class,
                () -> DeclarativePatternHelper.unpackFlatRepeatRanges(new int[]{1, 2, 3}));
        assertThrows(IllegalArgumentException.class,
                () -> DeclarativePatternHelper.unpackFlatRepeatRanges(new int[]{-1, 2}));
        assertThrows(IllegalArgumentException.class,
                () -> DeclarativePatternHelper.unpackFlatRepeatRanges(new int[]{4, 2}));
    }

    @Test
    void validateRepeatHatchCountsAndCustomCenterOffset() {
        DeclarativePatternHelper.validateExactRepeatCount(1);
        assertThrows(IllegalArgumentException.class, () -> DeclarativePatternHelper.validateExactRepeatCount(0));
        assertFalse(DeclarativePatternHelper.validateHatchCounts(0, 0));
        assertTrue(DeclarativePatternHelper.validateHatchCounts(0, -1));
        assertTrue(DeclarativePatternHelper.validateHatchCounts(1, 3));
        assertThrows(IllegalArgumentException.class, () -> DeclarativePatternHelper.validateHatchCounts(-1, 2));
        assertThrows(IllegalArgumentException.class, () -> DeclarativePatternHelper.validateHatchCounts(0, -2));
        assertThrows(IllegalArgumentException.class, () -> DeclarativePatternHelper.validateHatchCounts(1, 0));
        assertThrows(IllegalArgumentException.class, () -> DeclarativePatternHelper.validateHatchCounts(4, 2));
        assertFalse(DeclarativePatternHelper.hasCustomCenterOffset(null));
        assertFalse(DeclarativePatternHelper.hasCustomCenterOffset(new int[]{0, 0, 0, 0, 0}));
        assertTrue(DeclarativePatternHelper.hasCustomCenterOffset(new int[]{0, 0, 0, 0, 1}));
    }
}
