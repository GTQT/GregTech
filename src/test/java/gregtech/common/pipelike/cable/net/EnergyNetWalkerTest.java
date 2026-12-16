package gregtech.common.pipelike.cable.net;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.cable.tile.TileEntityCable;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyNetWalkerTest {

    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private static Capability<IEnergyContainer> prevEnergyCap;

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
        prevEnergyCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        if (GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER == null) {
            GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDownClass() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarker;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEnergyCap;
    }

    @Test
    void branchesSubWalkersWithoutCrossPollutingLossOrPathsAndResolvesHandlers() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        BlockPos hub = new BlockPos(4, 64, 4);
        IEnergyContainer northSink = mock(IEnergyContainer.class);
        IEnergyContainer eastSink = mock(IEnergyContainer.class);
        world.putTile(hub, new StubCable(2, EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.DOWN));
        world.putTile(new BlockPos(4, 64, 3), new StubCable(5, EnumFacing.SOUTH, EnumFacing.NORTH));
        world.putTile(new BlockPos(5, 64, 4), new StubCable(11, EnumFacing.WEST, EnumFacing.EAST));
        world.putTile(new BlockPos(4, 64, 2), new CapTile(EnumFacing.SOUTH, northSink));
        world.putTile(new BlockPos(6, 64, 4), new CapTile(EnumFacing.WEST, eastSink));
        world.putTile(new BlockPos(4, 64, 5), new CapTile(EnumFacing.UP, null));

        List<EnergyRoutePath> routes = EnergyNetWalker.createNetData(world, hub);
        assertNotNull(routes);
        assertEquals(2, routes.size());
        EnergyRoutePath northPath = findByFacing(routes, EnumFacing.NORTH);
        EnergyRoutePath eastPath = findByFacing(routes, EnumFacing.EAST);

        assertEquals(7L, northPath.getMaxLoss());
        assertEquals(2, northPath.getDistance());
        assertEquals(2, northPath.getPath().length);
        assertSame(northSink, northPath.getHandler());
        assertEquals(13L, eastPath.getMaxLoss());
        assertSame(eastSink, eastPath.getHandler());
    }

    private static EnergyRoutePath findByFacing(List<EnergyRoutePath> routes, EnumFacing facing) {
        return routes.stream().filter(p -> p.getTargetFacing() == facing).findFirst().orElseThrow(AssertionError::new);
    }

    @Test
    void avoidsLoadingUnloadedChunkAcrossBoundaryAndSkipsCachingPartialRoutes() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        BlockPos border = new BlockPos(15, 64, 0);
        IEnergyContainer westSink = mock(IEnergyContainer.class);
        IEnergyContainer eastSink = mock(IEnergyContainer.class);

        world.putTile(border, new StubCable(1, EnumFacing.WEST, EnumFacing.EAST));
        world.putTile(new BlockPos(14, 64, 0), new CapTile(EnumFacing.EAST, westSink));

        EnergyNet net = WorldENet.getWorldENet(world).createNetInstance();
        List<EnergyRoutePath> partial = net.getNetData(border);
        assertFalse(world.serverChunks.chunkExists(1, 0));
        assertEquals(1, partial.size());
        assertSame(westSink, partial.get(0).getHandler());

        world.putTile(new BlockPos(16, 64, 0), new CapTile(EnumFacing.WEST, eastSink));
        List<EnergyRoutePath> complete = net.getNetData(border);
        assertEquals(2, complete.size());
        assertSame(complete, net.getNetData(border));
    }

    @Test
    void handlesInvalidSourceOverflowingLossFailedWalkAndMismatchedCheckNeighbour() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        BlockPos p0 = new BlockPos(0, 64, 0);
        BlockPos p1 = new BlockPos(1, 64, 0);
        assertNull(EnergyNetWalker.createNetData(null, p0));
        assertNull(EnergyNetWalker.createNetData(world, p0));

        world.putTile(p0, new CapTile(EnumFacing.WEST, mock(IEnergyContainer.class)));
        assertNull(EnergyNetWalker.createNetData(world, p0));

        StubCable c0 = new StubCable(Integer.MAX_VALUE, EnumFacing.EAST);
        StubCable c1 = new StubCable(Integer.MAX_VALUE, EnumFacing.WEST, EnumFacing.EAST);
        world.putTile(p0, c0);
        world.putTile(p1, c1);
        world.putTile(new BlockPos(2, 64, 0), new CapTile(EnumFacing.WEST, mock(IEnergyContainer.class)));

        List<EnergyRoutePath> routes = EnergyNetWalker.createNetData(world, p0);
        assertEquals(1, routes.size());
        assertEquals(2L * Integer.MAX_VALUE, routes.get(0).getMaxLoss());

        EnergyNetWalker limited = new EnergyNetWalker(world, p0, 1, new ArrayList<>());
        limited.traversePipeNet(1);
        assertTrue(limited.isFailed());

        EnergyNetWalker direct = new EnergyNetWalker(world, p0, 1, new ArrayList<>());
        direct.checkPipe(c0, p0);
        assertThrows(IllegalStateException.class, () -> direct.checkNeighbour(c1, p1, EnumFacing.EAST, null));
    }

    private static final class StubCable extends TileEntityCable {

        private final WireProperties props;
        private final int mask;

        private StubCable(int loss, EnumFacing... sides) {
            this.props = new WireProperties(512L, 4, loss);
            int bits = 0;
            for (EnumFacing side : sides) bits |= 1 << side.getIndex();
            this.mask = bits;
        }

        @Override
        public WireProperties getNodeData() {
            return props;
        }

        @Override
        public boolean isConnected(EnumFacing side) {
            return (mask & (1 << side.getIndex())) != 0;
        }
    }

    private static final class CapTile extends TileEntity {

        private final EnumFacing side;
        private final IEnergyContainer container;

        private CapTile(EnumFacing side, IEnergyContainer container) {
            this.side = side;
            this.container = container;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
            if (capability == GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER && facing == side) {
                return (T) container;
            }
            return null;
        }
    }
}
