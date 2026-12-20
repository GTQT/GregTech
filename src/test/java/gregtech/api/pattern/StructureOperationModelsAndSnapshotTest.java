package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.util.RelativeDirection;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureOperationModelsAndSnapshotTest {

    private static PieceTemplate singleCellTemplate(IStructureElement<?> element) {
        when(element.isCenter()).thenReturn(true);
        when(element.compile()).thenAnswer(inv -> CompiledStructureElement.compile(element));
        return new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', element).buildPieceTemplate();
    }

    @Test
    void operationContextChecksHasSnapshotCheckerAndDiagnosticsDescribe() {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
        PieceTemplate tpl = singleCellTemplate(center);
        StructurePiece noop = new StructurePiece("noop", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
        MultiPiecePattern noopPattern = new MultiPiecePattern(Collections.singletonList(noop));
        assertFalse(StructureOperationContext.supportsSnapshotMatch(noopPattern));

        DynamicOffsetPiece snapPiece = new DynamicOffsetPiece(
                "dyn", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null, "base", new int[]{0, 1, 0});
        MultiPiecePattern snapPattern = new MultiPiecePattern(Collections.singletonList(snapPiece));
        assertTrue(StructureOperationContext.supportsSnapshotMatch(snapPattern));
        StructureOperationContext ctx = new StructureOperationContext(null, snapPattern, new PieceRuntimes(snapPattern));
        assertEquals("v3-typed-pattern", ctx.checkTracePath());
        assertEquals("pieces=1", ctx.describe());
        assertNotNull(ctx.newCandidateRuntimes());

        StructurePiece cond = new StructurePiece("c", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                ignored -> true, (s, o, or, p, r, sess) -> true);
        assertFalse(StructureOperationContext.supportsSnapshotMatch(
                new MultiPiecePattern(Collections.singletonList(cond))));
        IStructureElement<?> unsafe = Mockito.mock(IStructureElement.class);
        when(unsafe.getCapabilities()).thenReturn(StructureElementCapability.standard());
        DynamicOffsetPiece unsafePiece = new DynamicOffsetPiece(
                "u", singleCellTemplate(unsafe), Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null, "b", new int[]{0, 1, 0});
        assertFalse(StructureOperationContext.supportsSnapshotMatch(
                new MultiPiecePattern(Collections.singletonList(unsafePiece))));
    }

    @Test
    void operationDiagnosticsGettersAndDescribeHandleEmptyAndPresentDetail() {
        StructureOperationDiagnostics diag = StructureOperationDiagnostics.of("path", "OP", "detail", -3);
        assertEquals("path", diag.getPath());
        assertEquals("OP", diag.getOperation());
        assertEquals("detail", diag.getDetail());
        assertEquals(0, diag.getPieceCount());
        assertTrue(diag.describe().contains("detail=detail"));
        assertFalse(StructureOperationDiagnostics.of("p", "O", "", 2).describe().contains("detail="));
        assertFalse(StructureOperationDiagnostics.empty().describe().contains("detail="));
    }

    @Test
    void operationStateReplaceWithSelfIsSafeAndCopiesAbilityPartSets() {
        StructureOperationState state = new StructureOperationState();
        IMultiblockPart part = Mockito.mock(IMultiblockPart.class);
        state.counts.put("k", 2);
        state.uniformChannelValues.put("tier", 3);
        state.abilityParts.put(MultiblockAbility.IMPORT_ITEMS, new HashSet<>(Collections.singleton(part)));
        state.countedAbilityParts.put("slot", new HashSet<>(Collections.singleton(part)));
        state.replaceWith(state);
        assertEquals(Integer.valueOf(2), state.counts.get("k"));
        assertEquals(Integer.valueOf(3), state.uniformChannelValues.get("tier"));

        StructureOperationState copy = state.copy();
        state.counts.put("k", 9);
        state.abilityParts.get(MultiblockAbility.IMPORT_ITEMS).clear();
        assertEquals(Integer.valueOf(2), copy.counts.get("k"));
        assertEquals(Integer.valueOf(3), copy.uniformChannelValues.get("tier"));
        assertEquals(Collections.singleton(part), copy.getExplicitAbilityParts(MultiblockAbility.IMPORT_ITEMS));
        assertTrue(copy.getExplicitAbilityParts(MultiblockAbility.EXPORT_ITEMS).isEmpty());
    }

    @Test
    void operationStateReplaceWithOverwritesAllFieldsFromSource() {
        StructureOperationState dst = new StructureOperationState();
        IMultiblockPart oldPart = Mockito.mock(IMultiblockPart.class);
        IMultiblockPart newPart = Mockito.mock(IMultiblockPart.class);
        dst.counts.put("old", 1); dst.abilityCounts.put(MultiblockAbility.IMPORT_ITEMS, 1);
        dst.requirements.put("old", new StructureMatchCollector.CountRequirement(null, 1, 2, null, null));
        dst.abilityParts.put(MultiblockAbility.IMPORT_ITEMS, new HashSet<>(Collections.singleton(oldPart)));
        dst.countedAbilityParts.put("old", new HashSet<>(Collections.singleton(oldPart)));
        dst.parts.add(oldPart); dst.variantActiveBlocks.add(BlockPos.ORIGIN);
        dst.uniformChannelAggregates.put("old", "v"); dst.uniformChannelValues.put("old", 1);
        StructureOperationState src = new StructureOperationState();
        src.counts.put("new", 2); src.parts.add(newPart);
        src.uniformChannelAggregates.put("ch", "x"); src.uniformChannelValues.put("ch", 3);
        dst.replaceWith(src);
        assertTrue(dst.counts.containsKey("new") && !dst.counts.containsKey("old"));
        assertTrue(dst.abilityCounts.isEmpty() && dst.requirements.isEmpty());
        assertTrue(dst.abilityParts.isEmpty() && dst.countedAbilityParts.isEmpty());
        assertEquals(Collections.singleton(newPart), dst.parts);
        assertTrue(dst.variantActiveBlocks.isEmpty());
        assertEquals("x", dst.uniformChannelAggregates.get("ch"));
        assertFalse(dst.uniformChannelAggregates.containsKey("old"));
        assertEquals(Integer.valueOf(3), dst.uniformChannelValues.get("ch"));
        assertFalse(dst.uniformChannelValues.containsKey("old"));
    }

    @Test
    void snapshotResultSelectFailureGettersAndSnapshotServiceUnsupportedPath() {
        StructureSnapshotResult matched = StructureSnapshotResult.matched(false, 1);
        StructureSnapshotResult unsup = StructureSnapshotResult.capabilityUnsupported();
        StructureSnapshotResult shallow = StructureSnapshotResult.mismatch(false, "a", 1);
        StructureSnapshotResult deep = StructureSnapshotResult.mismatch(true, "b", 3);
        StructureOperationDiagnostics diag = StructureOperationDiagnostics.of("p", "SNAPSHOT_CHECK", null, 1);
        StructureSnapshotResult withDiag = deep.withDiagnostics(diag);

        assertTrue(withDiag.isFlipped());
        assertEquals("b", withDiag.getFailurePiece());
        assertEquals(3, withDiag.getProgressDepth());
        assertSame(diag, withDiag.getDiagnostics());
        assertNull(matched.getFailurePiece());
        assertSame(matched, StructureSnapshotResult.selectFailure(unsup, matched));
        assertSame(matched, StructureSnapshotResult.selectFailure(matched, deep));
        assertSame(shallow, StructureSnapshotResult.selectFailure(unsup, shallow));
        assertSame(shallow, StructureSnapshotResult.selectFailure(shallow, unsup));
        assertSame(deep, StructureSnapshotResult.selectFailure(shallow, deep));
        assertSame(deep, StructureSnapshotResult.selectFailure(deep, shallow));
    }

    @Test
    void snapshotServiceRejectsNoopPatternWithCapabilityUnsupported() {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
        StructurePiece noop = new StructurePiece("noop", singleCellTemplate(center),
                Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
        MultiPiecePattern pattern = new MultiPiecePattern(Collections.singletonList(noop));
        StructureSnapshotOperationService svc = new StructureSnapshotOperationService(
                new StructureOperationContext(null, pattern, new PieceRuntimes(pattern)));
        StructureOperationRequest req = StructureOperationRequest.snapshotCheck(
                Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN,
                StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false),
                null);
        assertEquals(StructureSnapshotResult.Outcome.CAPABILITY_UNSUPPORTED, svc.checkSnapshot(req).getOutcome());
    }
}
