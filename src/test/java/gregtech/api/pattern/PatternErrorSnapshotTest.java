package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class PatternErrorSnapshotTest {

    @Test
    void unboundPatternErrorAccessorsAreNullSafe() {
        PatternError error = new PatternError();

        assertNull(error.getWorld());
        assertNull(error.getPos());
        assertNull(error.getPreviewEntry());
        assertNull(error.getSnapshotBlockState());
        assertNull(error.getSnapshotTileEntity());
        assertTrue(error.getCandidates().isEmpty());
        assertEquals("", error.getPosString(error.getPos()));
        assertNull(StructureFailureTrace.describeCell(error));
    }

    @Test
    void errorSnapshotsSurviveMutableBlockPosReuseAndWorldStateRecycling() {
        IBlockAccess access = Mockito.mock(IBlockAccess.class);
        IBlockState originalState = Mockito.mock(IBlockState.class);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(10, 20, 30);
        when(access.getBlockState(cursor)).thenReturn(originalState);

        StructureElementPreviewEntry preview = StructureElementPreviewEntry.of(
                StructureElementPreview.empty(), Collections.singletonList("tip.line"));
        BlockWorldState worldState = new BlockWorldState();
        worldState.updateFromBlockAccess(access, cursor, null, preview);

        PatternError error = new PatternError();
        worldState.setError(error);

        cursor.setPos(99, 88, 77);
        worldState.updateFromBlockAccess(access, cursor, null);

        assertEquals(new BlockPos(10, 20, 30), error.getPos());
        assertSame(originalState, error.getSnapshotBlockState());
        assertSame(preview, error.getPreviewEntry());
        assertEquals("[X:10 Y:20 Z:30]", error.getPosString(error.getPos()));
        assertEquals(new BlockPos(10, 20, 30).toString(), StructureFailureTrace.describeCell(error));
    }

    @Test
    void restoreErrorPreservesCapturedSnapshotWithoutRebinding() {
        BlockWorldState worldState = new BlockWorldState();
        worldState.update(null, new BlockPos(1, 2, 3), null);
        PatternError captured = new PatternError();
        worldState.setError(captured);

        worldState.update(null, new BlockPos(9, 9, 9), null);
        worldState.restoreError(captured);

        assertSame(captured, worldState.getError());
        assertEquals(new BlockPos(1, 2, 3), captured.getPos());
    }

    @Test
    void failureTraceClassifiesMissingAbilityCountLimitAndMismatch() {
        assertEquals(StructureFailureTrace.Kind.MISSING_ABILITY,
                StructureFailureTrace.classifyError(new PatternError(),
                        Collections.singletonMap(MultiblockAbility.IMPORT_ITEMS, 1)));
        assertEquals(StructureFailureTrace.Kind.COUNT_LIMIT,
                StructureFailureTrace.classifyError(
                        new CountLimitError(CountLimitError.Kind.MIN_GLOBAL, 1), Collections.emptyMap()));
        assertEquals(StructureFailureTrace.Kind.BLOCK_MISMATCH,
                StructureFailureTrace.classifyError(new PatternError(), Collections.emptyMap()));
    }

    @Test
    void unloadedWorldAndSetWorldStateNullClearSnapshotsSafely() {
        HeadlessServerWorld unloaded = new HeadlessServerWorld();
        BlockWorldState worldState = new BlockWorldState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(4, 5, 6);
        worldState.update(unloaded, pos, null);
        PatternError error = new PatternError();
        worldState.setError(error);
        assertEquals(new BlockPos(4, 5, 6), error.getPos());
        assertNull(error.getSnapshotBlockState());
        assertNull(error.getSnapshotTileEntity());
        error.setWorldState(null);
        assertNull(error.getWorld());
        assertNull(error.getPos());
    }

    @Test
    void nullStreamCandidateGroupsDoNotThrow() {
        StructureElementPreview.CandidateGroup nullStream = StructureElementPreview.CandidateGroup
                .builder(() -> null)
                .itemCandidates(() -> null)
                .build();
        StructureElementPreview preview = StructureElementPreview.builder()
                .common(nullStream)
                .build();
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, null,
                StructureElementPreviewEntry.of(preview, Collections.emptyList()));
        PatternError error = new PatternError();
        ws.setError(error);
        assertTrue(error.getCandidates().isEmpty());
        assertTrue(error.getRepresentatives().isEmpty());
    }
}
