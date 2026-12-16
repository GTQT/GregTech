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
class EnergyNetHandlerContractTest {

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
    void exposesCapabilitiesNetworkUpdateAndNullNetworkSafety() {
        StubCable cable = new StubCable(new BlockPos(0, 64, 0), 128L, 4, 2);
        StubNet net1 = new StubNet(Collections.emptyList(), 300L, 280L);
        StubNet net2 = new StubNet(Collections.emptyList(), 500L, 450L);
        EnergyNetHandler handler = new EnergyNetHandler(net1, cable, EnumFacing.NORTH);

        assertSame(net1, handler.getNet());
        assertEquals(300L, handler.getInputPerSec());
        assertEquals(280L, handler.getOutputPerSec());
        assertEquals(128L, handler.getInputVoltage());
        assertEquals(4L, handler.getInputAmperage());
        assertEquals(512L, handler.getEnergyCapacity());
        assertEquals(0L, handler.insertEnergy(100L));
        assertEquals(0L, handler.extractEnergy(100L));
        assertEquals(0L, handler.getEnergyStored());
        assertTrue(handler.outputsEnergy(EnumFacing.UP));
        assertTrue(handler.inputsEnergy(EnumFacing.DOWN));
        assertTrue(handler.isOneProbeHidden());

        handler.updateNetwork(net2);
        assertSame(net2, handler.getNet());
        assertEquals(500L, handler.getInputPerSec());

        handler.updateNetwork(null);
        assertEquals(0L, handler.getInputPerSec());
        assertEquals(0L, handler.getOutputPerSec());
        assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.NORTH, 128L, 1L));
    }

    @Test
    void filtersInvalidRoutesPreventsLoopbackAndBlocksReentrantTransfer() {
        StubCable src = new StubCable(new BlockPos(0, 64, 0), 128L, 4, 2);
        StubCable mid = new StubCable(new BlockPos(1, 64, 0), 128L, 4, 2);
        IEnergyContainer full = mock(IEnergyContainer.class);
        when(full.inputsEnergy(EnumFacing.WEST)).thenReturn(true);
        IEnergyContainer sink = mock(IEnergyContainer.class);
        when(sink.inputsEnergy(EnumFacing.WEST)).thenReturn(true);
        when(sink.getEnergyCanBeInserted()).thenReturn(1024L);

        List<EnergyRoutePath> routes = Arrays.asList(
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { src }, 128L, sink),
                new StubPath(EnumFacing.WEST, new TileEntityCable[] { src }, 2L, sink),
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { src, mid }, 4L, null),
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { src, mid }, 4L, mock(IEnergyContainer.class)),
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { src, mid }, 4L, full),
                new StubPath(EnumFacing.WEST, new TileEntityCable[] { src, mid }, 4L, sink));
        StubNet net = new StubNet(routes, 0L, 0L);
        assertEquals(0L, new EnergyNetHandler(net, src, null).acceptEnergyFromNetwork(null, 128L, 2L));
        EnergyNetHandler handler = new EnergyNetHandler(net, src, EnumFacing.WEST);
        when(sink.inputsEnergy(EnumFacing.EAST)).thenReturn(true);
        when(sink.acceptEnergyFromNetwork(EnumFacing.EAST, 124L, 2L)).thenAnswer(inv -> {
            assertEquals(0L, handler.getEnergyCanBeInserted());
            assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.WEST, 128L, 1L));
            return 2L;
        });
        assertEquals(2L, handler.acceptEnergyFromNetwork(null, 128L, 2L));
        assertEquals(256L, net.supplied);
        assertEquals(248L, net.delivered);
    }

    @Test
    void skipsUnloadedCrossChunkTargetWithoutLoadingAdjacentChunk() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        StubCable border = new StubCable(new BlockPos(15, 64, 0), 128L, 4, 1);
        world.putTile(border.getPos(), border);
        EnergyRoutePath crossChunk = new EnergyRoutePath(EnumFacing.EAST, new TileEntityCable[] { border }, 1, 1L);
        StubNet net = new StubNet(Collections.singletonList(crossChunk), 0L, 0L);
        EnergyNetHandler handler = new EnergyNetHandler(net, border, EnumFacing.WEST);

        assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.WEST, 128L, 1L));
        assertFalse(world.serverChunks.chunkExists(1, 0));
    }

    private static final class StubCable extends TileEntityCable {

        private final WireProperties props;

        private StubCable(BlockPos pos, long voltage, int amperage, int loss) {
            setPos(pos);
            this.props = new WireProperties(voltage, amperage, loss);
        }

        @Override public WireProperties getNodeData() { return props; }
    }

    private static final class StubPath extends EnergyRoutePath {

        private final IEnergyContainer dest;

        private StubPath(EnumFacing face, TileEntityCable[] path, long maxLoss, IEnergyContainer dest) {
            super(face, path, path.length, maxLoss);
            this.dest = dest;
        }

        @Override public IEnergyContainer getHandler() { return dest; }
    }

    private static final class StubNet extends EnergyNet {

        private final List<EnergyRoutePath> routes;
        private final long inRate;
        private final long outRate;
        long supplied;
        long delivered;

        private StubNet(List<EnergyRoutePath> routes, long inRate, long outRate) {
            super(null);
            this.routes = routes;
            this.inRate = inRate;
            this.outRate = outRate;
        }

        @Override public List<EnergyRoutePath> getNetData(BlockPos pipePos) { return routes; }
        @Override public void addEnergyFluxPerSec(long in, long out) { supplied += in; delivered += out; }
        @Override public long getEnergyFluxInputPerSec() { return inRate; }
        @Override public long getEnergyFluxOutputPerSec() { return outRate; }
    }
}
