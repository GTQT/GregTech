package gregtech.api.pipenet;

import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.pipenet.block.IPipeType;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.pipenet.tile.PipeCoverableImplementation;
import gregtech.api.unification.material.Material;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeNetWalkerLoopAndUnloadTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void equalLengthSquareLoopChecksSharedOutputTwiceWithoutDoubleQueueingTail() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        TestPipe s = pipe(EnumFacing.EAST, EnumFacing.SOUTH);
        TestPipe a = pipe(EnumFacing.WEST, EnumFacing.SOUTH);
        TestPipe b = pipe(EnumFacing.NORTH, EnumFacing.EAST);
        TestPipe o = pipe(EnumFacing.NORTH, EnumFacing.WEST, EnumFacing.EAST, EnumFacing.SOUTH);
        TestPipe tail = pipe(EnumFacing.NORTH);
        TileEntity endpoint = new TileEntity() {};
        world.putTile(new BlockPos(0, 0, 0), s, true);
        world.putTile(new BlockPos(1, 0, 0), a, true);
        world.putTile(new BlockPos(0, 0, 1), b, true);
        world.putTile(new BlockPos(1, 0, 1), o, true);
        world.putTile(new BlockPos(1, 0, 2), tail, true);
        world.putTile(new BlockPos(2, 0, 1), endpoint, true);

        LoopRecordingWalker walker = new LoopRecordingWalker(world, new BlockPos(0, 0, 0), 0, new ArrayList<>(),
                new ArrayList<>(), false);
        walker.traversePipeNet();

        assertEquals(2, walker.outputVisits.size());
        assertTrue(walker.outputVisits.contains(true));
        assertTrue(walker.outputVisits.contains(false));
        assertEquals(1, walker.tailChecks.size());
    }

    @Test
    void defaultWalkerFailsOnUnloadedNeighbor() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        TestPipe s = pipe(EnumFacing.EAST);
        world.putTile(new BlockPos(15, 0, 0), s, true);

        LoopRecordingWalker walker = new LoopRecordingWalker(world, new BlockPos(15, 0, 0), 0, new ArrayList<>(),
                new ArrayList<>(), false);
        walker.traversePipeNet();

        assertTrue(walker.hasUnloadedNeighbor());
        assertTrue(walker.isFailed());
    }

    private static TestPipe pipe(EnumFacing... sides) {
        int mask = 0;
        for (EnumFacing side : sides) {
            mask |= 1 << side.getIndex();
        }
        return new TestPipe(mask);
    }

    private enum DummyPipeType implements IPipeType<Object> {
        DEFAULT;

        @Override public String getName() { return "default"; }
        @Override public float getThickness() { return 0.5F; }
        @Override public Object modifyProperties(Object baseProperties) { return baseProperties; }
        @Override public boolean isPaintable() { return false; }
    }

    private static final class TestPipe extends TileEntity implements IPipeTile<DummyPipeType, Object> {

        private final int mask;

        private TestPipe(int mask) {
            this.mask = mask;
        }

        @Override public World getPipeWorld() { return getWorld(); }
        @Override public BlockPos getPipePos() { return getPos(); }
        @Override public BlockPipe<DummyPipeType, Object, ?> getPipeBlock() { return null; }
        @Override public void transferDataFrom(IPipeTile<DummyPipeType, Object> sourceTile) {}
        @Override public int getPaintingColor() { return -1; }
        @Override public void setPaintingColor(int paintingColor) {}
        @Override public boolean isPainted() { return false; }
        @Override public int getDefaultPaintingColor() { return 0xFFFFFF; }
        @Override public int getConnections() { return mask; }
        @Override public int getNumConnections() { return Integer.bitCount(mask); }
        @Override public boolean isConnected(EnumFacing side) { return (mask & (1 << side.getIndex())) != 0; }
        @Override public void setConnection(EnumFacing side, boolean connected, boolean fromNeighbor) {}
        @Override public int getBlockedConnections() { return 0; }
        @Override public boolean isFaceBlocked(EnumFacing side) { return false; }
        @Override public void setFaceBlocked(EnumFacing side, boolean blocked) {}
        @Override public int getVisualConnections() { return mask; }
        @Override public DummyPipeType getPipeType() { return DummyPipeType.DEFAULT; }
        @Override public Object getNodeData() { return null; }
        @Override public PipeCoverableImplementation getCoverableImplementation() { return null; }
        @Override public @Nullable Material getFrameMaterial() { return null; }
        @Override public boolean supportsTicking() { return false; }
        @Override public IPipeTile<DummyPipeType, Object> setSupportsTicking() { return this; }
        @Override public boolean canPlaceCoverOnSide(EnumFacing side) { return false; }
        @Override public <T> T getCapability(Capability<T> capability, EnumFacing side) { return null; }
        @Override public <T> T getCapabilityInternal(Capability<T> capability, EnumFacing side) { return null; }
        @Override public void notifyBlockUpdate() {}
        @Override public void writeCoverCustomData(int id, Consumer<PacketBuffer> writer) {}
        @Override public void markAsDirty() {}
        @Override public boolean isValidTile() { return !isInvalid(); }
        @Override public void scheduleChunkForRenderUpdate() {}
        @Override public void onNeighborChanged(@NotNull EnumFacing facing) {}
        @Override public @Nullable TileEntity getNeighbor(@NotNull EnumFacing facing) {
            return getWorld().getTileEntity(getPos().offset(facing));
        }
    }

    private static final class LoopRecordingWalker extends PipeNetWalker<TestPipe> {

        private final List<Boolean> outputVisits;
        private final List<BlockPos> tailChecks;
        private boolean viaA;

        private LoopRecordingWalker(World world, BlockPos pos, int walked, List<Boolean> outputVisits,
                                    List<BlockPos> tailChecks, boolean viaA) {
            super(world, pos, walked);
            this.outputVisits = outputVisits;
            this.tailChecks = tailChecks;
            this.viaA = viaA;
        }

        @Override
        protected PipeNetWalker<TestPipe> createSubWalker(World world, EnumFacing facing, BlockPos nextPos, int walked) {
            boolean branchViaA = viaA || facing == EnumFacing.EAST && getCurrentPos().equals(new BlockPos(0, 0, 0));
            return new LoopRecordingWalker(world, nextPos, walked, outputVisits, tailChecks, branchViaA);
        }

        @Override
        protected void checkPipe(TestPipe pipeTile, BlockPos pos) {
            if (pos.equals(new BlockPos(1, 0, 2))) {
                tailChecks.add(pos.toImmutable());
            }
        }

        @Override
        protected void checkNeighbour(TestPipe pipeTile, BlockPos pos, EnumFacing face, @Nullable TileEntity neighbour) {
            if (pos.equals(new BlockPos(1, 0, 1)) && face == EnumFacing.EAST && neighbour != null) {
                outputVisits.add(viaA);
            }
        }

        @Override
        protected Class<TestPipe> getBasePipeClass() {
            return TestPipe.class;
        }
    }
}
