package gregtech.api.pipenet;

import gregtech.api.pipenet.block.IPipeType;
import gregtech.api.pipenet.tile.TileEntityPipeBase;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeNetWalkerEdgeCasesTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void invalidStartConditionsAndSecondWalkFailAsExpected() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        RecordingWalker unloaded = new RecordingWalker(world, new BlockPos(0, 0, 0), 0);
        unloaded.traversePipeNet();
        assertTrue(unloaded.isFailed());
        assertThrows(IllegalStateException.class, unloaded::traversePipeNet);

        world.putTile(new BlockPos(1, 0, 0), new TileEntity() {}, true);
        RecordingWalker nonPipe = new RecordingWalker(world, new BlockPos(1, 0, 0), 0);
        nonPipe.traversePipeNet();
        assertTrue(nonPipe.isFailed());

        world.putTile(new BlockPos(2, 0, 0), new OtherPipe(), true);
        RecordingWalker wrongType = new RecordingWalker(world, new BlockPos(2, 0, 0), 0);
        wrongType.traversePipeNet();
        assertTrue(wrongType.isFailed());
    }

    @Test
    void blockedFacesInvalidPipesAndUnloadedToleranceAreRespected() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        int eastBit = 1 << EnumFacing.EAST.getIndex();
        int westBit = 1 << EnumFacing.WEST.getIndex();
        int northBit = 1 << EnumFacing.NORTH.getIndex();
        int southBit = 1 << EnumFacing.SOUTH.getIndex();
        world.putTile(new BlockPos(15, 0, 0), new StubPipe(eastBit | westBit | northBit | southBit, westBit), true);
        world.putTile(new BlockPos(14, 0, 0), new StubPipe(eastBit, 0), true);
        world.putTile(new BlockPos(15, 0, -1), new StubPipe(southBit, southBit), true);
        world.putTile(new BlockPos(15, 0, 1), new StubPipe(northBit, 0), true);

        RecordingWalker walker = new RecordingWalker(world, new BlockPos(15, 0, 0), 0);
        walker.failOnUnloaded = false;
        walker.rejectPos = new BlockPos(15, 0, 1);
        walker.traversePipeNet();

        assertTrue(walker.hasUnloadedNeighbor());
        assertFalse(walker.isFailed());
        assertEquals(1, walker.visited.size());
        assertEquals(1, walker.neighbourFaces.size());
        assertEquals(EnumFacing.SOUTH, walker.neighbourFaces.get(0));
    }

    @Test
    void singleChainChecksStopDistanceAndMaxWalks() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        int e = 1 << EnumFacing.EAST.getIndex(), w = 1 << EnumFacing.WEST.getIndex();
        world.putTile(new BlockPos(0, 0, 0), new StubPipe(e, 0), true);
        world.putTile(new BlockPos(1, 0, 0), new StubPipe(w | e, 0), true);
        world.putTile(new BlockPos(2, 0, 0), new StubPipe(w, 0), true);

        RecordingWalker stopSingle = new RecordingWalker(world, new BlockPos(0, 0, 0), 0);
        stopSingle.stopAt = new BlockPos(0, 0, 0);
        stopSingle.traversePipeNet();
        assertFalse(stopSingle.isRunning() || stopSingle.hasUnloadedNeighbor());
        assertEquals(1, stopSingle.visited.size());

        RecordingWalker fullChain = new RecordingWalker(world, new BlockPos(0, 0, 0), 0);
        fullChain.traversePipeNet(3);
        assertFalse(fullChain.isFailed());
        assertEquals(3, fullChain.visited.size());
        assertEquals(2, fullChain.maxWalkedBlocks);

        RecordingWalker maxWalk = new RecordingWalker(world, new BlockPos(0, 0, 0), 0);
        maxWalk.traversePipeNet(1);
        assertTrue(maxWalk.isFailed());
    }

    @Test
    void multiBranchWalkTracksSubWalkersAndSupportsEarlyStop() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        int e = 1 << EnumFacing.EAST.getIndex(), w = 1 << EnumFacing.WEST.getIndex();
        int s = 1 << EnumFacing.SOUTH.getIndex(), n = 1 << EnumFacing.NORTH.getIndex();
        world.putTile(new BlockPos(0, 1, 0), new StubPipe(e | s, 0), true);
        world.putTile(new BlockPos(1, 1, 0), new StubPipe(w, 0), true);
        world.putTile(new BlockPos(0, 1, 1), new StubPipe(n, 0), true);

        RecordingWalker branchWalker = new RecordingWalker(world, new BlockPos(0, 1, 0), 0);
        branchWalker.stopAt = new BlockPos(1, 1, 0);
        branchWalker.traversePipeNet();
        assertSame(world, branchWalker.getWorld());
        assertTrue(branchWalker.isRoot() && branchWalker.sawNonRootSubWalker);
        assertTrue(branchWalker.removedSubWalkers >= 1);
        assertEquals(1, branchWalker.maxWalkedBlocks);
    }

    private enum DummyType implements IPipeType<Object> {
        DEFAULT;
        @Override public String getName() { return "default"; }
        @Override public float getThickness() { return 0.5F; }
        @Override public Object modifyProperties(Object base) { return base; }
        @Override public boolean isPaintable() { return false; }
    }

    private static class StubPipe extends TileEntityPipeBase<DummyType, Object> {
        private final int conn, blocked;
        StubPipe(int conn, int blocked) { this.conn = conn; this.blocked = blocked; }
        @Override public Class<DummyType> getPipeTypeClass() { return DummyType.class; }
        @Override public boolean isConnected(EnumFacing side) { return (conn & (1 << side.getIndex())) != 0; }
        @Override public boolean isFaceBlocked(EnumFacing side) { return (blocked & (1 << side.getIndex())) != 0; }
        @Override public @Nullable TileEntity getNeighbor(@NotNull EnumFacing f) {
            return getWorld().getTileEntity(getPos().offset(f));
        }
    }

    private static final class OtherPipe extends TileEntityPipeBase<DummyType, Object> {
        @Override public Class<DummyType> getPipeTypeClass() { return DummyType.class; }
    }

    private static final class RecordingWalker extends PipeNetWalker<StubPipe> {
        final List<BlockPos> visited;
        final List<EnumFacing> neighbourFaces;
        boolean failOnUnloaded = true;
        BlockPos rejectPos;
        BlockPos stopAt;
        int removedSubWalkers;
        boolean sawNonRootSubWalker;
        int maxWalkedBlocks;

        RecordingWalker(World world, BlockPos pos, int walked) {
            this(world, pos, walked, new ArrayList<>(), new ArrayList<>());
        }

        private RecordingWalker(World world, BlockPos pos, int walked, List<BlockPos> visited, List<EnumFacing> faces) {
            super(world, pos, walked);
            this.visited = visited;
            this.neighbourFaces = faces;
        }

        @Override
        protected PipeNetWalker<StubPipe> createSubWalker(World world, EnumFacing side, BlockPos nextPos, int walked) {
            RecordingWalker sub = new RecordingWalker(world, nextPos, walked, visited, neighbourFaces);
            sub.failOnUnloaded = failOnUnloaded;
            sub.rejectPos = rejectPos;
            sub.stopAt = stopAt;
            return sub;
        }

        @Override
        protected void checkPipe(StubPipe pipeTile, BlockPos pos) {
            visited.add(pos.toImmutable());
            RecordingWalker rootWalker = (RecordingWalker) root;
            if (!isRoot()) rootWalker.sawNonRootSubWalker = true;
            rootWalker.maxWalkedBlocks = Math.max(rootWalker.maxWalkedBlocks, getWalkedBlocks());
            if (pos.equals(stopAt)) stop();
        }

        @Override
        protected void checkNeighbour(StubPipe pipeTile, BlockPos pos, EnumFacing face, @Nullable TileEntity tile) {
            neighbourFaces.add(face);
        }

        @Override
        protected boolean isValidPipe(StubPipe cur, StubPipe next, BlockPos pos, EnumFacing face) {
            return !pos.offset(face).equals(rejectPos) && super.isValidPipe(cur, next, pos, face);
        }

        @Override protected boolean failOnUnloadedNeighbor() { return failOnUnloaded; }
        @Override protected void onRemoveSubWalker(PipeNetWalker<StubPipe> sub) { removedSubWalkers++; }
        @Override protected Class<StubPipe> getBasePipeClass() { return StubPipe.class; }
    }
}
