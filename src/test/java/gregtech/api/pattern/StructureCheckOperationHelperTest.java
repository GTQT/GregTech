package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureCheckOperationHelperTest {

    private static StructurePiece makePiece(String name) {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        return new StructurePiece(name, tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
    }

    @Test
    void detachedPrecheckAndCacheEligibilityWorkAsExpected() {
        assertTrue(StructureCheckOperationHelper.isDetachedPrecheckApplicable(true, 5L, 5L));
        assertFalse(StructureCheckOperationHelper.isDetachedPrecheckApplicable(true, 4L, 5L));
        assertFalse(StructureCheckOperationHelper.isDetachedPrecheckApplicable(false, 5L, 5L));
        assertTrue(StructureCheckOperationHelper.isEligibleForBaselineCacheProbe(
                false, true, false, false, true, BlockPos.ORIGIN, BlockPos.ORIGIN));
        assertFalse(StructureCheckOperationHelper.isEligibleForBaselineCacheProbe(
                true, true, false, false, true, BlockPos.ORIGIN, BlockPos.ORIGIN));
        assertFalse(StructureCheckOperationHelper.isEligibleForBaselineCacheProbe(
                false, false, false, false, true, BlockPos.ORIGIN, BlockPos.ORIGIN));
        assertFalse(StructureCheckOperationHelper.isEligibleForBaselineCacheProbe(
                false, true, true, false, true, BlockPos.ORIGIN, BlockPos.ORIGIN));
        assertFalse(StructureCheckOperationHelper.isEligibleForBaselineCacheProbe(
                false, true, false, true, true, BlockPos.ORIGIN, BlockPos.ORIGIN));
        assertFalse(StructureCheckOperationHelper.isEligibleForBaselineCacheProbe(
                false, true, false, false, false, BlockPos.ORIGIN, BlockPos.ORIGIN));
        assertFalse(StructureCheckOperationHelper.isEligibleForBaselineCacheProbe(
                false, true, false, false, true, BlockPos.ORIGIN, new BlockPos(1, 0, 0)));
    }

    @Test
    void reusedCountsDepthAndAggregateFailureKind() {
        assertEquals(0, StructureCheckOperationHelper.computeReusedPieceCount(0, 2));
        assertEquals(0, StructureCheckOperationHelper.computeReusedPieceCount(3, 5));
        assertEquals(3, StructureCheckOperationHelper.computeReusedPieceCount(3, -1));
        assertEquals(2, StructureCheckOperationHelper.computeReusedPieceCount(5, 3));
        assertEquals(0, StructureCheckOperationHelper.activePieceDepth(Arrays.asList("a", "b"), null));
        assertEquals(0, StructureCheckOperationHelper.activePieceDepth(Arrays.asList("a", "b"), "c"));
        assertEquals(2, StructureCheckOperationHelper.activePieceDepth(Arrays.asList("a", "b"), "b"));
        assertEquals(StructureCheckOperationHelper.FAILURE_KIND_COUNT_LIMIT,
                StructureCheckOperationHelper.classifyAggregateFailure(true));
        assertEquals(StructureCheckOperationHelper.FAILURE_KIND_MISSING_ABILITY,
                StructureCheckOperationHelper.classifyAggregateFailure(false));
    }

    @Test
    void edgeChangedAndPropagateChangedAspectsUpdateRecheckAndPruned() {
        StructurePiece pa = makePiece("a");
        PieceEvaluationResult oldRes = PieceEvaluationResult.activeMatched(
                pa, BlockPos.ORIGIN, new int[]{1}, LongSets.EMPTY_SET, LongSets.EMPTY_SET,
                StructureContribution.empty());
        PieceEvaluationResult sameRes = PieceEvaluationResult.activeMatched(
                pa, BlockPos.ORIGIN, new int[]{1}, LongSets.EMPTY_SET, LongSets.EMPTY_SET,
                StructureContribution.empty());
        PieceEvaluationResult diffCenter = PieceEvaluationResult.activeMatched(
                pa, new BlockPos(1, 0, 0), new int[]{1}, LongSets.EMPTY_SET, LongSets.EMPTY_SET,
                StructureContribution.empty());
        PieceDependencyGraph graph = PieceDependencyGraph.builder(Arrays.asList("a", "b", "c", "d"))
                .addEdge("a", "b", Collections.singleton(PieceDependencyAspect.CENTER), "c")
                .addEdge("a", "c", Collections.singleton(PieceDependencyAspect.REPETITIONS), "r")
                .addEdge("a", "d", Collections.singleton(PieceDependencyAspect.CENTER), "d")
                .build();
        assertFalse(StructureCheckOperationHelper.edgeChanged(oldRes, oldRes, graph.getOutgoingEdges("a").get(0)));
        assertFalse(StructureCheckOperationHelper.edgeChanged(oldRes, sameRes, graph.getOutgoingEdges("a").get(0)));
        assertTrue(StructureCheckOperationHelper.edgeChanged(oldRes, diffCenter, graph.getOutgoingEdges("a").get(0)));

        Set<String> recheck = new LinkedHashSet<>(Collections.singleton("d"));
        Set<String> pruned = new LinkedHashSet<>(Collections.singleton("b"));
        StructureCheckOperationHelper.propagateChangedAspects(graph, oldRes, diffCenter, recheck, pruned);
        assertEquals(new LinkedHashSet<>(Arrays.asList("d", "b")), recheck);
        assertEquals(Collections.singleton("c"), pruned);
    }

    @Test
    void filterKnownAndMergeWatchedStatesWorkAsExpected() {
        Set<String> filtered = StructureCheckOperationHelper.filterKnownPieces(
                new HashSet<>(Arrays.asList("a", "x", "b")), new HashSet<>(Arrays.asList("a", "b")));
        assertEquals(new HashSet<>(Arrays.asList("a", "b")), filtered);
        assertTrue(StructureCheckOperationHelper.filterKnownPieces(Collections.emptySet(), filtered).isEmpty());
        assertTrue(StructureCheckOperationHelper.filterKnownPieces(filtered, Collections.emptySet()).isEmpty());
        assertTrue(StructureCheckOperationHelper.filterKnownPieces(
                Collections.singleton("z"), Collections.singleton("a")).isEmpty());

        long p1 = new BlockPos(1, 2, 3).toLong();
        long p2 = new BlockPos(-2, 5, 1).toLong();
        Map<Long, String> src = new HashMap<>();
        src.put(p1, "stone");
        src.put(p2, "iron");
        Map<Long, String> target = new HashMap<>();
        assertTrue(StructureCheckOperationHelper.mergeWatchedStates(target, Arrays.asList(p1, p2), src));
        assertTrue(StructureCheckOperationHelper.mergeWatchedStates(target, Collections.singletonList(p1), src));
        assertFalse(StructureCheckOperationHelper.mergeWatchedStates(
                target, Collections.singletonList(p1), Collections.singletonMap(p1, "dirt")));
        assertFalse(StructureCheckOperationHelper.mergeWatchedStates(
                target, Collections.singletonList(p1), Collections.emptyMap()));
    }

    @Test
    void packedBoundsMatchesBaselineAndCopyOrdered() {
        long p1 = new BlockPos(1, 2, 3).toLong();
        long p2 = new BlockPos(-2, 5, 1).toLong();
        long p3 = new BlockPos(3, 0, 5).toLong();
        assertNull(StructureCheckOperationHelper.computePackedBounds(Collections.emptyList()));
        BlockPos[] bounds = StructureCheckOperationHelper.computePackedBounds(Arrays.asList(p1, p2, p3));
        assertNotNull(bounds);
        assertEquals(new BlockPos(-2, 0, 1), bounds[0]);
        assertEquals(new BlockPos(3, 5, 5), bounds[1]);

        Map<Long, String> src = new HashMap<>();
        src.put(p1, "stone");
        src.put(p2, "iron");
        assertTrue(StructureCheckOperationHelper.matchesBaseline(src, src));
        assertFalse(StructureCheckOperationHelper.matchesBaseline(src, Collections.singletonMap(p1, "stone")));
        Map<Long, String> mismatch = new HashMap<>(src);
        mismatch.put(p2, "dirt");
        assertFalse(StructureCheckOperationHelper.matchesBaseline(src, mismatch));
        assertEquals(src, StructureCheckOperationHelper.copyOrdered(src));
    }
}
