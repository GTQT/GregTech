package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureCompiler;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.util.RelativeDirection;

import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class StructureSnapshotServiceExtraTest {

    private static IStructureElement<?> snapshotElement(boolean matchResult) {
        IStructureElement<?> el = Mockito.mock(IStructureElement.class);
        when(el.isCenter()).thenReturn(true);
        when(el.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
        when(el.check(any())).thenReturn(matchResult);
        when(el.match(any())).thenReturn(matchResult);
        when(el.compile()).thenAnswer(inv -> CompiledStructureElement.compile(el));
        return el;
    }

    private static PieceTemplate singleCellTemplate(IStructureElement<?> el) {
        return new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', el).buildPieceTemplate();
    }

    private static StructureSnapshotResult run(StructureDefinition<?> def,
                                               MultiPiecePattern pattern,
                                               boolean allowsFlip) {
        StructureSnapshotOperationService svc = new StructureSnapshotOperationService(
                new StructureOperationContext(def, pattern, new PieceRuntimes(pattern)));
        StructureOperationRequest req = StructureOperationRequest.snapshotCheck(
                Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN,
                StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, allowsFlip),
                null);
        return svc.checkSnapshot(req);
    }

    @Test
    void rejectsUnsupportedDefinitionAndMatchesUnflippedAndFlipped() {
        IStructureElement<?> unsafe = Mockito.mock(IStructureElement.class);
        when(unsafe.isCenter()).thenReturn(true);
        when(unsafe.getCapabilities()).thenReturn(StructureElementCapability.standard());
        when(unsafe.compile()).thenAnswer(inv -> CompiledStructureElement.compile(unsafe));
        StructureDefinition<?> def = StructureDefinition.builder(
                        RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .piece("core", Vec3i.NULL_VECTOR, "S").where('S', unsafe).build();
        assertEquals(StructureSnapshotResult.Outcome.CAPABILITY_UNSUPPORTED,
                run(def, def.getCompiledPattern(), false).getOutcome());

        PieceTemplate tpl = singleCellTemplate(snapshotElement(true));
        StructurePiece match = new StructurePiece("core", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                null, (s, o, or, p, r, sess) -> {
                    r.getState().formedRepetitionCount[0] = 1;
                    return true;
                });
        StructureSnapshotResult ok = run(null, new MultiPiecePattern(Collections.singletonList(match)), true);
        assertTrue(ok.isMatched() && !ok.isFlipped());
        assertEquals(1, ok.getProgressDepth());

        StructurePiece flipOnly = new StructurePiece("flip", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                null, (s, o, or, p, r, sess) -> or.isFlipped());
        StructureSnapshotResult flipped = run(null, new MultiPiecePattern(Collections.singletonList(flipOnly)), true);
        assertTrue(flipped.isMatched() && flipped.isFlipped());
        StructureSnapshotResult noFlip = run(null, new MultiPiecePattern(Collections.singletonList(flipOnly)), false);
        assertFalse(noFlip.isMatched());
        assertEquals("flip", noFlip.getFailurePiece());
    }

    @Test
    void handlesOptionalPieceRepeatGroupAndRequirementFailure() {
        PieceTemplate tpl = singleCellTemplate(snapshotElement(true));
        StructurePiece opt = new StructurePiece("opt", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                null, (s, o, or, p, r, sess) -> false, true, true);
        RepeatGroupPiece rep = new RepeatGroupPiece("rep", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                null, new int[]{2}, new int[][]{{1, 1}}, new int[]{1}, null,
                new int[]{0, 0, 0, 0, 0}, StructureCompiler.SearchStrategy.SLIDING_1D);
        StructureSnapshotResult optAndRep = run(null, new MultiPiecePattern(Arrays.asList(opt, rep)), false);
        assertTrue(optAndRep.isMatched());
        assertEquals(2, optAndRep.getProgressDepth());

        StructurePiece badReq = new StructurePiece("req", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                null, (s, o, or, p, r, sess) -> {
                    new StructureMatchCollector(sess.getOperationState(), true).declareCount("x", 1, 1, null, null);
                    return true;
                });
        StructureSnapshotResult reqFail = run(null, new MultiPiecePattern(Collections.singletonList(badReq)), false);
        assertFalse(reqFail.isMatched());
        assertEquals("requirements", reqFail.getFailurePiece());
    }

    @Test
    void rejectsWrongKindAndHandlesInactivePieceAndRepeatCounts() {
        PieceTemplate tpl = singleCellTemplate(snapshotElement(true));
        MultiPiecePattern single = new MultiPiecePattern(Collections.singletonList(
                new StructurePiece("core", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null, (s, o, or, p, r, sess) -> true)));
        StructureSnapshotOperationService svc = new StructureSnapshotOperationService(
                new StructureOperationContext(null, single, new PieceRuntimes(single)));
        StructureOperationRequest wrong = StructureOperationRequest.check(StructureGuardTestSupport.createWorld(),
                BlockPos.ORIGIN, StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false), false, null);
        assertThrows(IllegalArgumentException.class, () -> svc.checkSnapshot(wrong));
        StructureDefinition<?> def = StructureDefinition.builder(RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .piece("core", Vec3i.NULL_VECTOR, "S").where('S', snapshotElement(true)).build();
        assertEquals(StructureSnapshotResult.Outcome.MATCHED, run(def, def.getCompiledPattern(), false).getOutcome());
        StructurePiece cond = new StructurePiece("off", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                ctx -> false, (s, o, or, p, r, sess) -> false);
        assertEquals(StructureSnapshotResult.Outcome.CAPABILITY_UNSUPPORTED,
                run(null, new MultiPiecePattern(Collections.singletonList(cond)), false).getOutcome());
        int[] seenReps = new int[1];
        StructurePiece counted = new StructurePiece("cnt", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                null, (s, o, or, p, r, sess) -> { r.getState().formedRepetitionCount[0] = 2; return true; });
        StructurePiece observer = new StructurePiece("obs", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                null, (s, o, or, p, r, sess) -> { seenReps[0] = p.getPieceRepeats("cnt")[0]; return true; });
        StructureSnapshotResult repRes = run(null, new MultiPiecePattern(Arrays.asList(counted, observer)), false);
        assertTrue(repRes.isMatched()); assertEquals(2, repRes.getProgressDepth()); assertEquals(2, seenReps[0]);
    }
}
