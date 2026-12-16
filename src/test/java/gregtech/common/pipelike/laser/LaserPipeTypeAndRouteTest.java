package gregtech.common.pipelike.laser;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.ILaserContainer;
import gregtech.api.pipenet.Node;
import gregtech.common.pipelike.laser.net.LaserPipeNet;
import gregtech.common.pipelike.laser.net.LaserRoutePath;
import gregtech.common.pipelike.laser.net.WorldLaserPipeNet;
import gregtech.common.pipelike.laser.tile.TileEntityLaserPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LaserPipeTypeAndRouteTest {

    private static Capability<ILaserContainer> previousLaserCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        previousLaserCap = GregtechTileCapabilities.CAPABILITY_LASER;
        if (GregtechTileCapabilities.CAPABILITY_LASER == null) {
            Capability<ILaserContainer> cap = Mockito.mock(Capability.class);
            Mockito.when(cap.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
            GregtechTileCapabilities.CAPABILITY_LASER = cap;
        }
    }

    @AfterAll
    static void tearDownCap() {
        GregtechTileCapabilities.CAPABILITY_LASER = previousLaserCap;
    }

    @Test
    void pipeTypePropertiesAndRoutePathExposeExpectedValuesAndHandler() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos pos = new BlockPos(4, 64, 4);
        TileEntityLaserPipe pipe = new TileEntityLaserPipe();
        world.putTile(pos, pipe, true);
        ILaserContainer laser = Mockito.mock(ILaserContainer.class);
        world.putTile(pos.east(), new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, laser), true);
        world.putTile(pos.west(), new TileEntity() {}, true);

        LaserRoutePath found = new LaserRoutePath(pipe, EnumFacing.EAST, 5);
        LaserRoutePath missing = new LaserRoutePath(pipe, EnumFacing.WEST, 2);

        assertEquals("normal", LaserPipeType.NORMAL.getName());
        assertEquals(0.375f, LaserPipeType.NORMAL.getThickness(), 1e-6f);
        assertSame(LaserPipeProperties.INSTANCE, LaserPipeType.NORMAL.modifyProperties(LaserPipeProperties.INSTANCE));
        assertTrue(LaserPipeType.NORMAL.isPaintable());
        assertSame(pipe, found.getTargetPipe());
        assertEquals(EnumFacing.EAST, found.getFaceToHandler());
        assertEquals(EnumFacing.EAST, found.getTargetFacing());
        assertEquals(5, found.getDistance());
        assertSame(laser, found.getHandler());
        assertNull(missing.getHandler());
    }

    @Test
    void laserPipeNetCachesRoutesAndDeadEndsAndClearsOnUpdates() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        ProbeLaserPipeNet net = new ProbeLaserPipeNet(WorldLaserPipeNet.getWorldPipeNet(world));
        BlockPos p0 = new BlockPos(4, 64, 4);
        world.putTile(p0, new ConnectedLaserPipe(EnumFacing.WEST, EnumFacing.EAST), true);
        world.putTile(p0.east(), new LongDistanceTestWorld.CapTile<>(
                GregtechTileCapabilities.CAPABILITY_LASER, Mockito.mock(ILaserContainer.class)), true);

        LaserRoutePath hit = net.getNetData(p0, EnumFacing.WEST);
        assertNotNull(hit);
        assertSame(hit, net.getNetData(p0, EnumFacing.WEST));
        assertNull(net.getNetData(p0, EnumFacing.EAST));
        assertNull(net.getNetData(p0, EnumFacing.EAST));
        net.onNeighbourUpdate(p0);
        LaserRoutePath afterNeighbour = net.getNetData(p0, EnumFacing.WEST);
        assertNotSame(hit, afterNeighbour);
        net.onPipeConnectionsUpdate();
        LaserRoutePath afterConn = net.getNetData(p0, EnumFacing.WEST);
        assertNotSame(afterNeighbour, afterConn);
        net.onChunkUnload();
        assertNotSame(afterConn, net.getNetData(p0, EnumFacing.WEST));
    }

    @Test
    void transferNodeDataClearsBothNetsAndWorldNetReusesSavedData() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WorldLaserPipeNet worldNet = WorldLaserPipeNet.getWorldPipeNet(world);
        ProbeLaserPipeNet parent = new ProbeLaserPipeNet(worldNet);
        ProbeLaserPipeNet child = new ProbeLaserPipeNet(worldNet);
        BlockPos p0 = new BlockPos(4, 64, 4);
        world.putTile(p0, new ConnectedLaserPipe(EnumFacing.WEST, EnumFacing.EAST), true);
        world.putTile(p0.east(), new LongDistanceTestWorld.CapTile<>(
                GregtechTileCapabilities.CAPABILITY_LASER, Mockito.mock(ILaserContainer.class)), true);

        LaserRoutePath parentBefore = parent.getNetData(p0, EnumFacing.WEST);
        LaserRoutePath childBefore = child.getNetData(p0, EnumFacing.WEST);
        child.transfer(Collections.singletonMap(p0,
                new Node<>(LaserPipeProperties.INSTANCE, 0, Node.DEFAULT_MARK, false)), parent);

        assertTrue(child.containsNode(p0));
        assertSame(worldNet, WorldLaserPipeNet.getWorldPipeNet(world));
        worldNet.addNode(p0.up(), LaserPipeProperties.INSTANCE, Node.DEFAULT_MARK, 0, false);
        assertNotNull(worldNet.getNetFromPos(p0.up()));
        assertNotSame(childBefore, child.getNetData(p0, EnumFacing.WEST));
        assertNotSame(parentBefore, parent.getNetData(p0, EnumFacing.WEST));
    }

    @Test
    void laserPipeNetSkipsCachingFailedWalkAndRoundTripsNbtInstance() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WorldLaserPipeNet worldNet = WorldLaserPipeNet.getWorldPipeNet(world);
        ProbeLaserPipeNet net = new ProbeLaserPipeNet(worldNet);
        BlockPos p0 = new BlockPos(4, 64, 4);

        assertNull(net.getNetData(p0, EnumFacing.WEST));

        ILaserContainer laser = Mockito.mock(ILaserContainer.class);
        world.putTile(p0, new ConnectedLaserPipe(EnumFacing.WEST, EnumFacing.EAST), true);
        world.putTile(p0.east(), new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, laser), true);
        assertNotNull(net.getNetData(p0, EnumFacing.WEST));

        NBTTagCompound tag = new NBTTagCompound();
        net.write(LaserPipeProperties.INSTANCE, tag);
        assertSame(LaserPipeProperties.INSTANCE, net.read(tag));
    }

    private static final class ProbeLaserPipeNet extends LaserPipeNet {

        ProbeLaserPipeNet(WorldLaserPipeNet worldNet) { super(worldNet); }
        void write(LaserPipeProperties data, NBTTagCompound tag) { writeNodeData(data, tag); }
        LaserPipeProperties read(NBTTagCompound tag) { return readNodeData(tag); }
        void transfer(java.util.Map<BlockPos, Node<LaserPipeProperties>> nodes, LaserPipeNet parent) {
            transferNodeData(nodes, parent);
        }
    }

    private static final class ConnectedLaserPipe extends TileEntityLaserPipe {

        private final int mask;

        ConnectedLaserPipe(EnumFacing... sides) {
            int bits = 0;
            for (EnumFacing side : sides) bits |= 1 << side.getIndex();
            this.mask = bits;
        }

        @Override public boolean isConnected(EnumFacing side) { return (mask & (1 << side.getIndex())) != 0; }
    }
}
