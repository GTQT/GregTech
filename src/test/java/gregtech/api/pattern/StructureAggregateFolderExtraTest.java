package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureAggregateFolderExtraTest {

    private static StructurePiece makePiece(String name) {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        return new StructurePiece(name, tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
    }

    private static PieceEvaluationResult active(StructurePiece piece, int[] reps, StructureContribution c) {
        return PieceEvaluationResult.activeMatched(piece, BlockPos.ORIGIN, reps,
                new LongOpenHashSet(), new LongOpenHashSet(), c);
    }

    @Test
    void foldCacheReusesMatchingAggregateAndRejectsSizeOrOrderMismatch() {
        StructurePiece pA = makePiece("core");
        StructurePiece pB = makePiece("core");
        MultiPiecePattern patA = new MultiPiecePattern(Collections.singletonList(pA));
        MultiPiecePattern patB = new MultiPiecePattern(Collections.singletonList(pB));
        MultiPiecePattern two = new MultiPiecePattern(Arrays.asList(pA, makePiece("wing")));
        StructureResultTable tA = StructureResultTable.builder(patA)
                .add(active(pA, null, StructureContribution.empty())).build();
        StructureResultTable tB = StructureResultTable.builder(patB)
                .add(active(pB, null, StructureContribution.empty())).build();
        StructureResultTable tTwo = StructureResultTable.builder(two)
                .add(active(pA, null, StructureContribution.empty()))
                .add(PieceEvaluationResult.inactive(two.getPieceList().get(1))).build();
        StructureAggregateFolder.Result first = StructureAggregateFolder.fold(patA, tA);
        CommittedStructureGraph cache = CommittedStructureGraph.create(
                tA, first, StructurePositionIndex.fromResultTable(patA, tA),
                new PieceRuntimes(patA).capturePublication(),
                StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false),
                StructureExternalDependencySnapshot.capture(Collections.emptyList(), null));
        assertSame(first, StructureAggregateFolder.fold(patA, tA, cache));
        StructureAggregateFolder.Result reordered = StructureAggregateFolder.fold(patB, tB, cache);
        assertNotSame(first, reordered);
        assertTrue(reordered.isMatched());
        assertFalse(StructureAggregateFolder.fold(patA, tTwo).isMatched());
        assertFalse(StructureAggregateFolder.fold(patA, tB).isMatched());
        assertTrue(StructureAggregateFolder.fold(two, tTwo, cache).isMatched());
    }

    @Test
    void foldMergesRequirementsCountsAndAbilityPartsAcrossPieces() {
        StructurePiece p1 = makePiece("p1");
        StructurePiece p2 = makePiece("p2");
        MultiPiecePattern pat = new MultiPiecePattern(Arrays.asList(p1, p2));
        IMultiblockPart part = Mockito.mock(IMultiblockPart.class);
        StructureContribution.Requirement structAb = new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, 1, 2, StructureContribution.RequirementScope.STRUCTURE, null, null);
        StructureContribution.Requirement structCnt = new StructureContribution.Requirement(
                null, 1, 3, StructureContribution.RequirementScope.STRUCTURE, null, null);
        StructureContribution.Builder c1 = StructureContribution.builder();
        c1.declare("ab", structAb); c1.declare("cnt", structCnt);
        c1.increment("cnt"); c1.increment("untracked");
        c1.addAbility("ab", MultiblockAbility.IMPORT_ITEMS, part);
        StructureContribution.Builder c2 = StructureContribution.builder();
        c2.declare("ab", structAb); c2.increment("ab"); c2.increment("cnt");
        StructureAggregateFolder.Result folded = StructureAggregateFolder.fold(pat,
                StructureResultTable.builder(pat)
                        .add(active(p1, new int[0], c1.build()))
                        .add(active(p2, new int[]{1}, c2.build())).build());
        assertTrue(folded.isMatched());
        assertEquals(Integer.valueOf(1), folded.getAbilityCounts().get(MultiblockAbility.IMPORT_ITEMS));
        assertEquals(Integer.valueOf(2), folded.copyOperationState().counts.get("cnt"));
        assertEquals(Integer.valueOf(1), folded.copyOperationState().counts.get("untracked"));
        assertEquals(Integer.valueOf(1), folded.copyOperationState().counts.get("ab"));
        assertNull(folded.get(StructureContributionKey.sum("test:absent")));
    }

    @Test
    void foldIgnoresPieceScopedAndCrossPieceAbilityCountsAndChecksIndexOwners() {
        StructurePiece p1 = makePiece("p1");
        StructurePiece p2 = makePiece("p2");
        MultiPiecePattern pat = new MultiPiecePattern(Arrays.asList(p1, p2));
        StructureContribution.Builder c1 = StructureContribution.builder();
        c1.increment("ab");
        c1.declare("ps", new StructureContribution.Requirement(null, 0, 1, StructureContribution.RequirementScope.PIECE, null, null));
        c1.increment("ps");
        StructureContribution.Builder c2 = StructureContribution.builder();
        c2.declare("ab", new StructureContribution.Requirement(MultiblockAbility.IMPORT_ITEMS, 0, 2, StructureContribution.RequirementScope.STRUCTURE, null, null));
        LongOpenHashSet formed = new LongOpenHashSet(); formed.add(new BlockPos(5, 6, 7).toLong());
        LongOpenHashSet watchedOnly = new LongOpenHashSet(); watchedOnly.add(new BlockPos(8, 9, 10).toLong());
        StructureResultTable table = StructureResultTable.builder(pat)
                .add(PieceEvaluationResult.activeMatched(p1, BlockPos.ORIGIN, null, formed, watchedOnly, c1.build()))
                .add(active(p2, null, c2.build())).build();
        StructureAggregateFolder.Result folded = StructureAggregateFolder.fold(pat, table);
        assertTrue(folded.isMatched());
        assertFalse(folded.copyOperationState().counts.containsKey("ab"));
        assertFalse(folded.copyOperationState().counts.containsKey("ps"));
        StructurePositionIndex idx = StructurePositionIndex.fromResultTable(pat, table);
        assertEquals(Collections.singletonList("p1"), idx.getOwners(new BlockPos(5, 6, 7).toLong()));
        assertEquals(Collections.singletonList("p1"), idx.getOwners(new BlockPos(8, 9, 10).toLong()));
    }

    @Test
    void foldRejectsConflictingRequirementsSchemaConflictsAndReductionErrors() {
        StructurePiece p1 = makePiece("p1");
        StructurePiece p2 = makePiece("p2");
        MultiPiecePattern pat = new MultiPiecePattern(Arrays.asList(p1, p2));
        StructureContribution.Builder r1 = StructureContribution.builder();
        r1.declare("k", new StructureContribution.Requirement(
                null, 1, 2, StructureContribution.RequirementScope.STRUCTURE, null, null));
        StructureContribution.Builder r2 = StructureContribution.builder();
        r2.declare("k", new StructureContribution.Requirement(
                null, 2, 3, StructureContribution.RequirementScope.STRUCTURE, null, null));
        assertFoldFailure(pat, active(p1, null, r1.build()), active(p2, null, r2.build()),
                "Conflicting requirement");

        StructureContribution.Builder s1 = StructureContribution.builder();
        s1.emit(StructureContributionKey.sum("test:x"), 1);
        StructureContribution.Builder s2 = StructureContribution.builder();
        s2.emit(StructureContributionKey.max("test:x"), 2);
        assertFoldFailure(pat, active(p1, null, s1.build()), active(p2, null, s2.build()),
                "conflicting schemas");

        StructureContribution.Builder u1 = StructureContribution.builder();
        u1.emit(StructureContributionKey.uniform("test:u"), 1);
        u1.emit(StructureContributionKey.uniform("test:u"), 2);
        assertFoldFailure(pat, active(p1, null, u1.build()), PieceEvaluationResult.inactive(p2),
                "uniform");
    }

    private static void assertFoldFailure(MultiPiecePattern pat, PieceEvaluationResult a,
                                          PieceEvaluationResult b, String expected) {
        StructureAggregateFolder.Result res = StructureAggregateFolder.fold(pat,
                StructureResultTable.builder(pat).add(a).add(b).build());
        assertFalse(res.isMatched());
        assertTrue(res.getErrorMessage().contains(expected));
    }

    @Test
    void foldHandlesCustomKeyFailurePieceAbilityReqAndMissingAbility() {
        StructurePiece p = makePiece("core");
        MultiPiecePattern limited = new MultiPiecePattern(Collections.singletonList(p),
                Collections.singletonMap(MultiblockAbility.IMPORT_ITEMS, new int[]{1, 1}));
        StructureContributionKey<Integer, Integer> strict = StructureContributionKey.create(
                "test:strict", "strict", () -> 0, (a, e) -> a + e,
                v -> v >= 5 ? StructureContributionKey.Validation.success()
                        : StructureContributionKey.Validation.failure("too small"),
                UnaryOperator.identity(), UnaryOperator.identity());
        StructureContribution.Builder low = StructureContribution.builder();
        low.emit(strict, 2);
        StructureAggregateFolder.Result keyFail = StructureAggregateFolder.fold(limited,
                StructureResultTable.builder(limited).add(active(p, null, low.build())).build());
        assertFalse(keyFail.isMatched());
        assertEquals("too small", keyFail.getErrorMessage());
        StructureContribution.Builder pieceAb = StructureContribution.builder();
        pieceAb.declare("ab", new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, 1, 1, StructureContribution.RequirementScope.PIECE, null, null));
        pieceAb.addAbility("ab", MultiblockAbility.IMPORT_ITEMS, Mockito.mock(IMultiblockPart.class));
        assertTrue(StructureAggregateFolder.fold(limited,
                StructureResultTable.builder(limited).add(active(p, null, pieceAb.build())).build()).isMatched());
        StructureAggregateFolder.Result missing = StructureAggregateFolder.fold(limited,
                StructureResultTable.builder(limited).add(active(p, null, StructureContribution.empty())).build());
        assertFalse(missing.isMatched());
        assertNotNull(missing.getErrorMessage());
        assertEquals(Integer.valueOf(1), missing.getMissingAbilities().get(MultiblockAbility.IMPORT_ITEMS));
        assertTrue(missing.getAggregateValues().isEmpty());
    }
}
