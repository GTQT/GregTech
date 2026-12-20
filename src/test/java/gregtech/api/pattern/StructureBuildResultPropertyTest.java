package gregtech.api.pattern;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureBuildResultPropertyTest {

    @Property(tries = 100)
    void budgetCompletenessPartialAndMergeLawsHold(
            @ForAll @IntRange(min = 0, max = 10) int budget,
            @ForAll @IntRange(min = 0, max = 10) int placed,
            @ForAll @IntRange(min = 0, max = 3) int missingCand,
            @ForAll @IntRange(min = 0, max = 3) int blockedAbility,
            @ForAll @IntRange(min = 0, max = 3) int unavailable) {
        StructureBuildResult.Builder b = StructureBuildResult.builder().recordAttemptedTraversal();
        for (int i = 0; i < budget; i++) b.recordPlacementBudget();
        for (int i = 0; i < placed; i++) b.recordPlacedCell();
        for (int i = 0; i < missingCand; i++) b.recordMissingCandidateCell();
        for (int i = 0; i < blockedAbility; i++) b.recordAbilityLimitBlockedCell();
        for (int i = 0; i < unavailable; i++) b.recordUnavailableItemCell();
        StructureBuildResult res = b.build();

        int remaining = Math.max(0, budget - placed);
        assertEquals(remaining, res.getRemainingPlacementBudget());
        assertEquals(remaining > 0, res.requiresResume());
        assertEquals(placed > 0 && remaining > 0, res.hasPartialPlacement());
        boolean anyBlocked = missingCand > 0 || blockedAbility > 0 || unavailable > 0 || remaining > 0;
        assertEquals(anyBlocked, res.hasBlockedCells());
        assertEquals(!anyBlocked, res.isComplete());

        StructureBuildResult merged = StructureBuildResult.builder().merge(res).merge(StructureBuildResult.empty()).build();
        assertEquals(res.getPlacedCells(), merged.getPlacedCells());
        assertEquals(res.getPlacementBudget(), merged.getPlacementBudget());
    }

    @Test
    void mergeSumsTraversalInactiveInvalidVisitedAndExistingCounters() {
        StructureBuildResult a = StructureBuildResult.builder()
                .recordAttemptedTraversal().recordInactivePiece().recordInvalidPieceRequest()
                .recordVisitedCell().recordExistingCell().build();
        StructureBuildResult b = StructureBuildResult.builder()
                .recordAttemptedTraversal().recordAttemptedTraversal()
                .recordInactivePiece().recordInvalidPieceRequest()
                .recordVisitedCell().recordVisitedCell().recordExistingCell().build();
        StructureBuildResult merged = StructureBuildResult.builder().merge(a).merge(b).build();
        String desc = merged.describeCounts();
        assertTrue(desc.contains("attemptedTraversals=3"));
        assertTrue(desc.contains("inactivePieces=2"));
        assertTrue(desc.contains("invalidPieceRequests=2"));
        assertTrue(desc.contains("visitedCells=3"));
        assertTrue(desc.contains("existingCells=2"));
    }

    @Test
    void emptyAndWithDiagnosticsAndDescribeCounts() {
        StructureBuildResult empty = StructureBuildResult.empty();
        assertFalse(empty.isAttempted());
        assertFalse(empty.hasPlacements());
        assertFalse(empty.isComplete());
        StructureOperationDiagnostics diag = StructureOperationDiagnostics.of("p", "BUILD", "d", 1);
        StructureBuildResult withDiag = empty.withDiagnostics(diag);
        assertEquals(diag, withDiag.getDiagnostics());
        assertTrue(withDiag.describeCounts().contains("placementBudget=0"));
    }
}
