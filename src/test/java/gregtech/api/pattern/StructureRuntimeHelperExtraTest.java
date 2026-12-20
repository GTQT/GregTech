package gregtech.api.pattern;

import gregtech.api.util.RelativeDirection;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureRuntimeHelperExtraTest {

    @Test
    void localPosAcrossHorizontalsAndShapeDescriptions() {
        for (EnumFacing facing : EnumFacing.HORIZONTALS) {
            StructureOrientation orient = StructureOrientation.of(facing, facing, EnumFacing.UP, false, false);
            BlockPos resolved = StructureRuntimeHelper.resolveLocalPos(
                    new BlockPos(1, 2, 3), orient, 1, 0, 2,
                    RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK);
            BlockPos expected = new BlockPos(1, 2, 3).add(RelativeDirection.setActualRelativeOffset(
                    1, 0, 2, facing, EnumFacing.UP, false,
                    new RelativeDirection[]{RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK}));
            assertEquals(expected, resolved);
        }
        assertEquals("fallback=NO_BASELINE",
                StructureRuntimeHelper.formatFallbackDetail(StructureIncrementalFallbackReason.NO_BASELINE, ""));
        assertEquals("fallback=NO_BASELINE, detail=why",
                StructureRuntimeHelper.formatFallbackDetail(StructureIncrementalFallbackReason.NO_BASELINE, "why"));
        assertEquals("path=runtime-detector, singleTemplate=false, pieces=2",
                StructureRuntimeHelper.describeShape(true, true, false, 2));
        assertEquals("path=definition, singleTemplate=true, pieces=1",
                StructureRuntimeHelper.describeShape(true, false, true, 1));
        assertEquals("path=v3-typed-single, singleTemplate=true, pieces=1",
                StructureRuntimeHelper.describeShape(false, false, true, 1));
        assertEquals("path=v3-typed-pattern, singleTemplate=false, pieces=3",
                StructureRuntimeHelper.describeShape(false, false, false, 3));
    }

    @Test
    void detectorAggregateHelpersAndBuildFailureTrace() {
        assertTrue(StructureRuntimeHelper.usedActiveGraphFallback(true, false, "active-graph-fallback"));
        assertFalse(StructureRuntimeHelper.usedActiveGraphFallback(false, false, "active-graph-fallback"));
        assertFalse(StructureRuntimeHelper.usedActiveGraphFallback(true, true, "active-graph-fallback"));
        assertFalse(StructureRuntimeHelper.usedActiveGraphFallback(true, false, "other"));
        assertTrue(StructureRuntimeHelper.usedIncrementalEvaluator(true, "incremental"));
        assertFalse(StructureRuntimeHelper.usedIncrementalEvaluator(false, "incremental"));
        assertFalse(StructureRuntimeHelper.usedIncrementalEvaluator(true, "other"));
        assertEquals("a", StructureRuntimeHelper.appendDetail("a", ""));
        assertEquals("b", StructureRuntimeHelper.appendDetail("", "b"));
        assertEquals("a; b", StructureRuntimeHelper.appendDetail("a", "b"));
        assertNull(StructureRuntimeHelper.appendDetail(null, null));
        assertEquals("unloaded", StructureRuntimeHelper.formatWorldBlockState(false, "stone"));
        assertEquals("stone", StructureRuntimeHelper.formatWorldBlockState(true, "stone"));
        assertEquals("runtime detector matched", StructureRuntimeHelper.resolveDetectorExpected(""));
        assertEquals("exp", StructureRuntimeHelper.resolveDetectorExpected("exp"));
        assertEquals("runtime detector rejected the structure", StructureRuntimeHelper.resolveDetectorActual(null));
        assertEquals("act", StructureRuntimeHelper.resolveDetectorActual("act"));
    }

    @Test
    void failurePositionsKindsMessagesAndTraceBuilder() {
        BlockPos ctrl = new BlockPos(1, 2, 3);
        BlockPos fail = new BlockPos(4, 5, 6);
        assertEquals(ctrl, StructureRuntimeHelper.resolveFailurePos(null, ctrl));
        assertEquals(fail, StructureRuntimeHelper.resolveFailurePos(fail, ctrl));
        assertEquals(StructureFailureTrace.Kind.COUNT_LIMIT, StructureRuntimeHelper.resolveDetectorFailureKind(true));
        assertEquals(StructureFailureTrace.Kind.BLOCK_MISMATCH, StructureRuntimeHelper.resolveDetectorFailureKind(false));
        assertEquals(StructureFailureTrace.Kind.MISSING_ABILITY, StructureRuntimeHelper.resolveAggregateFailureKind(false));
        assertEquals(StructureFailureTrace.Kind.COUNT_LIMIT, StructureRuntimeHelper.resolveAggregateFailureKind(true));
        assertEquals("required abilities present",
                StructureRuntimeHelper.resolveAggregateExpected(StructureFailureTrace.Kind.MISSING_ABILITY));
        assertEquals("typed contributions satisfied",
                StructureRuntimeHelper.resolveAggregateExpected(StructureFailureTrace.Kind.COUNT_LIMIT));
        assertEquals("Runtime detector contribution validation failed",
                StructureRuntimeHelper.resolveAggregateMessage(""));
        assertEquals("msg", StructureRuntimeHelper.resolveAggregateMessage("msg"));
        assertEquals("unknown", StructureRuntimeHelper.resolveControllerId(""));
        assertEquals("unknown", StructureRuntimeHelper.resolveControllerId(null));
        assertEquals("id", StructureRuntimeHelper.resolveControllerId("id"));
    }
}
