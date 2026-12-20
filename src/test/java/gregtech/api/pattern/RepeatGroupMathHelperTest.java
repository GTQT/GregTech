package gregtech.api.pattern;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepeatGroupMathHelperTest {

    @Test
    void validatesSpecSelectsPreferredAndComputesBoundaryAndChannels() {
        RepeatGroupMathHelper.validateRepeatSpec(new int[]{0, 2}, new int[][]{{1, 3}, {0, 2}},
                new int[]{2, -1}, new int[]{0, 0, 0});
        RepeatGroupMathHelper.validateRepeatSpec(new int[]{1}, new int[][]{{0, 0}},
                new int[]{1}, new int[]{0, 0, 0, 0, 0});
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.validateRepeatSpec(
                new int[]{0}, new int[][]{{1, 2}, {1, 2}}, new int[]{1}, new int[]{0, 0, 0}));
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.validateRepeatSpec(
                new int[]{0}, new int[][]{{1, 2}}, new int[]{1, 2}, new int[]{0, 0, 0}));
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.validateRepeatSpec(
                new int[]{0}, new int[][]{{1, 2}}, new int[]{1}, new int[]{0, 0}));
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.validateRepeatSpec(
                new int[]{-1}, new int[][]{{1, 2}}, new int[]{1}, new int[]{0, 0, 0}));
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.validateRepeatSpec(
                new int[]{3}, new int[][]{{1, 2}}, new int[]{1}, new int[]{0, 0, 0}));
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.validateRepeatSpec(
                new int[]{0}, new int[][]{null}, new int[]{1}, new int[]{0, 0, 0}));
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.validateRepeatSpec(
                new int[]{0}, new int[][]{{1}}, new int[]{1}, new int[]{0, 0, 0}));
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.validateRepeatSpec(
                new int[]{0}, new int[][]{{-1, 2}}, new int[]{1}, new int[]{0, 0, 0}));
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.validateRepeatSpec(
                new int[]{0}, new int[][]{{3, 2}}, new int[]{1}, new int[]{0, 0, 0}));
    }

    @Test
    void coversPreferredRepsAndBoundaries() {
        assertTrue(RepeatGroupMathHelper.sameReps(new int[]{1, 2}, new int[]{1, 2}));
        assertFalse(RepeatGroupMathHelper.sameReps(new int[]{1, 2}, new int[]{1}));
        assertFalse(RepeatGroupMathHelper.sameReps(new int[]{1, 2}, new int[]{1, 3}));
        assertFalse(RepeatGroupMathHelper.sameReps(new int[]{1, 2}, null));
        int[][] ranges = new int[][]{{1, 4}, {0, 2}};
        assertFalse(RepeatGroupMathHelper.isUsablePreferredReps(new int[]{1}, ranges));
        assertFalse(RepeatGroupMathHelper.isUsablePreferredReps(new int[]{0, 1}, ranges));
        assertArrayEquals(new int[]{2, 1}, RepeatGroupMathHelper.selectPreferredReps(
                new int[]{2, 1}, new int[]{3, 2}, ranges));
        assertArrayEquals(new int[]{3, 2}, RepeatGroupMathHelper.selectPreferredReps(
                new int[]{9, 1}, new int[]{3, 2}, ranges));
        assertNull(RepeatGroupMathHelper.selectPreferredReps(new int[]{9, 1}, null, ranges));
        assertThrows(IllegalArgumentException.class, () -> RepeatGroupMathHelper.buildRepeatCandidates(4, 2, null));
        assertArrayEquals(new int[]{4, 3, 2}, RepeatGroupMathHelper.buildRepeatCandidates(2, 4, null));
        assertArrayEquals(new int[]{0, -6, 0}, RepeatGroupMathHelper.computeAxisBoundaryLocalOffset(1, -3, 3));
        assertArrayEquals(new int[]{0, 0, 0}, RepeatGroupMathHelper.computeAxisBoundaryLocalOffset(1, -3, 0));
    }

    @Test
    void coversVisitorsAndChannelRules() {
        int[][] ranges = new int[][]{{1, 4}, {0, 2}};
        List<int[]> empty = new ArrayList<>();
        assertTrue(RepeatGroupMathHelper.visitRepeatOffsets(new int[0], new int[0], new int[0], o -> {
            empty.add(o);
            return true;
        }));
        assertArrayEquals(new int[]{0, 0, 0}, empty.get(0));
        assertFalse(RepeatGroupMathHelper.visitRepeatOffsets(
                new int[]{0}, new int[]{1}, new int[]{3}, o -> false));
        assertArrayEquals(new int[]{4, 2}, RepeatGroupMathHelper.resolveRepetitions(
                ranges, new String[]{"a", "b", "c"}, Collections.singletonMap("b", 9)));
        assertArrayEquals(new int[]{4, 0}, RepeatGroupMathHelper.resolveRepetitions(
                ranges, new String[]{null, "b"}, Collections.singletonMap("b", 1)));
        assertArrayEquals(new int[]{4, 2}, RepeatGroupMathHelper.resolveRepetitions(
                ranges, new String[]{"a", "b"}, Collections.singletonMap("b", 0)));
        assertArrayEquals(new int[]{4, 2}, RepeatGroupMathHelper.resolveRepetitions(ranges, null, null));
        assertArrayEquals(new int[]{4, 2}, RepeatGroupMathHelper.resolveRepetitions(
                ranges, new String[]{"a"}, Collections.emptyMap()));
    }

    @Property(tries = 100)
    void buildRepeatCandidatesIsSortedPermutationOfMinToMax(
            @ForAll @IntRange(min = 0, max = 10) int min,
            @ForAll @IntRange(min = 0, max = 10) int span,
            @ForAll @IntRange(min = -2, max = 22) int preferred) {
        int max = min + span;
        int[] candidates = RepeatGroupMathHelper.buildRepeatCandidates(min, max, preferred);
        assertEquals(span + 1, candidates.length);
        int[] sorted = candidates.clone();
        Arrays.sort(sorted);
        for (int i = 0; i < sorted.length; i++) {
            assertEquals(min + i, sorted[i]);
        }
        if (preferred >= min && preferred <= max) {
            assertEquals(preferred, candidates[0]);
            for (int i = 1; i < candidates.length; i++) {
                assertTrue(Math.abs(candidates[i] - preferred) >= Math.abs(candidates[i - 1] - preferred));
            }
        }
    }

    @Property(tries = 100)
    void visitRepeatOffsetsProducesCartesianProductAndStopsOnZero(
            @ForAll @IntRange(min = 0, max = 3) int r0,
            @ForAll @IntRange(min = 0, max = 3) int r1) {
        List<int[]> visited = new ArrayList<>();
        assertTrue(RepeatGroupMathHelper.visitRepeatOffsets(
                new int[]{0, 2}, new int[]{2, -3}, new int[]{r0, r1}, visited::add));
        assertEquals(r0 * r1, visited.size());
    }
}
