package gregtech.common.pipelike.heat.net;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IHeatable;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class HeatNetHandlerConservationTest {

    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;

    @BeforeAll
    static void setUpClass() {
        prevMarker = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
    }

    @AfterAll
    static void tearDownClass() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarker;
    }

    @Test
    void skipsUnusableRoutesAndNegativeReturnsWithoutConsumingBudget() {
        QueuedUnloadTestWorld server = new QueuedUnloadTestWorld(false);
        StubConductor pipe = new StubConductor(new BlockPos(0, 64, 0), 1600, 100);
        server.putTile(pipe.getPos(), pipe);

        pipe.getNodeData().setHeatLossPerBlock(0.1875f);
        IHeatable nonAccept = mock(IHeatable.class);
        IHeatable negSink = acceptingSink();
        when(negSink.transferHeat(81L, 1000)).thenReturn(-5L);
        IHeatable zeroSink = acceptingSink();
        when(zeroSink.transferHeat(81L, 1000)).thenReturn(0L);

        List<HeatRoutePath> routes = Arrays.asList(
                new StubRoute(EnumFacing.EAST, new TileEntityHeatConductor[] { pipe }, 0.8f, 50, null),
                new StubRoute(EnumFacing.EAST, new TileEntityHeatConductor[] { pipe }, 0.8f, 50, nonAccept),
                new StubRoute(EnumFacing.EAST, new TileEntityHeatConductor[] { pipe }, 0.0f, 50, negSink),
                new StubRoute(EnumFacing.EAST, new TileEntityHeatConductor[] { pipe }, 0.8f, 0, negSink),
                new StubRoute(EnumFacing.EAST, new TileEntityHeatConductor[] { pipe }, 0.001f, 50, negSink),
                new StubRoute(EnumFacing.EAST, new TileEntityHeatConductor[] { pipe }, 0.8f, 50, negSink),
                new StubRoute(EnumFacing.EAST, new TileEntityHeatConductor[] { pipe }, 0.8f, 50, zeroSink));
        StubHeatNet net = new StubHeatNet(routes);
        HeatNetHandler handler = new HeatNetHandler(net, pipe, EnumFacing.WEST);

        assertEquals(0L, handler.transferHeat(100L, 1000));
        assertEquals(0L, net.inputSum);
        assertEquals(0L, net.outputSum);
        assertEquals(100L, pipe.getRemainingTransferBudget());
    }

    @Test
    void clampsOverReportingTargetRespectsBottleneckAndExhaustsTickBudget() {
        QueuedUnloadTestWorld server = new QueuedUnloadTestWorld(false);
        StubConductor pipe = new StubConductor(new BlockPos(0, 64, 0), 1600, 100);
        server.putTile(pipe.getPos(), pipe);

        StubConductor branch = new StubConductor(new BlockPos(1, 64, 0), 1600, 40);
        branch.getNodeData().setHeatLossPerBlock(0.1875f);
        server.putTile(branch.getPos(), branch);
        IHeatable greedySink = acceptingSink();
        when(greedySink.transferHeat(32L, 1000)).thenReturn(999L);
        IHeatable secondSink = acceptingSink();
        when(secondSink.transferHeat(60L, 1000)).thenReturn(60L);

        List<HeatRoutePath> routes = Arrays.asList(
                new StubRoute(EnumFacing.EAST, new TileEntityHeatConductor[] { pipe, branch }, 0.8f, 40, greedySink),
                new StubRoute(EnumFacing.NORTH, new TileEntityHeatConductor[] { pipe }, 1.0f, 100, secondSink),
                new StubRoute(EnumFacing.SOUTH, new TileEntityHeatConductor[] { pipe }, 1.0f, 100, secondSink));
        StubHeatNet net = new StubHeatNet(routes);
        HeatNetHandler handler = new HeatNetHandler(net, pipe, EnumFacing.WEST);

        assertEquals(100L, handler.transferHeat(200L, 1000));
        assertEquals(100L, net.inputSum);
        assertEquals(92L, net.outputSum);
        assertEquals(0L, handler.transferHeat(50L, 1000));
    }

    private static IHeatable acceptingSink() {
        IHeatable sink = mock(IHeatable.class);
        when(sink.canAcceptHeat()).thenReturn(true);
        return sink;
    }

    private static final class StubConductor extends TileEntityHeatConductor {

        private final HeatConductorProperties props;

        private StubConductor(BlockPos pos, int maxTemp, int transfer) {
            setPos(pos);
            this.props = new HeatConductorProperties(maxTemp, transfer, 0);
        }

        @Override public HeatConductorProperties getNodeData() { return props; }
    }

    private static final class StubRoute extends HeatRoutePath {

        private final IHeatable target;

        private StubRoute(EnumFacing face, TileEntityHeatConductor[] path, float eff, int minTransfer, IHeatable target) {
            super(face, path, path.length, eff, minTransfer);
            this.target = target;
        }

        @Override public IHeatable getHandler() { return target; }
    }

    private static final class StubHeatNet extends HeatNet {

        private final List<HeatRoutePath> routes;
        long inputSum;
        long outputSum;

        private StubHeatNet(List<HeatRoutePath> routes) {
            super(null);
            this.routes = routes;
        }

        @Override public List<HeatRoutePath> getNetData(BlockPos pos) { return routes; }
        @Override public void reportHeatSource(BlockPos pos, int t) {}
        @Override public void addHeatInput(long h) { inputSum += h; }
        @Override public void addHeatOutput(long h) { outputSum += h; }
    }
}
