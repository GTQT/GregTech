package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class BlockWorldStateAndContextTest {

    @Test
    void blockWorldStateRestoresMutablePosOnOffsetExceptionAndHandlesNullBoolean() {
        IBlockAccess access = Mockito.mock(IBlockAccess.class);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(1, 2, 3);
        when(access.getBlockState(new BlockPos(1, 3, 3))).thenThrow(new IllegalStateException("boom"));

        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(access, cursor, new StructureMatchSession());
        assertThrows(IllegalStateException.class, () -> ws.getOffsetState(EnumFacing.UP));
        assertEquals(new BlockPos(1, 2, 3), ws.getPos());
        assertFalse(ws.transaction(() -> (Boolean) null));
        assertFalse(ws.probe(() -> (Boolean) null));

        IBlockState stone = Mockito.mock(IBlockState.class);
        when(access.getBlockState(cursor)).thenReturn(stone);
        assertEquals(stone, ws.getBlockState());
        assertEquals(stone, ws.getCachedBlockState());
    }

    @Test
    void blockWorldStatePreviewEntryOffsetImmutableAndTileEntityCache() {
        IBlockAccess access = Mockito.mock(IBlockAccess.class);
        IBlockState state = Mockito.mock(IBlockState.class);
        TileEntity tile = Mockito.mock(TileEntity.class);
        when(access.getBlockState(new BlockPos(1, 3, 3))).thenReturn(state);
        when(access.getTileEntity(new BlockPos(1, 2, 3))).thenReturn(tile);
        IStructureElement<?> el = Mockito.mock(IStructureElement.class);
        when(el.getPreview()).thenReturn(StructureElementPreview.empty());

        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(access, new BlockPos.MutableBlockPos(1, 2, 3), null);
        assertFalse(ws.hasError());
        ws.restoreError(new PatternStringError("err"));
        assertTrue(ws.hasError());
        assertSame(state, ws.getOffsetState(EnumFacing.UP));
        assertSame(tile, ws.getTileEntity());
        assertSame(tile, ws.getTileEntity());
        ws.element = el;
        StructureElementPreviewEntry entry = ws.getPreviewEntry();
        assertNotNull(entry);
        assertSame(entry, ws.getPreviewEntry());
        ws.updateFromBlockAccess(access, new BlockPos(1, 2, 3), null);
        assertSame(state, ws.getOffsetState(EnumFacing.UP));
        ws.restoreTo(ws.checkpoint());
    }

    @Test
    void blockWorldStateTransactionsAndProbesCommitRollbackAndRethrow() {
        StructureSessionKey<String> key = StructureSessionKey.copying("ws:k", s -> s);
        StructureMatchSession session = new StructureMatchSession();
        session.set(key, "init");
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, session);

        assertFalse(ws.transaction(s -> { s.getSession().set(key, "drop"); return false; }));
        assertEquals("init", session.get(key));
        assertTrue(ws.transaction(s -> { s.getSession().set(key, "keep"); return true; }));
        assertEquals("keep", session.get(key));
        ws.transactionAction(s -> s.getSession().set(key, "act"));
        assertEquals("act", session.get(key));
        assertThrows(IllegalStateException.class, () -> ws.transactionValue(s -> {
            s.getSession().set(key, "err");
            throw new IllegalStateException("fail");
        }, v -> true));
        assertEquals("act", session.get(key));
        assertTrue(ws.probe(s -> { s.getSession().set(key, "probe"); return true; }));
        ws.probeAction(s -> s.getSession().set(key, "probeAct"));
        assertEquals("act", session.get(key));
    }

    @Test
    void evaluationContextProbePreservesErrorAndOperationFlagsMatch() {
        IBlockAccess access = Mockito.mock(IBlockAccess.class);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(access, BlockPos.ORIGIN, new StructureMatchSession());
        PatternError original = new PatternError();
        ws.restoreError(original);

        StructureEvaluationContext<String> ctx = new StructureEvaluationContext<String>()
                .update("ctrl", ws.getSession(), ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        assertEquals("ctrl", ctx.getController());
        assertSame(access, ctx.getBlockAccess());
        assertEquals(StructureEvaluationContext.Operation.MATCH_SNAPSHOT, ctx.getOperation());
        assertTrue(ctx.getOperation().readsWorld() && ctx.getOperation().isMatch());
        assertFalse(ctx.getOperation().emitsHints() || ctx.getOperation().isNonFormationProbe());
        assertTrue(StructureEvaluationContext.Operation.HINT.emitsHints());
        assertTrue(StructureEvaluationContext.Operation.HINT.isNonFormationProbe());
        assertTrue(ctx.isSnapshot() && ctx.collectsFormationState() && !ctx.mutatesWorld());
        assertFalse(ctx.probe(() -> {
            ws.restoreError(new PatternStringError("inner"));
            return null;
        }));
        assertEquals(original, ws.getError());
        assertFalse(ctx.transaction(() -> (Boolean) null));
        assertTrue(StructureEvaluationContext.Operation.DRY_RUN.isDryRun());
        assertFalse(StructureEvaluationContext.Operation.DRY_RUN.mutatesWorld());
        assertTrue(StructureEvaluationContext.Operation.CREATIVE_BUILD.isBuild());
        assertTrue(StructureEvaluationContext.Operation.SURVIVAL_BUILD.isSurvivalBuild());
    }

    @Test
    void evaluationContextGuardsCollectorAndTransactionsRollback() {
        StructureEvaluationContext<Object> uninit = new StructureEvaluationContext<>();
        assertThrows(IllegalStateException.class, uninit::getBlockAccess);

        BlockWorldState ws = new BlockWorldState();
        StructureMatchSession session = new StructureMatchSession();
        StructureSessionKey<String> key = StructureSessionKey.copying("ctx:k", s -> s);
        session.set(key, "base");
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, session);

        uninit.update(null, null, ws, StructureEvaluationContext.Operation.HINT);
        assertTrue(uninit.getCollector().recordCount("ignored"));
        assertNull(uninit.getSession());

        uninit.update(null, session, ws, StructureEvaluationContext.Operation.MATCH_WORLD);
        StructureEvaluationContext.Checkpoint cp = uninit.checkpoint();
        uninit.transactionAction(c -> c.getSession().set(key, "tx"));
        assertEquals("tx", session.get(key));
        assertThrows(IllegalArgumentException.class, () -> uninit.transactionValue(c -> {
            c.getSession().set(key, "boom");
            throw new IllegalArgumentException("bad");
        }, v -> true));
        assertEquals("tx", session.get(key));
        uninit.update(null, null, ws, StructureEvaluationContext.Operation.HINT);
        assertThrows(IllegalStateException.class, () -> uninit.restore(cp));
    }

    @Test
    void blockWorldStateCoversElementPreviewRestoreWithoutSessionAndCachedTile() {
        BlockWorldState bare = new BlockWorldState();
        bare.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, null);
        IStructureElement<?> elem = Mockito.mock(IStructureElement.class);
        when(elem.getPreview()).thenReturn(StructureElementPreview.empty());
        bare.element = elem;
        assertNotNull(bare.getPreviewEntry());
        bare.restoreTo(bare.checkpoint());
        assertNull(bare.getTileEntity());
        assertNull(bare.getTileEntity());
    }
}
