package gregtech.api.pipenet.tickable;

import gregtech.api.pipenet.PipeNet;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TickableWorldPipeNetTest {

    private static final int ALL_OPEN = 0x3F;

    @Test
    void updateTicksOnlyOnRateBoundaryAndRespectsChunkLoadUnloadLifecycle() {
        TestTickableWorldNet worldNet = new TestTickableWorldNet(5);
        ChunkPos c0 = new ChunkPos(0, 0), c1 = new ChunkPos(1, 0);
        worldNet.loaded.add(c0);
        worldNet.addNode(new BlockPos(15, 0, 0), "a", 0, ALL_OPEN, false);
        worldNet.addNode(new BlockPos(16, 0, 0), "a", 0, ALL_OPEN, false);
        TickingPipeNet net = worldNet.getNetFromPos(new BlockPos(15, 0, 0));

        worldNet.tickTime = 1L;
        worldNet.update();
        assertEquals(0, net.ticks);
        worldNet.tickTime = 5L;
        worldNet.update();
        assertEquals(1, net.ticks);
        worldNet.onChunkUnloaded(c1);
        worldNet.loaded.add(c1);
        worldNet.onChunkLoaded(c1);
        worldNet.onChunkLoaded(c1);
        worldNet.onChunkLoaded(new ChunkPos(9, 9));
        worldNet.onChunkUnloaded(new ChunkPos(9, 9));
        worldNet.onChunkUnloaded(c0);
        worldNet.update();
        assertEquals(2, net.ticks);
        worldNet.onChunkUnloaded(c1);
        worldNet.update();
        worldNet.onChunkLoaded(c1);
        worldNet.update();
        assertEquals(3, net.ticks);
    }

    @Test
    void unloadThenReloadBeforeUpdateAndMergeRemovalPreserveTickingState() {
        TestTickableWorldNet worldNet = new TestTickableWorldNet(1);
        ChunkPos c0 = new ChunkPos(0, 0);
        worldNet.loaded.add(c0);
        worldNet.addNode(new BlockPos(0, 0, 0), "a", 0, ALL_OPEN, false);
        worldNet.addNode(new BlockPos(2, 0, 0), "b", 0, ALL_OPEN, false);
        TickingPipeNet netA = worldNet.getNetFromPos(new BlockPos(0, 0, 0));
        TickingPipeNet netB = worldNet.getNetFromPos(new BlockPos(2, 0, 0));

        worldNet.onChunkUnloaded(c0);
        worldNet.onChunkLoaded(c0);
        worldNet.update();
        assertEquals(1, netA.ticks);
        assertEquals(1, netB.ticks);

        worldNet.addNode(new BlockPos(1, 0, 0), "c", 0, ALL_OPEN, false);
        assertFalse(netB.isValid());
        worldNet.update();
        assertEquals(2, netA.ticks);
        assertEquals(1, netB.ticks);
    }

    @Test
    void removingPipeNetDuringUpdateDefersRemovalWithoutConcurrentModification() {
        TestTickableWorldNet worldNet = new TestTickableWorldNet(1);
        worldNet.loaded.add(new ChunkPos(0, 0));
        BlockPos posA = new BlockPos(0, 0, 0);
        BlockPos posB = new BlockPos(4, 0, 0);
        worldNet.addNode(posA, "a", 0, ALL_OPEN, false);
        worldNet.addNode(posB, "b", 0, ALL_OPEN, false);
        TickingPipeNet netA = worldNet.getNetFromPos(posA);
        TickingPipeNet netB = worldNet.getNetFromPos(posB);
        netA.onTick = () -> worldNet.removeNode(posA);

        worldNet.update();
        assertEquals(1, netA.ticks);
        assertEquals(1, netB.ticks);
        worldNet.update();
        assertEquals(1, netA.ticks);
        assertEquals(2, netB.ticks);
        assertNull(worldNet.getNetFromPos(posA));
    }

    @Test
    void crossChunkEditsAndOnWorldSetTrackLoadedAndUnloadedNets() {
        TestTickableWorldNet worldNet = new TestTickableWorldNet(1);
        BlockPos p0 = new BlockPos(15, 0, 0), p1 = new BlockPos(16, 0, 0), far = new BlockPos(64, 0, 0);
        worldNet.addNode(p0, "a", 0, ALL_OPEN, false);
        worldNet.addNode(far, "u", 0, ALL_OPEN, false);
        TickingPipeNet net = worldNet.getNetFromPos(p0), farNet = worldNet.getNetFromPos(far);

        worldNet.attachWorld(new HeadlessServerWorld());
        worldNet.update();
        assertEquals(0, net.ticks + farNet.ticks);

        worldNet.loaded.add(new ChunkPos(1, 0));
        worldNet.addNode(p1, "a", 0, ALL_OPEN, false);
        worldNet.update();
        worldNet.removeNode(p1);
        worldNet.update();
        assertEquals(1, net.ticks);
        assertNull(worldNet.getNetFromPos(p1));

        worldNet.loaded.add(new ChunkPos(0, 0));
        int updates = net.nodeConnUpdates;
        worldNet.attachWorld(new HeadlessServerWorld());
        worldNet.update();
        assertTrue(net.nodeConnUpdates > updates);
        assertEquals(2, net.ticks);
        assertEquals(0, farNet.ticks);
        worldNet.onChunkUnloaded(new ChunkPos(0, 0));
        worldNet.update();
        assertEquals(2, net.ticks);
    }

    @Test
    void chunkOverloadsAndDefaultClockWorkWithHeadlessWorld() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        DefaultClockWorldNet worldNet = new DefaultClockWorldNet(5);
        assertFalse(worldNet.isChunkLoaded(new ChunkPos(0, 0)));
        worldNet.attachWorld(world);
        assertFalse(worldNet.isChunkLoaded(new ChunkPos(0, 0)));

        worldNet.addNode(new BlockPos(1, 0, 1), "a", 0, ALL_OPEN, false);
        TickingPipeNet net = worldNet.getNetFromPos(new BlockPos(1, 0, 1));
        Chunk chunk = new Chunk(world, 0, 0);
        worldNet.onChunkLoaded(chunk);

        world.setTotalWorldTime(1L);
        worldNet.update();
        assertEquals(0, net.ticks);
        world.setTotalWorldTime(10L);
        worldNet.update();
        assertEquals(1, net.ticks);

        worldNet.onChunkUnloaded(chunk);
        worldNet.update();
        assertEquals(1, net.ticks);
    }

    private static class DefaultClockWorldNet extends TickableWorldPipeNet<String, TickingPipeNet> {
        private final int rate;

        DefaultClockWorldNet(int rate) { super("default_tick_net"); this.rate = rate; }
        void attachWorld(World world) { setWorldAndInit(world); }
        @Override protected int getUpdateRate() { return rate; }
        @Override protected TickingPipeNet createNetInstance() { return new TickingPipeNet(this); }
    }

    private static final class TestTickableWorldNet extends DefaultClockWorldNet {
        final Set<ChunkPos> loaded = new HashSet<>();
        long tickTime;

        TestTickableWorldNet(int rate) { super(rate); }
        @Override protected boolean isChunkLoaded(ChunkPos chunkPos) { return loaded.contains(chunkPos); }
        @Override protected long getCurrentWorldTime() { return tickTime; }
    }

    private static final class TickingPipeNet extends PipeNet<String> implements ITickable {
        int ticks, nodeConnUpdates;
        Runnable onTick;

        TickingPipeNet(TickableWorldPipeNet<String, TickingPipeNet> owner) { super(owner); }
        @Override public void update() { ticks++; if (onTick != null) onTick.run(); }
        @Override protected void onNodeConnectionsUpdate() { super.onNodeConnectionsUpdate(); nodeConnUpdates++; }
        @Override protected void writeNodeData(String d, NBTTagCompound tag) { tag.setString("v", d); }
        @Override protected String readNodeData(NBTTagCompound tag) { return tag.getString("v"); }
    }
}
