package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.impl.CountedElement;
import gregtech.api.pattern.element.impl.HatchElement;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.RelativeDirection;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class StructureFailureCostTest {

    @Test
    void failedCellAndTraceCopyDeferPreviewUntilExpectedNameIsRequested() {
        TrackedHatch hatch = new TrackedHatch();
        PieceTemplate template = new PieceTemplate(new IStructureElement<?>[][][] { { { hatch } } },
                new RelativeDirection[] { RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK },
                new int[][] { { 1, 1 } }, null, new int[5], null);
        PieceRuntimeState piece = new PieceRuntimeState(template);
        StructureOrientation orientation = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.UP, false, false);

        assertFalse(piece.checkPatternAtSnapshotExact(mock(IBlockAccess.class), BlockPos.ORIGIN, orientation,
                0, 0, 0, new StructureMatchSession()));
        StructureFailureTrace trace = new StructureFailureTrace.Builder("test", BlockPos.ORIGIN)
                .error(piece.getError()).build();
        StructureFailureTrace copy = new StructureFailureTrace.Builder("test", BlockPos.ORIGIN)
                .copyError(trace).build();

        assertEquals(0, hatch.previewReads);
        assertNull(copy.getExpected());
        assertEquals(1, hatch.previewReads);
        assertEquals(0, hatch.tooltipReads);
        assertEquals(0, hatch.candidateReads);
    }

    @Test
    void countedHatchOnlyCreatesBlockCandidatesForInteractivePreview() {
        TrackedHatch hatch = new TrackedHatch();
        CountedElement counted = new CountedElement(hatch, 1, 2, 0, -1, 1);
        BlockWorldState state = new BlockWorldState();
        state.update(null, BlockPos.ORIGIN, null, StructureElementPreviewEntry.fromElement(counted));
        PatternError error = new PatternError();
        state.setError(error);
        state.update(null, BlockPos.ORIGIN.up(), null);

        assertTrue(error.getRepresentatives().isEmpty());
        assertTrue(error.getCandidates().isEmpty());
        assertEquals(0, hatch.candidateReads);
        error.getPreviewEntry().getPreview().getLimited().get(0).getCandidates();
        assertEquals(1, hatch.candidateReads);
    }

    @Test
    void failedTransactionSnapshotsSharedMutableValueOnceAndRestoresIt() {
        AtomicInteger copies = new AtomicInteger();
        StructureSessionKey<int[]> key = StructureSessionKey.copying("count", value -> {
            copies.incrementAndGet();
            return value.clone();
        });
        StructureMatchSession session = new StructureMatchSession();
        session.set(key, new int[] { 7 });
        BlockWorldState state = new BlockWorldState();
        state.update(null, BlockPos.ORIGIN, session);
        StructureEvaluationContext<Object> context = new StructureEvaluationContext<>()
                .update(null, session, state, StructureEvaluationContext.Operation.MATCH_WORLD);

        assertFalse(context.transaction(() -> {
            assertEquals(1, copies.get());
            session.get(key)[0]++;
            return false;
        }));
        assertEquals(7, session.get(key)[0]);
        assertEquals(2, copies.get());
    }

    @Test
    void probeRollsBackBothSessionsWhenWorldStateAndContextAreDistinct() {
        StructureSessionKey<String> key = StructureSessionKey.immutable("status");
        StructureMatchSession outer = new StructureMatchSession();
        StructureMatchSession inner = outer.fork();
        BlockWorldState state = new BlockWorldState();
        state.update(null, BlockPos.ORIGIN, outer);
        StructureEvaluationContext<Object> context = new StructureEvaluationContext<>()
                .update(null, inner, state, StructureEvaluationContext.Operation.PREVIEW);

        context.probeAction(probe -> {
            state.getSession().set(key, "outer");
            probe.getSession().set(key, "inner");
        });
        assertNull(outer.get(key));
        assertNull(inner.get(key));
    }

    private static final class TrackedHatch extends HatchElement {

        private int previewReads;
        private int tooltipReads;
        private int candidateReads;

        private TrackedHatch() {
            super(new MultiblockAbility<>("test", Object.class));
        }

        @Override
        public StructureElementPreview getPreview() {
            previewReads++;
            return super.getPreview();
        }

        @Override
        public void addPreviewTooltip(List<String> tooltip) {
            tooltipReads++;
        }

        @Override
        public BlockInfo[] getCandidates() {
            candidateReads++;
            return new BlockInfo[0];
        }
    }
}
