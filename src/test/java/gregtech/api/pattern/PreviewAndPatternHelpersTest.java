package gregtech.api.pattern;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreviewAndPatternHelpersTest {

    @Test
    void multiPiecePatternHelperMapsToolingIndicesAndSelections() {
        List<String> all = Arrays.asList("a", "hidden", "b");
        List<String> visible = MultiPiecePatternHelper.collectToolingPieces(all, s -> !"hidden".equals(s));
        assertEquals(Arrays.asList("a", "b"), visible);
        Map<String, Integer> map = MultiPiecePatternHelper.mapToolingPieceCompiledIndices(
                all, s -> !"hidden".equals(s), s -> s);
        assertEquals(1, MultiPiecePatternHelper.resolveCompiledIndex(1, visible, map));
        assertEquals(3, MultiPiecePatternHelper.resolveCompiledIndex(2, visible, map));
        assertEquals(-1, MultiPiecePatternHelper.resolveCompiledIndex(0, visible, map));
        assertEquals("b", MultiPiecePatternHelper.selectToolingPiece(2, visible));
        assertNull(MultiPiecePatternHelper.selectToolingPiece(3, visible));
        assertEquals(0, MultiPiecePatternHelper.computeActivePieceDepth(-1));
        assertEquals(2, MultiPiecePatternHelper.computeActivePieceDepth(1));
        assertTrue(MultiPiecePatternHelper.isSingleNonRepeatable(1, false));
        assertFalse(MultiPiecePatternHelper.isSingleNonRepeatable(1, true));
    }

    @Test
    void previewHelperHandlesToolingExclusionsRepetitionsBoundsAndSaturation() {
        assertTrue(StructurePreviewHelper.shouldSkipToolingPiece(true, 3, -1, false, false));
        assertTrue(StructurePreviewHelper.shouldSkipToolingPiece(true, 1, 0, false, true));
        assertTrue(StructurePreviewHelper.isForcedActiveToolingPiece(true, 2, -1, true));
        assertFalse(StructurePreviewHelper.isForcedActiveToolingPiece(false, 1, 1, true));

        assertArrayEquals(new int[]{5, 4}, StructurePreviewHelper.resolveInternalRepetitions(
                new int[]{2, 1}, new int[]{5, 4}, new String[]{"a", "b"}, Collections.singletonMap("b", 9)));
        assertArrayEquals(new int[]{5, 3}, StructurePreviewHelper.resolveExternalRepetitions(
                new int[][]{{1, 5}, {2, 3}}, new String[]{"x", "y"}, Collections.singletonMap("y", 5)));
        assertEquals(-2, StructurePreviewHelper.calculatePreviewCenterFinger(2, 5, new int[]{1, 2}));
        int[] box = new int[]{4, 0, 2, 4, 0, 2};
        StructurePreviewHelper.expandBounds(box, -1, 3, 2);
        assertArrayEquals(new int[]{-1, 0, 2, 4, 3, 2}, box);
        assertEquals(Integer.MAX_VALUE, StructurePreviewHelper.saturateWorkUnits(Integer.MAX_VALUE, 2));
        assertEquals(1.0F, StructurePreviewHelper.computeIncrementalProgress(true, 2, 0, false, 0.5F));
        assertEquals(0.25F, StructurePreviewHelper.computeIncrementalProgress(false, 2, 1, true, 0.5F));
        assertEquals(2, StructurePreviewHelper.resolveControllerPreviewFacing(true, 2, 4));
    }

    @Test
    void pickPreviewGroupEnforcesMaxGlobalAndMaxLayerInAllPasses() {
        int picked = StructurePreviewHelper.pickPreviewGroup(
                1, 1,
                new int[]{0}, new int[]{1}, new int[]{0}, new int[]{1}, new int[]{-1},
                new int[]{1}, new int[]{0},
                new int[]{-1}, new int[]{0},
                i -> true, i -> true);
        assertEquals(1, picked);

        int[] lUsed = new int[]{0};
        int[] gUsed = new int[]{0};
        int p5 = StructurePreviewHelper.pickPreviewGroup(
                1, 0,
                new int[]{0}, new int[]{1}, new int[]{0}, new int[]{1}, new int[]{-1},
                lUsed, gUsed, new int[0], new int[0],
                i -> true, i -> false);
        assertEquals(0, p5);
        assertEquals(1, lUsed[0]);
        assertEquals(1, gUsed[0]);
    }
}
