package gregtech.common.pipelike.heat.net;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class HeatNetWalkerTest {

    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private static Capability<IHeatable> prevHeatCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpClass() {
        prevMarker = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        prevHeatCap = GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
        if (GregtechCapabilities.CAPABILITY_HEAT_CONTAINER == null) {
            GregtechCapabilities.CAPABILITY_HEAT_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDownClass() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarker;
        GregtechCapabilities.CAPABILITY_HEAT_CONTAINER = prevHeatCap;
    }

    @Test
    void branchesSubWalkersIsolatingEfficiencyAndBottleneckAndResolvesHandlers() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        BlockPos hub = new BlockPos(4, 64, 4);
        IHeatable northSink = mock(IHeatable.class);
        IHeatable eastSink = mock(IHeatable.class);
        world.putTile(hub, new StubConductor(200, 0.1f, EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.DOWN));
        world.putTile(new BlockPos(4, 64, 3), new StubConductor(80, 0.2f, EnumFacing.SOUTH, EnumFacing.NORTH));
        world.putTile(new BlockPos(5, 64, 4), new StubConductor(300, 0.05f, EnumFacing.WEST, EnumFacing.EAST));
        world.putTile(new BlockPos(4, 64, 2), new HeatCapTile(EnumFacing.SOUTH, northSink));
        world.putTile(new BlockPos(6, 64, 4), new HeatCapTile(EnumFacing.WEST, eastSink));
        world.putTile(new BlockPos(4, 64, 5), new HeatCapTile(EnumFacing.UP, null));

        List<HeatRoutePath> routes = HeatNetWalker.createNetData(world, hub);
        assertNotNull(routes);
        assertEquals(2, routes.size());
        HeatRoutePath northPath = findByFacing(routes, EnumFacing.NORTH);
        HeatRoutePath eastPath = findByFacing(routes, EnumFacing.EAST);

        assertEquals(0.72f, northPath.getEfficiency(), 1e-5f);
        assertEquals(80, northPath.getMinHeatTransfer());
        assertEquals(2, northPath.getDistance());
        assertEquals(2, northPath.getPath().length);
        assertSame(northSink, northPath.getHandler());
        assertEquals(0.855f, eastPath.getEfficiency(), 1e-5f);
        assertEquals(200, eastPath.getMinHeatTransfer());
        assertSame(eastSink, eastPath.getHandler());
    }

    @Test
    void avoidsLoadingUnloadedChunkAcrossBoundaryAndCachesAfterLoad() {
        IHeatable westSink = mock(IHeatable.class);
        QueuedUnloadTestWorld world = buildBorderWorld(westSink);
        BlockPos border = new BlockPos(15, 64, 0);
        HeatNet net = WorldHNet.getWorldHNet(world).createNetInstance();
        assertTrue(net.getNetData(new BlockPos(9, 64, 9)).isEmpty());

        List<HeatRoutePath> partial = net.getNetData(border);
        assertFalse(world.serverChunks.chunkExists(1, 0));
        assertEquals(1, partial.size());
        assertSame(westSink, partial.get(0).getHandler());

        world.putTile(new BlockPos(16, 64, 0), new HeatCapTile(EnumFacing.WEST, mock(IHeatable.class)));
        List<HeatRoutePath> complete = net.getNetData(border);
        assertEquals(2, complete.size());
        assertEquals(1, complete.get(0).getDistance());
        assertEquals(2, complete.get(1).getDistance());
        assertSame(complete, net.getNetData(border));

        net.onNeighbourUpdate(border);
        List<HeatRoutePath> afterNeighbour = net.getNetData(border);
        assertNotSame(complete, afterNeighbour);
        net.onPipeConnectionsUpdate();
        List<HeatRoutePath> afterConn = net.getNetData(border);
        assertNotSame(afterNeighbour, afterConn);
        net.onChunkUnload();
        assertNotSame(afterConn, net.getNetData(border));
    }

    private static QueuedUnloadTestWorld buildBorderWorld(IHeatable westSink) {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        world.putTile(new BlockPos(15, 64, 0), new StubConductor(100, 0.1f, EnumFacing.WEST, EnumFacing.EAST));
        world.putTile(new BlockPos(14, 64, 0), new StubConductor(100, 0.1f, EnumFacing.EAST, EnumFacing.WEST));
        world.putTile(new BlockPos(13, 64, 0), new HeatCapTile(EnumFacing.EAST, westSink));
        return world;
    }

    @Test
    void guardsInvalidSourcePipeEndpointMismatchAndWalkLimitFailure() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        BlockPos p0 = new BlockPos(0, 64, 0);
        BlockPos p1 = new BlockPos(1, 64, 0);
        assertNull(HeatNetWalker.createNetData(null, p0));
        assertNull(HeatNetWalker.createNetData(world, p0));
        world.putTile(p0, new HeatCapTile(EnumFacing.WEST, mock(IHeatable.class)));
        assertNull(HeatNetWalker.createNetData(world, p0));

        StubConductor c0 = new StubConductor(100, 0.05f, EnumFacing.EAST);
        StubConductor c1 = new StubConductor(100, 0.05f, EnumFacing.WEST);
        world.putTile(p0, c0);
        world.putTile(p1, c1);

        HeatNetWalker limited = new HeatNetWalker(world, p0, 1, new ArrayList<>());
        limited.traversePipeNet(1);
        assertTrue(limited.isFailed());

        HeatNetWalker direct = new HeatNetWalker(world, p0, 1, new ArrayList<>());
        direct.checkPipe(c0, p0);
        direct.checkNeighbour(c0, p0, EnumFacing.EAST, c1);
        assertTrue(direct.routes.isEmpty());
        assertThrows(IllegalStateException.class, () -> direct.checkNeighbour(c1, p1, EnumFacing.EAST, null));
    }

    private static HeatRoutePath findByFacing(List<HeatRoutePath> routes, EnumFacing facing) {
        return routes.stream().filter(p -> p.getTargetFacing() == facing).findFirst().orElseThrow(AssertionError::new);
    }

    private static final class StubConductor extends TileEntityHeatConductor {

        private final HeatConductorProperties props;
        private final int mask;

        private StubConductor(int transfer, float loss, EnumFacing... sides) {
            this.props = new HeatConductorProperties(1500, transfer, loss);
            int bits = 0;
            for (EnumFacing side : sides) bits |= 1 << side.getIndex();
            this.mask = bits;
        }

        @Override public HeatConductorProperties getNodeData() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return (mask & (1 << side.getIndex())) != 0; }
    }

    private static final class HeatCapTile extends TileEntity {

        private final EnumFacing side;
        private final IHeatable heatable;

        private HeatCapTile(EnumFacing side, IHeatable heatable) {
            this.side = side;
            this.heatable = heatable;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> cap, EnumFacing facing) {
            return cap == GregtechCapabilities.CAPABILITY_HEAT_CONTAINER && facing == side ? (T) heatable : null;
        }
    }
}
