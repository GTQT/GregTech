package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class PieceEvaluationResultAndTableTest {

    private static StructurePiece makePiece(String name, boolean optional) {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        return new StructurePiece(name, tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null,
                null, true, optional);
    }

    @Test
    void inactiveOptionalAndAspectEqualsCoverAllSixAspects() {
        StructurePiece mandatory = makePiece("m", false);
        StructurePiece optional = makePiece("o", true);
        assertThrows(IllegalArgumentException.class,
                () -> PieceEvaluationResult.optionalUnmatched(mandatory, new LongOpenHashSet()));
        PieceEvaluationResult optRes = PieceEvaluationResult.optionalUnmatched(
                optional, new LongOpenHashSet(new long[]{1L}));
        assertTrue(optRes.isOptionalUnmatched());
        assertEquals(PieceEvaluationResult.Status.OPTIONAL_UNMATCHED, optRes.getStatus());
        assertFalse(optRes.isActive());

        PieceEvaluationResult a = PieceEvaluationResult.activeMatched(mandatory, BlockPos.ORIGIN,
                new int[]{1}, new LongOpenHashSet(new long[]{1L}), new LongOpenHashSet(new long[]{1L}), StructureContribution.empty());
        PieceEvaluationResult b = PieceEvaluationResult.activeMatched(mandatory, BlockPos.ORIGIN,
                new int[]{2}, new LongOpenHashSet(new long[]{1L}), new LongOpenHashSet(new long[]{1L}), StructureContribution.empty());
        PieceEvaluationResult inactive = PieceEvaluationResult.inactive(mandatory);
        assertFalse(a.isOptionalUnmatched());
        assertTrue(a.aspectEquals(a, PieceDependencyAspect.ACTIVATION));
        assertTrue(a.aspectEquals(b, PieceDependencyAspect.ACTIVATION));
        assertTrue(a.aspectEquals(b, PieceDependencyAspect.CENTER));
        assertFalse(a.aspectEquals(b, PieceDependencyAspect.REPETITIONS));
        assertTrue(a.aspectEquals(b, PieceDependencyAspect.CONTRIBUTION_VALUE));
        assertTrue(a.aspectEquals(b, PieceDependencyAspect.CONTROLLER_STATE));
        assertFalse(a.aspectEquals(b, PieceDependencyAspect.ANY_RESULT));
        assertFalse(a.aspectEquals(inactive, PieceDependencyAspect.ACTIVATION));
        assertTrue(a.semanticallyEquals(a));
        assertFalse(a.semanticallyEquals(b));
    }

    @Test
    void activeMatchedOverloadsHandleNullRepsAndRichContributions() {
        StructurePiece piece = makePiece("rich", false);
        StructureContribution.Builder cb = StructureContribution.builder();
        cb.declare("k", new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, 1, 2,
                StructureContribution.RequirementScope.STRUCTURE, null, null));
        cb.increment("k");
        IMultiblockPart part = Mockito.mock(IMultiblockPart.class);
        cb.addPart(part);
        cb.addAbility("k", MultiblockAbility.IMPORT_ITEMS, part);
        cb.addVariantActiveBlock(new BlockPos(1, 2, 3));
        cb.emit(StructureContributionKey.sum("test:s"), 5);

        PieceRuntime runtime = new PieceRuntime(piece);
        PieceEvaluationResult r1 = PieceEvaluationResult.activeMatchedWithRuntime(
                piece, BlockPos.ORIGIN, null, new LongOpenHashSet(), new LongOpenHashSet(),
                runtime, cb.build());
        PieceEvaluationResult r2 = PieceEvaluationResult.activeMatched(
                piece, BlockPos.ORIGIN, null, new LongOpenHashSet(), new LongOpenHashSet(),
                (PieceRuntime.Publication) null, cb.build());
        assertArrayEquals(new int[0], r1.getRepetitions());
        assertTrue(r1.aspectEquals(r2, PieceDependencyAspect.REPETITIONS));
        assertTrue(r1.aspectEquals(r2, PieceDependencyAspect.ANY_RESULT));
        assertTrue(r1.semanticallyEquals(r2));
    }

    @Property(tries = 100)
    void fingerprintIsIndependentOfLongSetInsertionOrder(
            @ForAll @Size(max = 8) List<Long> values) {
        StructurePiece piece = makePiece("p", false);
        LongOpenHashSet forward = new LongOpenHashSet(values);
        List<Long> revList = new ArrayList<>(values);
        Collections.reverse(revList);
        LongOpenHashSet reverse = new LongOpenHashSet(revList);

        PieceEvaluationResult r1 = PieceEvaluationResult.activeMatched(
                piece, BlockPos.ORIGIN, new int[]{1}, forward, forward, StructureContribution.empty());
        PieceEvaluationResult r2 = PieceEvaluationResult.activeMatched(
                piece, BlockPos.ORIGIN, new int[]{1}, reverse, reverse, StructureContribution.empty());
        assertEquals(r1.getSemanticFingerprint(), r2.getSemanticFingerprint());
        assertTrue(r1.semanticallyEquals(r2));
    }

    @Test
    void resultTableCoversEmptySingleMultiOrderAndSemanticEquality() {
        MultiPiecePattern emptyPattern = new MultiPiecePattern(Collections.emptyList());
        StructureResultTable emptyTable = StructureResultTable.builder(emptyPattern).build();
        assertEquals(0, emptyTable.size());
        assertTrue(emptyTable.getResults().isEmpty());
        assertNull(emptyTable.get("none"));
        assertTrue(emptyTable.semanticallyEquals(emptyTable));

        StructurePiece p1 = makePiece("one", false);
        StructurePiece p2 = makePiece("two", false);
        MultiPiecePattern single = new MultiPiecePattern(Collections.singletonList(p1));
        PieceEvaluationResult res1 = PieceEvaluationResult.inactive(p1);
        StructureResultTable t1 = StructureResultTable.builder(single).add(res1).build();
        assertEquals(1, t1.size());
        assertSame(res1, t1.get(p1));
        assertSame(res1, t1.get("one"));
        assertNull(t1.get("missing"));
        assertThrows(IllegalStateException.class, () -> StructureResultTable.builder(single).build());
        assertThrows(IllegalArgumentException.class,
                () -> StructureResultTable.builder(single).add(PieceEvaluationResult.inactive(p2)));
        assertThrows(IllegalArgumentException.class,
                () -> StructureResultTable.builder(single).add(res1).add(res1));

        assertMultiAndMismatchTables(emptyTable, t1, p1, p2);
    }

    private static void assertMultiAndMismatchTables(StructureResultTable emptyTable,
                                                     StructureResultTable singleTable,
                                                     StructurePiece p1,
                                                     StructurePiece p2) {
        MultiPiecePattern two = new MultiPiecePattern(Arrays.asList(p1, p2));
        StructureResultTable t2a = StructureResultTable.builder(two)
                .add(PieceEvaluationResult.inactive(p1))
                .add(PieceEvaluationResult.inactive(p2)).build();
        StructureResultTable t2b = StructureResultTable.builder(two)
                .add(PieceEvaluationResult.inactive(p1))
                .add(PieceEvaluationResult.inactive(p2)).build();
        assertEquals(2, t2a.size());
        assertTrue(t2a.semanticallyEquals(t2b));
        assertFalse(singleTable.semanticallyEquals(emptyTable));
        assertFalse(singleTable.semanticallyEquals(t2a));

        StructurePiece p1Alt = makePiece("one", false);
        MultiPiecePattern singleAlt = new MultiPiecePattern(Collections.singletonList(p1Alt));
        StructureResultTable altTable = StructureResultTable.builder(singleAlt)
                .add(PieceEvaluationResult.inactive(p1Alt)).build();
        assertEquals(singleTable.getSemanticFingerprint(), altTable.getSemanticFingerprint());
        assertFalse(singleTable.semanticallyEquals(altTable));
        assertFalse(PieceEvaluationResult.inactive(p1).aspectEquals(
                PieceEvaluationResult.activeMatched(p1, BlockPos.ORIGIN, new int[]{1},
                        new LongOpenHashSet(), new LongOpenHashSet(), StructureContribution.empty()),
                PieceDependencyAspect.ACTIVATION));
        assertFalse(PieceEvaluationResult.activeMatched(p1, BlockPos.ORIGIN, new int[]{1},
                new LongOpenHashSet(), new LongOpenHashSet(), StructureContribution.empty())
                .aspectEquals(PieceEvaluationResult.activeMatched(p1, new BlockPos(1, 0, 0), new int[]{1},
                        new LongOpenHashSet(), new LongOpenHashSet(), StructureContribution.empty()),
                        PieceDependencyAspect.CENTER));
    }
}
