package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.util.RelativeDirection;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class Issue18RuntimeAuditFixesTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    private static IStructureElement<?> centerEl() {
        IStructureElement<?> el = Mockito.mock(IStructureElement.class);
        when(el.isCenter()).thenReturn(true);
        when(el.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
        when(el.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.TYPED_CONTRIBUTION);
        when(el.hasExplicitIncrementalContract()).thenReturn(true);
        when(el.getDependencies()).thenReturn(Collections.emptySet());
        when(el.compile()).thenAnswer(inv -> CompiledStructureElement.compile(el));
        return el;
    }

    @Test
    void incrementalCheckFiltersUnknownDirtyRootsAndTracksVisitedCount() {
        IStructureElement<?> center = centerEl();
        when(center.match(any())).thenReturn(true);
        StructureDefinition<?> def = StructureDefinition.builder(
                        RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .piece("core", Vec3i.NULL_VECTOR, "S").where('S', center).build();
        MultiPiecePattern pat = def.getCompiledPattern();
        PieceRuntimes runtimes = new PieceRuntimes(pat);
        StructurePiece core = pat.getPieceList().get(0);
        StructureResultTable table = StructureResultTable.builder(pat)
                .add(PieceEvaluationResult.inactive(core)).build();
        StructureOrientation orient = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false);
        CommittedStructureGraph baseline = CommittedStructureGraph.create(
                table, StructureAggregateFolder.fold(pat, table),
                StructurePositionIndex.fromResultTable(pat, table),
                runtimes.capturePublication(), orient,
                StructureExternalDependencySnapshot.capture(Collections.emptyList(), null));
        StructureCheckOperationService svc = new StructureCheckOperationService(
                new StructureOperationContext(def, pat, runtimes));
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        StructureCheckResult res = svc.checkIncremental(
                StructureOperationRequest.check(world, BlockPos.ORIGIN, orient, false, null),
                baseline, Collections.singleton("ghost_piece"), def.getEligibilityPlan(), null);
        assertEquals(0, res.getIncrementalCheckResult().getRecheckedPieces());
        assertEquals(1, res.getIncrementalCheckResult().getReusedPieces());
    }

    @Test
    void spawnHintsResolvesRepeatablePriorCountWithoutCachedFormedReps() {
        List<BlockPos> visited = new ArrayList<>();
        IStructureElement<?> bodyEl = centerEl();
        when(bodyEl.spawnHintWithResult(any(), any())).thenReturn(StructureHintRenderResult.skipped(StructureHintRenderResult.Source.TRIGGER));
        when(bodyEl.spawnHintWithResult(any())).thenReturn(StructureHintRenderResult.skipped(StructureHintRenderResult.Source.CONTEXT));
        IStructureElement<?> capEl = centerEl();
        when(capEl.spawnHintWithResult(any(), any())).thenAnswer(inv -> {
            visited.add(((StructureEvaluationContext<?>) inv.getArgument(0)).getPos());
            return StructureHintRenderResult.rendered(StructureHintRenderResult.Source.TRIGGER);
        });
        RelativeDirection[] dirs = {RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK};
        MultiPiecePattern pat = StructureDefinition.builder(dirs[0], dirs[1], dirs[2])
                .repeatablePiece("body", new String[][]{{"S"}}, Vec3i.NULL_VECTOR)
                    .repeatAxes(2).repeatRange(1, 4).stepSizes(1).channelNames("len").where('S', bodyEl).end()
                .piece("cap", Vec3i.NULL_VECTOR, "S").positionedAfterRepeatable("body", new int[]{0, 0, 1})
                    .where('S', capEl).build().getCompiledPattern();
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestController ctrl = StructureGuardTestSupport.placeTwoBlockController(world, BlockPos.ORIGIN);
        StructureOrientation orient = StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false);
        pat.spawnHintsAllPiecesWithResult(world, ctrl, orient,
                Collections.singletonMap("len", 3), new PieceRuntimes(pat), ItemStack.EMPTY);
        BlockPos expected = BlockPos.ORIGIN.add(RelativeDirection.setActualRelativeOffset(0, 0, 3, EnumFacing.NORTH, EnumFacing.UP, false, dirs));
        assertEquals(Collections.singletonList(expected), visited);
    }
}
