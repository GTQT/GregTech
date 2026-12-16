package gregtech.api.pipenet;

import gregtech.api.pipenet.TestWorldPipeNet.TestPipeNet;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeNetCoreTest {

    private static final int ALL_OPEN = 0x3F;

    @Test
    void chunkTrackingAndDirtyFlagsWorkAcrossBoundariesAndRemoval() {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        BlockPos p0 = new BlockPos(15, 0, 0);
        BlockPos p1 = new BlockPos(14, 0, 0);
        BlockPos p2 = new BlockPos(16, 0, 0);
        worldNet.setDirty(false);
        worldNet.addNode(p0, "a", 0, ALL_OPEN, false);
        TestPipeNet net = worldNet.getNetFromPos(p0);
        int updatesAfterFirst = net.nodeConnUpdates;
        assertTrue(worldNet.isDirty());
        assertEquals(Collections.singleton(new ChunkPos(0, 0)), net.getContainedChunks());

        worldNet.setDirty(false);
        worldNet.addNode(p1, "a", 0, ALL_OPEN, false);
        assertTrue(worldNet.isDirty() && net.nodeConnUpdates > updatesAfterFirst);
        worldNet.addNode(p2, "a", 0, ALL_OPEN, false);
        assertEquals(2, net.getContainedChunks().size());

        worldNet.setDirty(false);
        assertNotNull(net.removeNodeWithoutRebuilding(p1));
        assertTrue(worldNet.isDirty() && net.getContainedChunks().contains(new ChunkPos(0, 0)));
        worldNet.removeNode(p0);
        assertNull(worldNet.chunkIndex().get(new ChunkPos(0, 0)));
        assertNull(net.removeNodeWithoutRebuilding(new BlockPos(99, 0, 99)));
    }

    @Test
    void updateBlockedConnectionsSplitsBridgeButKeepsLoopIntact() {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        BlockPos a = new BlockPos(0, 0, 0), b = new BlockPos(1, 0, 0);
        BlockPos c = new BlockPos(1, 0, 1), d = new BlockPos(0, 0, 1);
        for (BlockPos p : new BlockPos[] { a, b, c, d }) worldNet.addNode(p, "k", 0, ALL_OPEN, false);
        TestPipeNet net = worldNet.getNetFromPos(a);
        int updatesBefore = net.nodeConnUpdates;

        worldNet.updateBlockedConnections(new BlockPos(9, 9, 9), EnumFacing.EAST, true);
        net.updateBlockedConnections(new BlockPos(9, 9, 9), EnumFacing.EAST, true);
        net.updateBlockedConnections(a, EnumFacing.EAST, false);
        assertEquals(updatesBefore, net.nodeConnUpdates);

        worldNet.updateBlockedConnections(a, EnumFacing.WEST, true);
        assertTrue(net.getNodeAt(a).isBlocked(EnumFacing.WEST));
        assertEquals(1, net.pipeConnUpdates);

        worldNet.setDirty(false);
        worldNet.updateBlockedConnections(a, EnumFacing.EAST, true);
        assertTrue(worldNet.isDirty() && net.nodeConnUpdates > updatesBefore);
        assertSame(worldNet.getNetFromPos(a), worldNet.getNetFromPos(b));

        worldNet.updateBlockedConnections(d, EnumFacing.EAST, true);
        assertNotSame(worldNet.getNetFromPos(a), worldNet.getNetFromPos(b));
        assertEquals(2, worldNet.getNetFromPos(a).getAllNodes().size());
        assertEquals(2, worldNet.nets().size());
    }

    @Test
    void blockingSameNetNonConnectingEdgePreservesBlockedState() {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        BlockPos a = new BlockPos(0, 0, 0);
        worldNet.addNode(a, "k", 1, ALL_OPEN, false);
        worldNet.addNode(new BlockPos(0, 0, 1), "k", 0, ALL_OPEN, false);
        worldNet.addNode(new BlockPos(1, 0, 1), "k", 0, ALL_OPEN, false);
        worldNet.addNode(new BlockPos(1, 0, 0), "k", 2, ALL_OPEN, false);
        TestPipeNet net = worldNet.getNetFromPos(a);

        worldNet.updateBlockedConnections(a, EnumFacing.EAST, true);
        assertTrue(net.getNodeAt(a).isBlocked(EnumFacing.EAST));
        assertEquals(1, worldNet.nets().size());

        worldNet.updateBlockedConnections(a, EnumFacing.EAST, false);
        assertFalse(net.getNodeAt(a).isBlocked(EnumFacing.EAST));
        assertEquals(1, worldNet.nets().size());
    }

    @Test
    void unblockingDifferentNetMergesOnlyWhenBothDirectionsCanConnect() {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        BlockPos a = new BlockPos(0, 0, 0);
        BlockPos b = new BlockPos(1, 0, 0);
        worldNet.addNode(a, "a", 1, 0, false);
        worldNet.addNode(b, "b", 1, ALL_OPEN, false);
        TestPipeNet netA = worldNet.getNetFromPos(a);
        TestPipeNet netB = worldNet.getNetFromPos(b);

        worldNet.updateBlockedConnections(a, EnumFacing.EAST, true);
        worldNet.contactFilter = (x, y) -> !"b".equals(x);
        worldNet.updateBlockedConnections(a, EnumFacing.EAST, false);
        assertEquals(2, worldNet.nets().size());

        worldNet.updateBlockedConnections(a, EnumFacing.EAST, true);
        worldNet.contactFilter = (x, y) -> true;
        worldNet.setDirty(false);
        worldNet.updateBlockedConnections(a, EnumFacing.EAST, false);
        assertTrue(worldNet.isDirty());
        assertSame(netA, worldNet.getNetFromPos(b));
        assertFalse(netB.isValid());
        assertTrue(netB.getAllNodes().isEmpty() && netB.getContainedChunks().isEmpty());
    }

    @Test
    void activeStateWorldInitRemovePipeNetAndDeserializeClearOldState() {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        World world = new HeadlessServerWorld();
        BlockPos pos = new BlockPos(2, 3, 4);
        worldNet.addNode(pos, "k", 0, ALL_OPEN, false);
        TestPipeNet net = worldNet.getNetFromPos(pos);
        int updates = net.nodeConnUpdates;

        worldNet.attachWorld(world);
        worldNet.attachWorld(world);
        assertEquals(1, worldNet.worldSetCount);
        assertEquals(updates + 1, net.nodeConnUpdates);
        assertSame(world, net.getWorldData());

        assertFalse(net.markNodeAsActive(BlockPos.ORIGIN, true));
        assertFalse(net.markNodeAsActive(pos, false));
        worldNet.setDirty(false);
        assertTrue(net.markNodeAsActive(pos, true));
        assertTrue(worldNet.isDirty() && net.nodeConnUpdates == updates + 2);

        net.onNeighbourUpdate(pos.east());
        net.onChunkUnload();
        net.deserializeNBT(new NBTTagCompound());
        assertTrue(net.getAllNodes().isEmpty() && net.getContainedChunks().isEmpty());

        worldNet.addNode(new BlockPos(32, 0, 0), "z", 0, ALL_OPEN, false);
        worldNet.removePipeNet(worldNet.getNetFromPos(new BlockPos(32, 0, 0)));
        assertNull(worldNet.chunkIndex().get(new ChunkPos(2, 0)));
    }
}
