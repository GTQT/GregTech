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

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class HeatNetHandlerContractTest {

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
    void exposesStaticPipeSemanticsNetworkUpdatesAndNullNetworkFallback() {
        StubConductor pipe = new StubConductor(new BlockPos(0, 64, 0), 1600, 100);
        StubHeatNet net1 = new StubHeatNet(Collections.emptyList(), 800, 300L, 260L);
        StubHeatNet net2 = new StubHeatNet(Collections.emptyList(), 1000, 400L, 350L);
        HeatNetHandler handler = new HeatNetHandler(net1, pipe, EnumFacing.NORTH);

        assertSame(net1, handler.getNet());
        assertEquals(0L, handler.getHeatStored());
        assertEquals(0L, handler.getHeatCapacity());
        assertEquals(800, handler.getTemperature());
        assertEquals(1600, handler.getMaxTemperature());
        assertTrue(handler.canAcceptHeat() && handler.canOutputHeat());
        assertEquals(0L, handler.changeHeat(50L));
        assertEquals(300L, handler.getInputPerSec());
        assertEquals(260L, handler.getOutputPerSec());

        handler.setTemperature(700);
        handler.setMaxTemperature(2000);
        assertEquals(700, pipe.getTemperature());
        assertEquals(1600, handler.getMaxTemperature());

        handler.updateNetwork(net2);
        assertEquals(1000, handler.getTemperature());
        handler.updateNetwork(null);
        assertEquals(700, handler.getTemperature());
        assertEquals(0L, handler.getInputPerSec());
        assertEquals(0L, handler.getOutputPerSec());
        assertEquals(0L, handler.transferHeat(50L, 900));
    }

    @Test
    void enforcesEntryGuardsAndRejectsNullClientOrEmptyRoutes() {
        StubConductor pipe = new StubConductor(new BlockPos(0, 64, 0), 1600, 100);
        StubHeatNet emptyNet = new StubHeatNet(Collections.emptyList(), 293, 0L, 0L);

        assertEquals(0L, new HeatNetHandler(emptyNet, pipe, null).transferHeat(100L, 800));
        assertEquals(0L, new HeatNetHandler(emptyNet, pipe, EnumFacing.WEST).transferHeat(0L, 800));
        assertEquals(0L, new HeatNetHandler(emptyNet, pipe, EnumFacing.WEST).transferHeat(100L, 800));

        QueuedUnloadTestWorld client = new QueuedUnloadTestWorld(true);
        client.putTile(pipe.getPos(), pipe);
        assertEquals(0L, new HeatNetHandler(emptyNet, pipe, EnumFacing.WEST).transferHeat(100L, 800));

        QueuedUnloadTestWorld server = new QueuedUnloadTestWorld(false);
        server.putTile(pipe.getPos(), pipe);
        assertEquals(0L, new HeatNetHandler(emptyNet, pipe, EnumFacing.WEST).transferHeat(100L, 800));
        assertEquals(800, emptyNet.lastReportedTemp);
    }

    @Test
    void skipsLoopbackFaceBlocksReentrantTransferAndGuardsCrossChunkUnload() {
        QueuedUnloadTestWorld server = new QueuedUnloadTestWorld(false);
        StubConductor pipe = new StubConductor(new BlockPos(15, 64, 0), 1600, 100);
        StubConductor otherPipe = new StubConductor(new BlockPos(14, 64, 0), 1600, 100);
        server.putTile(pipe.getPos(), pipe);
        server.putTile(otherPipe.getPos(), otherPipe);

        IHeatable sourceLoop = mock(IHeatable.class);
        when(sourceLoop.canAcceptHeat()).thenReturn(true);
        IHeatable sink = mock(IHeatable.class);
        when(sink.canAcceptHeat()).thenReturn(true);
        List<HeatRoutePath> routes = Arrays.asList(
                new StubRoute(EnumFacing.WEST, new TileEntityHeatConductor[] { pipe }, 1.0f, 100, sourceLoop),
                new HeatRoutePath(EnumFacing.EAST, new TileEntityHeatConductor[] { pipe }, 1, 0.9f, 100),
                new StubRoute(EnumFacing.WEST, new TileEntityHeatConductor[] { pipe, otherPipe }, 1.0f, 100, sink));
        StubHeatNet net = new StubHeatNet(routes, 293, 0L, 0L);
        HeatNetHandler handler = new HeatNetHandler(net, pipe, EnumFacing.WEST);
        when(sink.transferHeat(40L, 900)).thenAnswer(inv -> {
            assertEquals(0L, handler.transferHeat(20L, 900));
            return 40L;
        });

        assertEquals(40L, handler.transferHeat(40L, 900));
        assertFalse(server.serverChunks.chunkExists(1, 0));
        assertEquals(40L, net.inputSum);
        assertEquals(40L, net.outputSum);
    }

    private static final class StubConductor extends TileEntityHeatConductor {

        private final HeatConductorProperties props;

        private StubConductor(BlockPos pos, int maxTemp, int transfer) {
            setPos(pos);
            this.props = new HeatConductorProperties(maxTemp, transfer, 0.05f);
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
        private final int temp;
        private final long inPerSec;
        private final long outPerSec;
        int lastReportedTemp;
        long inputSum;
        long outputSum;

        private StubHeatNet(List<HeatRoutePath> routes, int temp, long inPerSec, long outPerSec) {
            super(null);
            this.routes = routes;
            this.temp = temp;
            this.inPerSec = inPerSec;
            this.outPerSec = outPerSec;
        }

        @Override public List<HeatRoutePath> getNetData(BlockPos pos) { return routes; }
        @Override public void reportHeatSource(BlockPos pos, int t) { lastReportedTemp = t; }
        @Override public void addHeatInput(long h) { inputSum += h; }
        @Override public void addHeatOutput(long h) { outputSum += h; }
        @Override public int getNetworkTemperature() { return temp; }
        @Override public long getLastHeatInputPerSec() { return inPerSec; }
        @Override public long getLastHeatOutputPerSec() { return outPerSec; }
    }
}
