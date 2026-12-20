package gregtech.api.pattern;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PieceRuntimeStateHelperTest {

    @Test
    void sampleCountStepAxisBoundaryAndPreviewCursorHelpers() {
        assertEquals(0, PieceRuntimeStateHelper.computeSampleCount(0, 0.5));
        assertEquals(600, PieceRuntimeStateHelper.computeSampleCount(600, 0.0)); assertEquals(600, PieceRuntimeStateHelper.computeSampleCount(600, -0.5));
        assertEquals(600, PieceRuntimeStateHelper.computeSampleCount(600, Double.NaN)); assertEquals(600, PieceRuntimeStateHelper.computeSampleCount(600, Double.POSITIVE_INFINITY));
        assertEquals(600, PieceRuntimeStateHelper.computeSampleCount(600, 1.0)); assertEquals(600, PieceRuntimeStateHelper.computeSampleCount(600, 1.5));
        assertEquals(1, PieceRuntimeStateHelper.computeSampleCount(100, 0.005));
        assertEquals(60, PieceRuntimeStateHelper.computeSampleCount(600, 0.1));
        assertEquals(1, PieceRuntimeStateHelper.computeSampleStep(0, 0));
        assertEquals(1, PieceRuntimeStateHelper.computeSampleStep(10, 0));
        assertEquals(10, PieceRuntimeStateHelper.computeSampleStep(600, 60));
        assertEquals(2, PieceRuntimeStateHelper.resolveAxisBoundaryIndex(0, 3, 4, 5));
        assertEquals(3, PieceRuntimeStateHelper.resolveAxisBoundaryIndex(1, 3, 4, 5));
        assertEquals(4, PieceRuntimeStateHelper.resolveAxisBoundaryIndex(2, 3, 4, 5));
        assertEquals(-1, PieceRuntimeStateHelper.resolveAxisBoundaryIndex(3, 3, 4, 5));
    }

    @Test void previewCursorTotalsCompletionAndProgress() {
        assertEquals(0L, PieceRuntimeStateHelper.computeTotalPreviewCells(0, 2, 2, new int[]{1, 1}));
        assertEquals(0L, PieceRuntimeStateHelper.computeTotalPreviewCells(2, 0, 2, new int[]{1, 1}));
        assertEquals(0L, PieceRuntimeStateHelper.computeTotalPreviewCells(2, 2, 0, new int[]{1, 1}));
        assertEquals(8L, PieceRuntimeStateHelper.computeTotalPreviewCells(2, 2, 3, new int[]{2, 0}));
        assertTrue(PieceRuntimeStateHelper.isPreviewCursorComplete(0L, 0L) && PieceRuntimeStateHelper.isPreviewCursorComplete(12L, 12L));
        assertFalse(PieceRuntimeStateHelper.isPreviewCursorComplete(11L, 12L));
        assertEquals(1.0F, PieceRuntimeStateHelper.computeProgress(0L, 0L)); assertEquals(0.0F, PieceRuntimeStateHelper.computeProgress(-1L, 10L));
        assertEquals(0.5F, PieceRuntimeStateHelper.computeProgress(5L, 10L));
    }

    @Test
    void channelsFallbackAnchoredStartZAndFixedExpansion() {
        assertEquals(5, PieceRuntimeStateHelper.resolveRepetitionValue(0, 2, 5));
        assertEquals(2, PieceRuntimeStateHelper.resolveRepetitionValue(1, 2, 5));
        assertEquals(4, PieceRuntimeStateHelper.resolveRepetitionValue(4, 2, 5));
        assertArrayEquals(new int[]{5, 4}, PieceRuntimeStateHelper.calculateRepetitionsFromChannels(
                new int[]{2, 1}, new int[]{5, 4}, new String[]{"a", "b"},
                Collections.singletonMap("a", null)));
        assertArrayEquals(new int[]{3, 2, 5, 4}, PieceRuntimeStateHelper.calculateRepetitionsFromChannels(
                new int[]{2, 2, 1, 1}, new int[]{5, 2, 5, 4}, new String[]{"a", "eq", null},
                Collections.singletonMap("a", 3)));
        assertArrayEquals(new int[]{5, 4}, PieceRuntimeStateHelper.calculateRepetitionsFromChannels(
                new int[]{2, 1}, new int[]{5, 4}, new String[]{"a", "b"}, null));
        assertArrayEquals(new int[]{5, 4}, PieceRuntimeStateHelper.calculateRepetitionsFromChannels(
                new int[]{2, 1}, new int[]{5, 4}, new String[]{"a", "b"}, Collections.emptyMap()));

        assertArrayEquals(new int[]{3, 2}, PieceRuntimeStateHelper.resolveFallbackRepetitions(
                new int[]{3, 0}, new int[]{1, 2}));
        assertArrayEquals(new int[]{1, 2}, PieceRuntimeStateHelper.resolveFallbackRepetitions(
                null, new int[]{1, 2}));
        assertArrayEquals(new int[]{3, 2}, PieceRuntimeStateHelper.resolveFallbackRepetitions(
                new int[]{3}, new int[]{1, 2}));
        assertEquals(-4, PieceRuntimeStateHelper.computeWorldAnchoredStartZ(-1, new int[]{1, 2}, 4));
        assertEquals(-3, PieceRuntimeStateHelper.computeWorldAnchoredStartZ(2, new int[]{1, 2, 1}, 6));
        assertArrayEquals(new int[]{2, 1}, PieceRuntimeStateHelper.expandFixedRepetitions(
                new int[]{2, 1}, new int[]{2, 1}));
        assertThrows(IllegalStateException.class, () -> PieceRuntimeStateHelper.expandFixedRepetitions(
                new int[]{1, 2}, new int[]{3, 2}));
    }

    @Test
    void matchSlidingAislesHandlesEmptyAndShortFormedCountsAndFailureRollback() {
        int[] state = new int[]{7};
        PieceRuntimeStateHelper.SlidingAisleOps ops = new PieceRuntimeStateHelper.SlidingAisleOps() {
            @Override public Object checkpoint() { return state[0]; }
            @Override public void restore(Object token) { state[0] = (Integer) token; }
            @Override public boolean matchSlice(int c, int r, int z) { state[0]++; return false; }
        };
        assertTrue(PieceRuntimeStateHelper.matchSlidingAisles(
                new int[0], new int[0], 0, 1, new int[0], ops));
        assertEquals(7, state[0]);

        int[] formed = new int[]{9};
        assertFalse(PieceRuntimeStateHelper.matchSlidingAisles(
                new int[]{1}, new int[]{2}, 0, 1, formed, ops));
        assertEquals(7, state[0]);
        assertEquals(0, formed[0]);

        PieceRuntimeStateHelper.SlidingAisleOps passAll = new PieceRuntimeStateHelper.SlidingAisleOps() {
            @Override public Object checkpoint() { return 0; }
            @Override public void restore(Object token) {}
            @Override public boolean matchSlice(int c, int r, int z) { return true; }
        };
        assertTrue(PieceRuntimeStateHelper.matchSlidingAisles(
                new int[]{1, 1}, new int[]{1, 1}, 0, 0, new int[1], passAll));
    }

    @Test
    void matchSlidingAislesHandlesRollbackNegatedCenterAndOptionalBreak() {
        int[] state = new int[]{0};
        int[] formed = new int[]{9, 9};
        int[] attempts = new int[]{0};
        boolean ok = PieceRuntimeStateHelper.matchSlidingAisles(
                new int[]{1, 1}, new int[]{2, 1}, 1, 2, formed,
                new PieceRuntimeStateHelper.SlidingAisleOps() {
                    @Override public Object checkpoint() { return state[0]; }
                    @Override public void restore(Object token) { state[0] = (Integer) token; }
                    @Override public boolean matchSlice(int c, int r, int z) {
                        attempts[0]++;
                        if (z >= 0) { if (z == 1) return true; }
                        if (z == -2 && c == 0 && r == 0) { state[0] += 5; return true; }
                        if (z == -1 && c == 0 && r == 1) { state[0] += 99; return false; }
                        if (z == -1 && c == 1 && r == 0) return false;
                        if (z == -1 && c == 0 && r == 0) { state[0] += 1; return true; }
                        if (z == 0 && c == 0 && r == 1) { state[0] += 77; return false; }
                        if (z == 0 && c == 1 && r == 0) { state[0] += 2; return true; }
                        return false;
                    }
                });
        assertTrue(ok);
        assertArrayEquals(new int[]{1, 1}, formed);
        assertEquals(3, state[0]);
        assertTrue(attempts[0] >= 5);
    }

    @Test
    void matchSlidingAislesDoesNotProbePositiveZWhenCenterMinIsPositive() {
        assertFalse(PieceRuntimeStateHelper.matchSlidingAisles(
                new int[]{1}, new int[]{1}, 1, 2, new int[1], new PieceRuntimeStateHelper.SlidingAisleOps() {
                    @Override public Object checkpoint() { return 0; }
                    @Override public void restore(Object token) {}
                    @Override public boolean matchSlice(int c, int r, int z) { return z >= 0; }
                }));
    }

    @Test
    void matchSlidingAislesFailClearsStateAndFormedCounts() {
        int[] state = new int[]{7};
        int[] formed = new int[]{9};
        PieceRuntimeStateHelper.SlidingAisleOps ops = new PieceRuntimeStateHelper.SlidingAisleOps() {
            @Override public Object checkpoint() { return state[0]; }
            @Override public void restore(Object token) { state[0] = (Integer) token; }
            @Override public boolean matchSlice(int c, int r, int z) { state[0] += 3; return r == 0 && z == -1; }
        };
        assertFalse(PieceRuntimeStateHelper.matchSlidingAisles(
                new int[]{2}, new int[]{2}, 0, 1, formed, ops));
        assertEquals(7, state[0]);
        assertEquals(0, formed[0]);
    }

    @Property(tries = 100)
    void matchSlidingAislesBacktracksCleanlyAndLeavesNoLeakedState(
            @ForAll @IntRange(min = 1, max = 3) int trueStartOffset,
            @ForAll @Size(min = 1, max = 3) List<@IntRange(min = 1, max = 2) Integer> minList) {
        int[] mins = minList.stream().mapToInt(Integer::intValue).toArray();
        int[] maxs = new int[mins.length];
        int totalTrueLen = 0;
        for (int i = 0; i < mins.length; i++) { maxs[i] = mins[i] + 1; totalTrueLen += mins[i]; }
        int[] expectedAisle = buildExpectedAisle(mins, totalTrueLen);
        int targetStartZ = -trueStartOffset;
        int[] formed = new int[mins.length];
        int[] state = new int[]{0};
        boolean ok = PieceRuntimeStateHelper.matchSlidingAisles(
                mins, maxs, 0, 3, formed,
                new PieceRuntimeStateHelper.SlidingAisleOps() {
                    @Override public Object checkpoint() { return state[0]; }
                    @Override public void restore(Object token) { state[0] = (Integer) token; }
                    @Override public boolean matchSlice(int c, int r, int z) {
                        int rel = z - targetStartZ;
                        if (rel < 0 || rel >= expectedAisle.length || expectedAisle[rel] != c) return false;
                        state[0]++;
                        return true;
                    }
                });
        assertTrue(ok);
        assertArrayEquals(mins, formed);
        assertEquals(totalTrueLen, state[0]);
    }

    private static int[] buildExpectedAisle(int[] mins, int totalLen) {
        int[] expected = new int[totalLen];
        int cursor = 0;
        for (int i = 0; i < mins.length; i++) {
            for (int r = 0; r < mins[i]; r++) {
                expected[cursor++] = i;
            }
        }
        return expected;
    }
}
