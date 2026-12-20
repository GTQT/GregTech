package gregtech.api.pattern;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructurePreviewHelperExtraTest {

    @Test
    void toolingSelectionCoversAllModesAndBoundaries() {
        assertFalse(StructurePreviewHelper.shouldSkipToolingPiece(false, 5, -1, true, true));
        assertTrue(StructurePreviewHelper.shouldSkipToolingPiece(true, 1, 0, false, true));
        assertFalse(StructurePreviewHelper.shouldSkipToolingPiece(true, 2, -1, false, false));
        assertTrue(StructurePreviewHelper.shouldSkipToolingPiece(true, 3, -1, false, false));
        assertTrue(StructurePreviewHelper.shouldSkipToolingPiece(true, 3, 2, true, false));
        assertFalse(StructurePreviewHelper.shouldSkipToolingPiece(true, 2, 2, true, false));
        assertFalse(StructurePreviewHelper.shouldSkipToolingPiece(true, 3, 2, false, false));
        assertTrue(StructurePreviewHelper.isForcedActiveToolingPiece(true, 2, 3, true));
        assertFalse(StructurePreviewHelper.isForcedActiveToolingPiece(true, 4, 3, true));
        assertTrue(StructurePreviewHelper.isForcedActiveToolingPiece(true, 2, 2, false));
        assertFalse(StructurePreviewHelper.isForcedActiveToolingPiece(true, 1, 2, false));
        assertTrue(StructurePreviewHelper.isForcedActiveToolingPiece(true, 2, -1, false));
        assertFalse(StructurePreviewHelper.isForcedActiveToolingPiece(true, 3, -1, false));
    }

    @Test
    void repetitionsFollowP126DefaultsAndClampingForInternalAndExternal() {
        Map<String, Integer> vals = new HashMap<>();
        vals.put("zero", 0);
        vals.put("one", 1);
        vals.put("low", 2);
        vals.put("high", 9);
        assertArrayEquals(new int[]{5, 3, 3, 5, 5, 5}, StructurePreviewHelper.resolveInternalRepetitions(
                new int[]{3, 3, 3, 3, 3, 3}, new int[]{5, 5, 5, 5, 5, 5},
                new String[]{"zero", "one", "low", "high", null}, vals));
        assertArrayEquals(new int[]{5, 5}, StructurePreviewHelper.resolveInternalRepetitions(
                new int[]{2, 2}, new int[]{5, 5}, null, vals));
        assertArrayEquals(new int[]{5, 5}, StructurePreviewHelper.resolveInternalRepetitions(
                new int[]{2, 2}, new int[]{5, 5}, new String[]{"zero", "one"}, null));
        assertArrayEquals(new int[]{5, 3, 3, 5, 5, 5}, StructurePreviewHelper.resolveExternalRepetitions(
                new int[][]{{3, 5}, {3, 5}, {3, 5}, {3, 5}, {3, 5}, {3, 5}},
                new String[]{"zero", "one", "low", "high", null}, vals));
        assertArrayEquals(new int[]{5, 5}, StructurePreviewHelper.resolveExternalRepetitions(
                new int[][]{{2, 5}, {2, 5}}, null, null));
    }

    @Test
    void offsetsBoundsBudgetSaturationAndProgressCoverAllEdges() {
        List<int[]> empty = new ArrayList<>();
        StructurePreviewHelper.forEachExternalRepeatOffsets(new int[0], new int[0], new int[0], empty::add);
        assertEquals(1, empty.size());
        assertArrayEquals(new int[]{0, 0, 0}, empty.get(0));
        List<int[]> zero = new ArrayList<>();
        StructurePreviewHelper.forEachExternalRepeatOffsets(new int[]{0}, new int[]{2}, new int[]{0}, zero::add);
        assertTrue(zero.isEmpty());
        List<int[]> grid = new ArrayList<>();
        StructurePreviewHelper.forEachExternalRepeatOffsets(new int[]{0, 2}, new int[]{2, -3}, new int[]{2, 3}, grid::add);
        assertEquals(6, grid.size());
        assertArrayEquals(new int[]{2, 0, -6}, grid.get(5));
        int[] box = new int[]{1, 2, 3, 4, 5, 6};
        StructurePreviewHelper.expandBounds(box, 2, 3, 4);
        assertArrayEquals(new int[]{1, 2, 3, 4, 5, 6}, box);
        assertEquals(0, StructurePreviewHelper.computeSourceBudget(0, 3));
        assertEquals(0, StructurePreviewHelper.computeSourceBudget(10, 0));
        assertEquals(1, StructurePreviewHelper.computeSourceBudget(2, 5));
        assertEquals(3, StructurePreviewHelper.computeSourceBudget(10, 3));
        assertEquals(0, StructurePreviewHelper.saturateWorkUnits(0, 3));
        assertEquals(0, StructurePreviewHelper.saturateWorkUnits(3, 0));
        assertEquals(12, StructurePreviewHelper.saturateWorkUnits(3, 4));
        assertEquals(1.0F, StructurePreviewHelper.computeIncrementalProgress(false, 0, 0, false, 0.2F));
        assertEquals(0.5F, StructurePreviewHelper.computeIncrementalProgress(false, 2, 1, false, 0.2F));
        assertEquals(0.0F, StructurePreviewHelper.computeIncrementalProgress(false, 2, 0, true, -1.0F));
        assertEquals(1.0F, StructurePreviewHelper.computeIncrementalProgress(false, 2, 2, true, 5.0F));
        assertEquals(4, StructurePreviewHelper.resolveControllerPreviewFacing(false, 2, 4));
    }

    @Test
    void pickPreviewGroupPass1AndPass2CoverAllGuards() {
        int[] lu = {0, 1, 0, 0, 0};
        int[] gu = {0, 0, 1, 0, 0};
        int p1 = StructurePreviewHelper.pickPreviewGroup(
                5, 0,
                new int[]{0, 2, 2, 2, 2}, new int[]{-1, -1, 2, -1, -1},
                new int[]{-1, -1, -1, -1, -1}, new int[]{-1, -1, 1, -1, -1},
                new int[]{0, 0, 0, 0, 0}, lu, gu, new int[0], new int[0],
                i -> i == 4, i -> false);
        assertEquals(4, p1);
        assertEquals(1, lu[4]);
        assertEquals(1, gu[4]);
        int[] lu2 = {0, 0, 0, 0, 0};
        int[] gu2 = {0, 1, 0, 0, 0};
        int p2 = StructurePreviewHelper.pickPreviewGroup(
                5, 0,
                new int[]{0, 0, 0, 0, 0}, new int[]{-1, -1, 1, -1, -1},
                new int[]{-1, 1, 2, 2, 2}, new int[]{-1, -1, 0, 5, 5},
                new int[]{-1, 1, 0, 0, 0}, lu2, gu2, new int[0], new int[0],
                i -> i == 4, i -> false);
        assertEquals(4, p2);
        assertEquals(1, gu2[4]);
        assertEquals(1, lu2[4]);
    }

    @Test
    void pickPreviewGroupPass2PreviewQuotaAndPasses3To5AndEmpty() {
        int[] lu = {0};
        int[] gu = {0};
        assertEquals(0, StructurePreviewHelper.pickPreviewGroup(
                1, 0, new int[]{0}, new int[]{-1}, new int[]{-1}, new int[]{-1},
                new int[]{1}, lu, gu, new int[0], new int[0], i -> true, i -> false));
        int[] cg = {1, 0, 0};
        assertEquals(2, StructurePreviewHelper.pickPreviewGroup(
                0, 3, new int[0], new int[0], new int[0], new int[0], new int[0],
                new int[0], new int[0], new int[]{1, 2, 2}, cg, i -> false, i -> i == 2));
        assertEquals(1, cg[2]);
        assertEquals(1, StructurePreviewHelper.pickPreviewGroup(
                0, 2, new int[0], new int[0], new int[0], new int[0], new int[0],
                new int[0], new int[0], new int[]{0, -1}, new int[]{0, 0}, i -> false, i -> i == 1));
        int[] l5 = {0, 0};
        int[] g5 = {0, 0};
        assertEquals(1, StructurePreviewHelper.pickPreviewGroup(
                2, 0, new int[]{0, 0}, new int[]{-1, -1}, new int[]{0, 0}, new int[]{-1, -1},
                new int[]{0, -1}, l5, g5, new int[0], new int[0], i -> i == 1, i -> false));
        assertEquals(0, l5[1]);
        assertEquals(0, g5[1]);
        assertEquals(-1, StructurePreviewHelper.pickPreviewGroup(
                1, 1, new int[]{0}, new int[]{0}, new int[]{0}, new int[]{0},
                new int[]{-1}, new int[]{0}, new int[]{0},
                new int[]{-1}, new int[]{0}, i -> false, i -> false));
    }

    @Test
    void pickPreviewGroupSkipsPassesWhenCandidatesAbsentAndEnforcesPass5Caps() {
        assertEquals(-1, StructurePreviewHelper.pickPreviewGroup(
                2, 1,
                new int[]{1, 0}, new int[]{-1, -1},
                new int[]{-1, 1}, new int[]{-1, -1},
                new int[]{0, 1}, new int[]{0, 0}, new int[]{0, 0},
                new int[]{1}, new int[]{0},
                i -> false, i -> false));
        assertEquals(-1, StructurePreviewHelper.pickPreviewGroup(
                1, 0, new int[]{0}, new int[]{-1}, new int[]{0}, new int[]{1}, new int[]{-1},
                new int[]{0}, new int[]{1}, new int[0], new int[0], i -> true, i -> false));
        assertEquals(-1, StructurePreviewHelper.pickPreviewGroup(
                1, 0, new int[]{0}, new int[]{1}, new int[]{0}, new int[]{-1}, new int[]{-1},
                new int[]{1}, new int[]{0}, new int[0], new int[0], i -> true, i -> false));
        int[] lu = {0};
        int[] gu = {0};
        assertEquals(0, StructurePreviewHelper.pickPreviewGroup(
                1, 0, new int[]{0}, new int[]{1}, new int[]{0}, new int[]{1}, new int[]{-1},
                lu, gu, new int[0], new int[0], i -> true, i -> false));
        assertEquals(1, lu[0]);
        assertEquals(1, gu[0]);
    }
}
