package gregtech.common.items.behaviors;

import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.pipenet.block.IPipeType;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.pipenet.tile.PipeCoverableImplementation;
import gregtech.api.unification.material.Material;
import gregtech.testutil.HeadlessServerWorld;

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
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PipeOperationWalkerTest {

    enum DummyPipeType implements IPipeType<Object> {
        DEFAULT;

        @Override public String getName() { return "default"; }
        @Override public float getThickness() { return 0.5F; }
        @Override public Object modifyProperties(Object baseProperties) { return baseProperties; }
        @Override public boolean isPaintable() { return true; }
    }

    static final class StubPipe extends TileEntity implements IPipeTile<DummyPipeType, Object> {
        final Map<EnumFacing, TileEntity> neighbors = new EnumMap<>(EnumFacing.class);
        int connections;
        int blocked;
        int paintingColor = -1;
        int defaultColor = 0x112233;

        StubPipe(BlockPos pos) { setPos(pos); }
        StubPipe link(EnumFacing side, StubPipe other) { neighbors.put(side, other); return this; }

        @Override public World getPipeWorld() { return getWorld(); }
        @Override public BlockPos getPipePos() { return getPos(); }
        @Override public BlockPipe<DummyPipeType, Object, ?> getPipeBlock() { return null; }
        @Override public void transferDataFrom(IPipeTile<DummyPipeType, Object> src) {}
        @Override public int getPaintingColor() { return paintingColor; }
        @Override public void setPaintingColor(int color) { this.paintingColor = color; }
        @Override public boolean isPainted() { return paintingColor != -1; }
        @Override public int getDefaultPaintingColor() { return defaultColor; }
        @Override public int getConnections() { return connections; }
        @Override public int getNumConnections() { return Integer.bitCount(connections); }
        @Override public boolean isConnected(EnumFacing s) { return (connections & (1 << s.getIndex())) != 0; }
        @Override public void setConnection(EnumFacing s, boolean c, boolean from) {
            connections = c ? (connections | (1 << s.getIndex())) : (connections & ~(1 << s.getIndex()));
        }
        @Override public int getBlockedConnections() { return blocked; }
        @Override public boolean isFaceBlocked(EnumFacing s) { return (blocked & (1 << s.getIndex())) != 0; }
        @Override public void setFaceBlocked(EnumFacing s, boolean b) {
            blocked = b ? (blocked | (1 << s.getIndex())) : (blocked & ~(1 << s.getIndex()));
        }
        @Override public int getVisualConnections() { return connections; }
        @Override public DummyPipeType getPipeType() { return DummyPipeType.DEFAULT; }
        @Override public Object getNodeData() { return null; }
        @Override public PipeCoverableImplementation getCoverableImplementation() { return null; }
        @Override public @Nullable Material getFrameMaterial() { return null; }
        @Override public boolean supportsTicking() { return false; }
        @Override public IPipeTile<DummyPipeType, Object> setSupportsTicking() { return this; }
        @Override public boolean canPlaceCoverOnSide(EnumFacing side) { return false; }
        @Override public <T> T getCapability(Capability<T> cap, EnumFacing side) { return null; }
        @Override public <T> T getCapabilityInternal(Capability<T> cap, EnumFacing side) { return null; }
        @Override public void notifyBlockUpdate() {}
        @Override public void writeCoverCustomData(int id, Consumer<PacketBuffer> writer) {}
        @Override public void markAsDirty() {}
        @Override public boolean isValidTile() { return true; }
        @Override public void scheduleChunkForRenderUpdate() {}
        @Override public void onNeighborChanged(@NotNull EnumFacing facing) {}
        @Override public @Nullable TileEntity getNeighbor(@NotNull EnumFacing facing) {
            return neighbors.get(facing);
        }
    }

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void collectPipeNet_returnsZeroForInvalidArgsOrNonPositiveMaxWalks() {
        StubPipe root = new StubPipe(BlockPos.ORIGIN);
        ITraverseOption noop = new ITraverseOption() {
            @Override public List<EnumFacing> findNext(EnumFacing from, IPipeTile<?, ?> pipe) {
                return new ArrayList<>(Collections.singletonList(EnumFacing.EAST));
            }
            @Override public void operate(EnumFacing from, IPipeTile<?, ?> s, IPipeTile<?, ?> o, boolean r) {
                throw new AssertionError("Should not operate");
            }
        };
        assertEquals(0, PipeOperationWalker.collectPipeNet(null, BlockPos.ORIGIN, root, EnumFacing.EAST, noop, 0));
        assertEquals(0, PipeOperationWalker.collectPipeNet(null, BlockPos.ORIGIN, root, EnumFacing.EAST, noop, -5));
        assertEquals(0, PipeOperationWalker.collectPipeNet(null, BlockPos.ORIGIN, null, EnumFacing.EAST, noop, 5));
        assertEquals(0, PipeOperationWalker.collectPipeNet(null, BlockPos.ORIGIN, root, null, noop, 5));
        assertEquals(0, PipeOperationWalker.collectPipeNet(null, BlockPos.ORIGIN, root, EnumFacing.EAST, null, 5));
    }

    @Test
    void collectPipeNet_walksLinearChainAndRespectsExactMaxWalksCap() {
        StubPipe a = new StubPipe(new BlockPos(0, 0, 0));
        StubPipe b = new StubPipe(new BlockPos(1, 0, 0));
        StubPipe c = new StubPipe(new BlockPos(2, 0, 0));
        a.link(EnumFacing.EAST, b);
        b.link(EnumFacing.EAST, c);
        List<String> ops = new ArrayList<>();
        ITraverseOption option = new ITraverseOption() {
            @Override public List<EnumFacing> findNext(EnumFacing from, IPipeTile<?, ?> pipe) {
                return new ArrayList<>(Collections.singletonList(EnumFacing.EAST));
            }
            @Override public void operate(EnumFacing from, IPipeTile<?, ?> s, IPipeTile<?, ?> o, boolean r) {
                ops.add(s.getPipePos().getX() + "->" + o.getPipePos().getX());
            }
        };
        assertEquals(1, PipeOperationWalker.collectPipeNet(new HeadlessServerWorld(), BlockPos.ORIGIN, a,
                EnumFacing.EAST, option, 1));
        assertEquals(Collections.singletonList("0->1"), ops);
        ops.clear();
        assertEquals(2, PipeOperationWalker.collectPipeNet(new HeadlessServerWorld(), BlockPos.ORIGIN, a,
                EnumFacing.EAST, option, 5));
        assertEquals(2, ops.size());
    }

    @Test
    void collectPipeNet_singleIsolatedPipePerformsZeroSteps() {
        StubPipe root = new StubPipe(BlockPos.ORIGIN);
        ITraverseOption option = new ITraverseOption() {
            @Override public List<EnumFacing> findNext(EnumFacing from, IPipeTile<?, ?> pipe) {
                return new ArrayList<>();
            }
            @Override public void operate(EnumFacing from, IPipeTile<?, ?> s, IPipeTile<?, ?> o, boolean r) {
                throw new AssertionError("No neighbor to operate on");
            }
        };
        assertEquals(0, PipeOperationWalker.collectPipeNet(new HeadlessServerWorld(), BlockPos.ORIGIN, root,
                EnumFacing.EAST, option, 10));
    }

    @Test
    void collectPipeNet_deduplicatesVisitsInDiamondLoop() {
        StubPipe a = new StubPipe(new BlockPos(0, 0, 0));
        StubPipe b = new StubPipe(new BlockPos(1, 0, 0));
        StubPipe c = new StubPipe(new BlockPos(0, 0, 1));
        StubPipe d = new StubPipe(new BlockPos(1, 0, 1));
        a.link(EnumFacing.EAST, b).link(EnumFacing.SOUTH, c);
        b.link(EnumFacing.SOUTH, d);
        c.link(EnumFacing.EAST, d);
        List<BlockPos> targets = new ArrayList<>();
        ITraverseOption option = new ITraverseOption() {
            @Override public List<EnumFacing> findNext(EnumFacing from, IPipeTile<?, ?> pipe) {
                List<EnumFacing> sides = new ArrayList<>();
                if (pipe.getNeighbor(EnumFacing.EAST) != null) sides.add(EnumFacing.EAST);
                if (pipe.getNeighbor(EnumFacing.SOUTH) != null) sides.add(EnumFacing.SOUTH);
                return sides;
            }
            @Override public void operate(EnumFacing from, IPipeTile<?, ?> s, IPipeTile<?, ?> o, boolean r) {
                targets.add(o.getPipePos());
            }
        };
        PipeOperationWalker.collectPipeNet(new HeadlessServerWorld(), BlockPos.ORIGIN, a, EnumFacing.EAST, option, 10);
        assertEquals(3, targets.size());
        assertEquals(1, Collections.frequency(targets, d.getPipePos()));
    }
}
