package gregtech.common.pipelike.cable.net;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.cable.tile.TileEntityCable;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyNetHandlerRoutingTest {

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
    void skipsRouteWhenOvervoltedCableBreaksDuringHeatApplication() {
        StubCable breaking = new StubCable(new BlockPos(0, 64, 0), GTValues.V[GTValues.LV], 4, 2);
        breaking.invalidateOnHeat = true;
        IEnergyContainer sink = readySink(EnumFacing.WEST);
        StubNet net = new StubNet(Collections.singletonList(
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { breaking }, 2L, sink)));
        EnergyNetHandler handler = new EnergyNetHandler(net, breaking, EnumFacing.NORTH);

        assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.NORTH, GTValues.V[GTValues.HV], 2L));
        assertTrue(breaking.isInvalid());
        assertEquals(0L, net.supplied);
    }

    @Test
    void clampsNegativeReturnSplitsPartialAmpsAndStopsOnZeroTraveledVoltage() {
        StubCable ok1 = new StubCable(new BlockPos(1, 64, 0), GTValues.V[GTValues.HV], 4, 10);
        StubCable ok2 = new StubCable(new BlockPos(2, 64, 0), GTValues.V[GTValues.HV], 4, 600);
        StubCable dead = new StubCable(new BlockPos(3, 64, 0), GTValues.V[GTValues.HV], 4, 10);
        dead.invalidate();

        IEnergyContainer negSink = readySink(EnumFacing.WEST);
        when(negSink.acceptEnergyFromNetwork(EnumFacing.WEST, 502L, 3L)).thenReturn(-5L);
        IEnergyContainer first = readySink(EnumFacing.WEST);
        when(first.acceptEnergyFromNetwork(EnumFacing.WEST, 502L, 3L)).thenReturn(1L);
        IEnergyContainer second = readySink(EnumFacing.WEST);
        when(second.acceptEnergyFromNetwork(EnumFacing.WEST, 502L, 2L)).thenReturn(2L);

        List<EnergyRoutePath> routes = Arrays.asList(
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { ok1 }, 10L, negSink),
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { ok1, ok2 }, 10L, first),
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { dead, ok1 }, 10L, second),
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { ok1 }, 10L, second));
        StubNet net = new StubNet(routes);
        EnergyNetHandler handler = new EnergyNetHandler(net, ok1, EnumFacing.NORTH);

        assertEquals(3L, handler.acceptEnergyFromNetwork(EnumFacing.NORTH, GTValues.V[GTValues.HV], 3L));
        assertEquals(3L, ok1.recordedAmps);
        assertEquals(0, ok1.appliedHeat);
        assertEquals(0L, ok2.recordedAmps);
        assertEquals(0L, dead.recordedAmps);
    }

    @Test
    void changeEnergyDelegatesWithExplicitOrDefaultUpFacing() {
        StubCable pipe = new StubCable(new BlockPos(0, 64, 0), 512L, 4, 0);
        IEnergyContainer sink = readySink(EnumFacing.WEST);
        when(sink.acceptEnergyFromNetwork(EnumFacing.WEST, 256L, 2L)).thenReturn(1L);
        StubNet net = new StubNet(Collections.singletonList(
                new StubPath(EnumFacing.EAST, new TileEntityCable[] { pipe }, 0L, sink)));

        EnergyNetHandler nullFacing = new EnergyNetHandler(net, pipe, null);
        assertEquals(512L, nullFacing.changeEnergy(1024L));

        EnergyNetHandler withFacing = new EnergyNetHandler(net, pipe, EnumFacing.NORTH);
        assertEquals(512L, withFacing.changeEnergy(1024L));
        assertEquals(0, pipe.appliedHeat);
    }

    private static IEnergyContainer readySink(EnumFacing side) {
        IEnergyContainer sink = mock(IEnergyContainer.class);
        when(sink.inputsEnergy(side)).thenReturn(true);
        when(sink.getEnergyCanBeInserted()).thenReturn(4096L);
        return sink;
    }

    private static final class StubCable extends TileEntityCable {

        private final WireProperties props;
        boolean invalidateOnHeat;
        int appliedHeat;
        long recordedAmps;

        private StubCable(BlockPos pos, long voltage, int amperage, int loss) {
            setPos(pos);
            this.props = new WireProperties(voltage, amperage, loss);
        }

        @Override public WireProperties getNodeData() { return props; }
        @Override public void applyHeat(int amount) { appliedHeat += amount; if (invalidateOnHeat) invalidate(); }
        @Override public boolean incrementAmperage(long amps, long voltage) { recordedAmps += amps; return false; }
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
        long supplied;

        private StubNet(List<EnergyRoutePath> routes) {
            super(null);
            this.routes = routes;
        }

        @Override public List<EnergyRoutePath> getNetData(BlockPos pipePos) { return routes; }
        @Override public void addEnergyFluxPerSec(long in, long out) { supplied += in; }
    }
}
