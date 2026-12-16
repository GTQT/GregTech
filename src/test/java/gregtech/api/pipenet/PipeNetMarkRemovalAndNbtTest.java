package gregtech.api.pipenet;

import gregtech.api.pipenet.TestWorldPipeNet.TestPipeNet;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.util.Constants.NBT;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeNetMarkRemovalAndNbtTest {

    private static final int ALL_OPEN = 0x3F;

    @Test
    void updateMarkMergesSplitsMarksDirtyAndSkipsIncompatibleNeighbors() {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        BlockPos mid = new BlockPos(0, 0, 0);
        BlockPos down = mid.down();
        BlockPos up = mid.up();
        BlockPos east = mid.east();
        BlockPos west = mid.west();
        worldNet.addNode(mid, "m", 1, ALL_OPEN & ~(1 << EnumFacing.WEST.getIndex()), false);
        worldNet.addNode(down, "d", 1, ALL_OPEN, false);
        worldNet.addNode(up, "u", 2, ALL_OPEN, false);
        worldNet.addNode(east, "e", 1, ALL_OPEN, false);
        worldNet.addNode(west, "w", 2, ALL_OPEN, false);
        worldNet.contactFilter = (a, b) -> !("m".equals(a) && "e".equals(b));

        worldNet.updateMark(new BlockPos(9, 9, 9), 2);
        TestPipeNet midNet = worldNet.getNetFromPos(mid);
        midNet.updateMark(new BlockPos(9, 9, 9), 2);
        int updates = midNet.nodeConnUpdates;
        worldNet.setDirty(false);
        worldNet.updateMark(mid, 2);

        assertTrue(worldNet.isDirty());
        assertTrue(midNet.nodeConnUpdates > updates);
        assertSame(worldNet.getNetFromPos(mid), worldNet.getNetFromPos(up));
        assertNotSame(worldNet.getNetFromPos(mid), worldNet.getNetFromPos(down));
        assertEquals(1, worldNet.getNetFromPos(down).getAllNodes().size());
        assertEquals(3, worldNet.nets().size());
    }

    @Test
    void updateMarkUnitingAfterLazySelfSearchDoesNotOrphanEmptyPipeNet() {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        BlockPos self = new BlockPos(0, 0, 0);
        worldNet.addNode(self, "k", 1, ALL_OPEN, false);
        worldNet.addNode(self.down(), "k", 1, ALL_OPEN, false);
        worldNet.addNode(self.north(), "k", 1, ALL_OPEN, false);
        worldNet.addNode(new BlockPos(1, 0, 0), "k", 0, ALL_OPEN, false);
        worldNet.addNode(new BlockPos(1, -1, 0), "k", 0, ALL_OPEN, false);
        worldNet.addNode(new BlockPos(1, 0, -1), "k", 0, ALL_OPEN, false);
        worldNet.addNode(self.up(), "k", 2, ALL_OPEN, false);

        worldNet.updateMark(self, 2);

        assertEquals(1, worldNet.nets().size());
        TestPipeNet merged = worldNet.getNetFromPos(self);
        assertTrue(merged.isValid());
        assertEquals(7, merged.getAllNodes().size());
        assertSame(merged, worldNet.getNetFromPos(self.up()));
        assertSame(merged, worldNet.getNetFromPos(self.down()));
        assertSame(merged, worldNet.getNetFromPos(self.north()));
    }

    @Test
    void removeNodeHandlesLastNodeLeafLoopBlockedAdjacentAndThreeWaySplit() {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        BlockPos center = new BlockPos(0, 0, 0);
        worldNet.addNode(center, "k", 0, ALL_OPEN, false);
        TestPipeNet single = worldNet.getNetFromPos(center);
        worldNet.setDirty(false);
        worldNet.removeNode(center);
        assertTrue(worldNet.isDirty());
        assertTrue(single.nodeConnUpdates >= 2);
        assertTrue(worldNet.nets().isEmpty());

        worldNet.addNode(center, "k", 0, ALL_OPEN & ~(1 << EnumFacing.UP.getIndex()), false);
        worldNet.addNode(center.east(), "k", 0, ALL_OPEN, false);
        worldNet.addNode(center.east().up(), "k", 0, ALL_OPEN, false);
        worldNet.addNode(center.up(), "k", 0, ALL_OPEN, false);
        worldNet.addNode(center.west(), "k", 0, ALL_OPEN, false);
        worldNet.addNode(center.south(), "k", 0, ALL_OPEN, false);
        worldNet.removeNode(center);

        assertEquals(3, worldNet.nets().size());
        assertSame(worldNet.getNetFromPos(center.east()), worldNet.getNetFromPos(center.up()));
        assertNotSame(worldNet.getNetFromPos(center.west()), worldNet.getNetFromPos(center.south()));
        TestPipeNet chain = worldNet.getNetFromPos(center.east());
        int chainUpdates = chain.nodeConnUpdates;
        worldNet.removeNode(center.up());
        assertEquals(3, worldNet.nets().size());
        assertTrue(chain.nodeConnUpdates > chainUpdates);
    }

    @Test
    void addNodeUnitesAdjacentNetsAndRespectsCanAttachNodeFilter() {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        worldNet.addNode(new BlockPos(0, 0, 0), "a", 0, ALL_OPEN, false);
        worldNet.addNode(new BlockPos(2, 0, 0), "b", 0, ALL_OPEN, false);

        worldNet.attachFilter = data -> !"blocked".equals(data);
        worldNet.addNode(new BlockPos(1, 0, 0), "blocked", 0, ALL_OPEN, false);
        assertEquals(3, worldNet.nets().size());

        worldNet.removeNode(new BlockPos(1, 0, 0));
        worldNet.addNode(new BlockPos(1, 0, 0), "ok", 0, ALL_OPEN, false);
        assertEquals(1, worldNet.nets().size());
        assertEquals(3, worldNet.getNetFromPos(new BlockPos(1, 0, 0)).getAllNodes().size());
    }

    @Test
    void nbtSerializationDeduplicatesPropertiesOmitsZeroOpenAndClearsStaleChunks() {
        TestWorldPipeNet source = new TestWorldPipeNet();
        BlockPos p0 = new BlockPos(0, 0, 0), p1 = new BlockPos(1, 0, 0);
        BlockPos p2 = new BlockPos(2, 0, 0), p4 = new BlockPos(20, 0, 0);
        source.addNode(p0, "cu", 0, ALL_OPEN, false);
        source.addNode(p1, "al", 5, ALL_OPEN, true);
        source.addNode(p2, "fe", 0, ALL_OPEN, false);
        source.addNode(new BlockPos(3, 0, 0), "cu", 0, ALL_OPEN, false);
        source.addNode(p4, "sn", 0, 0, false);

        NBTTagCompound isoTag = source.getNetFromPos(p4).serializeNBT().getCompoundTag("Nodes");
        assertFalse(isoTag.getTagList("NodeIndexes", NBT.TAG_COMPOUND).getCompoundTagAt(0).hasKey("open"));
        NBTTagList props = source.getNetFromPos(p0).serializeNBT().getCompoundTag("Nodes")
                .getTagList("WireProperties", NBT.TAG_COMPOUND);
        assertEquals(3, props.tagCount());
        for (int i = 0; i < props.tagCount(); i++) {
            assertTrue(props.getCompoundTagAt(i).getInteger("index") >= 0);
        }

        TestWorldPipeNet restored = new TestWorldPipeNet();
        restored.addNode(new BlockPos(48, 0, 0), "stale", 0, ALL_OPEN, false);
        restored.readFromNBT(source.writeToNBT(new NBTTagCompound()));

        assertNull(restored.getNetFromPos(new BlockPos(48, 0, 0)));
        assertEquals("cu", restored.getNetFromPos(p0).getNodeAt(p0).data);
        assertEquals("al", restored.getNetFromPos(p1).getNodeAt(p1).data);
        assertEquals("fe", restored.getNetFromPos(p2).getNodeAt(p2).data);
        assertTrue(restored.getNetFromPos(p1).getNodeAt(p1).isActive);
        assertEquals(0, restored.getNetFromPos(p4).getNodeAt(p4).openConnections);
    }

    @Test
    void getDataIdHandlesNullOverworldNonZeroDimensionAndRemoteWorld() {
        assertEquals("gt_net", WorldPipeNet.getDataID("gt_net", null));
        assertEquals("gt_net", WorldPipeNet.getDataID("gt_net", new HeadlessServerWorld()));
        assertEquals("gt_net.-1", WorldPipeNet.getDataID("gt_net", dimWorld(-1, false)));
        assertEquals("gt_net.1", WorldPipeNet.getDataID("gt_net", dimWorld(1, true)));
    }

    private static World dimWorld(int dimId, boolean remote) {
        WorldProvider provider = new WorldProvider() {
            @Override public @NotNull DimensionType getDimensionType() { return DimensionType.OVERWORLD; }
            @Override public int getDimension() { return dimId; }
        };
        return new World(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), provider, new Profiler(), remote) {
            @Override protected @NotNull IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        };
    }
}
