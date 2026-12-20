package gregtech.api.pattern;

import gregtech.api.util.BlockInfo;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureHintAndIterateResultTest {

    @Test
    void hintRenderAndHintResultTrackAllOutcomes() {
        StructureHintRenderResult rendered = StructureHintRenderResult.rendered(StructureHintRenderResult.Source.TRIGGER);
        StructureHintRenderResult skipped = StructureHintRenderResult.skipped(StructureHintRenderResult.Source.CONTEXT);
        StructureHintRenderResult failed = StructureHintRenderResult.failed(
                StructureHintRenderResult.Source.CONTEXT, "err");
        assertTrue(rendered.rendered() && !rendered.skipped() && !rendered.failed());
        assertTrue(skipped.skipped() && !skipped.rendered() && !skipped.failed());
        assertTrue(failed.failed() && !failed.rendered() && !failed.skipped());
        assertEquals(StructureHintRenderResult.Source.TRIGGER, rendered.getSource());
        assertNull(rendered.getMessage());
        assertEquals("err", failed.getMessage());
        StructureHintResult a = StructureHintResult.builder()
                .recordAttemptedTraversal().recordActivePiece().recordInactivePiece()
                .recordVisitedCell().recordTriggerHandledCell().recordContextFallbackCell()
                .recordRenderOutcome(rendered).recordRenderOutcome(skipped).recordRenderOutcome(failed).build();
        assertEquals(1, a.getAttemptedTraversals());
        assertEquals(1, a.getInactivePieces());
        assertEquals(1, a.getVisitedCells());
        assertEquals(1, a.getTriggerHandledCells());
        assertEquals(1, a.getContextFallbackCells());
        assertEquals(1, a.getRenderedCells());
        assertEquals(1, a.getSkippedRenderCells());
        assertEquals(1, a.getFailedRenderCells());
        assertEquals("StructureHintResult{" + a.describeCounts() + '}', a.toString());
    }

    @Test
    void hintResultMergesDiagnosticsAndTracksAttempted() {
        StructureOperationDiagnostics d1 = StructureOperationDiagnostics.of("p1", "HINT", "first", 1);
        StructureOperationDiagnostics d2 = StructureOperationDiagnostics.of("p2", "HINT", "second", 2);
        StructureHintResult a = StructureHintResult.builder().recordVisitedCell().diagnostics(d1).build();
        assertFalse(StructureHintResult.empty().isAttempted());
        assertTrue(a.isAttempted());
        assertTrue(StructureHintResult.builder().recordAttemptedTraversal().build().isAttempted());
        StructureHintResult merged = StructureHintResult.builder().merge(a)
                .merge(StructureHintResult.empty().withDiagnostics(d2)).build();
        assertSame(d1, merged.getDiagnostics());
        assertSame(d2, merged.withDiagnostics(d2).getDiagnostics());
        assertSame(StructureOperationDiagnostics.empty(),
                StructureHintResult.builder().merge(StructureHintResult.empty()).build().getDiagnostics());
    }

    @Test
    void hintResultMergeAddsNonZeroCounters() {
        StructureHintResult full = StructureHintResult.builder()
                .recordAttemptedTraversal().recordActivePiece().recordActivePiece().recordInactivePiece()
                .recordVisitedCell().recordTriggerHandledCell().recordContextFallbackCell()
                .recordRenderOutcome(StructureHintRenderResult.rendered(StructureHintRenderResult.Source.TRIGGER))
                .recordRenderOutcome(StructureHintRenderResult.skipped(StructureHintRenderResult.Source.CONTEXT))
                .recordRenderOutcome(StructureHintRenderResult.failed(StructureHintRenderResult.Source.CONTEXT, "e"))
                .build();
        StructureHintResult sum = StructureHintResult.builder().merge(full).merge(full).build();
        assertEquals(2, sum.getAttemptedTraversals()); assertEquals(4, sum.getActivePieces());
        assertEquals(2, sum.getInactivePieces()); assertEquals(2, sum.getVisitedCells());
        assertEquals(2, sum.getTriggerHandledCells()); assertEquals(2, sum.getContextFallbackCells());
        assertEquals(2, sum.getRenderedCells()); assertEquals(2, sum.getSkippedRenderCells());
        assertEquals(2, sum.getFailedRenderCells());
    }

    @Test
    void iterateResultFreezesMutableBlockPosKeysAndSupportsAllModes() {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(3, 4, 5);
        Map<BlockPos, BlockInfo> raw = new HashMap<>();
        raw.put(cursor, BlockInfo.EMPTY);
        StructureIterateResult single = StructureIterateResult.single(raw);
        cursor.setPos(9, 9, 9);
        assertTrue(single.visited());
        assertEquals(StructureIterateResult.Source.SINGLE_PIECE, single.getSource());
        assertEquals(1, single.getVisitedPositions());
        assertTrue(single.getBlocks().containsKey(new BlockPos(3, 4, 5)));
        LongSet copy = single.getPositions();
        copy.clear();
        assertEquals(1, single.getVisitedPositions());
        StructureIterateResult emptySingle = StructureIterateResult.single(Collections.emptyMap());
        assertEquals(StructureIterateResult.Outcome.EMPTY, emptySingle.getOutcome());
        assertEquals(0, emptySingle.getActivePieces());
        StructureIterateResult emptyMulti = StructureIterateResult.multi(new LongOpenHashSet(), 0, 2);
        assertEquals(StructureIterateResult.Outcome.EMPTY, emptyMulti.getOutcome());
        StructureIterateResult multi = StructureIterateResult.multi(new LongOpenHashSet(new long[]{1L, 2L}), 2, 1);
        assertEquals(2, multi.getActivePieces());
        assertEquals(1, multi.getInactivePieces());
        StructureOperationDiagnostics diag = StructureOperationDiagnostics.of("m", "ITERATE", null, 2);
        assertSame(StructureOperationDiagnostics.empty(), multi.getDiagnostics());
        assertSame(diag, multi.withDiagnostics(diag).getDiagnostics());
        StructureIterateResult unsupported = StructureIterateResult.unsupported(
                StructureIterateResult.Source.SINGLE_PIECE);
        assertFalse(unsupported.visited());
        assertEquals(StructureIterateResult.Outcome.UNSUPPORTED, unsupported.getOutcome());
    }
}
