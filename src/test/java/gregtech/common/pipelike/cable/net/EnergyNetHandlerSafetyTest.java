package gregtech.common.pipelike.cable.net;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.pipenet.block.IPipeType;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.cable.Insulation;
import gregtech.common.pipelike.cable.tile.TileEntityCable;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyNetHandlerSafetyTest {

    private static MarkerMaterialRegistry previousMarkerRegistry;

    @BeforeAll
    static void setUpClass() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
    }

    @AfterAll
    static void tearDownClass() {
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
    }

    @Test
    void zeroOrNegativeTransferParametersSkipOvervoltageHeat() {
        IEnergyContainer sink = mock(IEnergyContainer.class);
        when(sink.inputsEnergy(EnumFacing.WEST)).thenReturn(true);
        when(sink.getEnergyCanBeInserted()).thenReturn(1024L);
        StubCable source = new StubCable(new BlockPos(0, 64, 0), GTValues.V[GTValues.LV], 2L, 0);
        StubCable target = new StubCable(new BlockPos(1, 64, 0), GTValues.V[GTValues.LV], 2L, 0);
        StubEnergyNet net = new StubEnergyNet(Collections.singletonList(
                new StubRoutePath(EnumFacing.EAST, new TileEntityCable[] { source, target }, 0L, sink)));
        EnergyNetHandler handler = new EnergyNetHandler(net, source, EnumFacing.WEST);

        assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.WEST, GTValues.V[GTValues.HV], 0L));
        assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.WEST, 0L, 2L));
        assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.WEST, GTValues.V[GTValues.HV], -1L));
        assertEquals(0, source.appliedHeat);
        assertEquals(0, target.appliedHeat);
    }

    @Test
    void sameTierOvervoltageAppliesPositiveMinimumHeatInsteadOfNegativeInfinity() {
        IEnergyContainer sink = mock(IEnergyContainer.class);
        when(sink.inputsEnergy(EnumFacing.WEST)).thenReturn(true);
        when(sink.getEnergyCanBeInserted()).thenReturn(Long.MAX_VALUE);
        when(sink.acceptEnergyFromNetwork(EnumFacing.WEST, GTValues.V[GTValues.MAX], 1L)).thenReturn(1L);
        StubCable source = new StubCable(new BlockPos(0, 64, 0), GTValues.V[GTValues.MAX], 2L, 0);
        StubCable target = new StubCable(new BlockPos(1, 64, 0), GTValues.V[GTValues.MAX], 2L, 0);
        StubEnergyNet net = new StubEnergyNet(Collections.singletonList(
                new StubRoutePath(EnumFacing.EAST, new TileEntityCable[] { source, target }, 0L, sink)));
        EnergyNetHandler handler = new EnergyNetHandler(net, source, EnumFacing.WEST);

        long amps = handler.acceptEnergyFromNetwork(EnumFacing.WEST, GTValues.V[GTValues.MAX] * 2L, 1L);

        assertEquals(1L, amps);
        assertEquals(36, source.appliedHeat);
        assertTrue(target.appliedHeat > 0);
    }

    @Test
    void releasesTransferLatchAfterDestinationExceptionAndClampsInvalidReturn() {
        IEnergyContainer sink = mock(IEnergyContainer.class);
        when(sink.inputsEnergy(EnumFacing.WEST)).thenReturn(true);
        when(sink.getEnergyCanBeInserted()).thenReturn(1024L);
        when(sink.acceptEnergyFromNetwork(EnumFacing.WEST, 32L, 2L))
                .thenThrow(new IllegalStateException("boom"))
                .thenReturn(99L);
        StubCable source = new StubCable(new BlockPos(0, 64, 0), 32L, 4L, 0);
        StubCable target = new StubCable(new BlockPos(1, 64, 0), 32L, 4L, 0);
        StubEnergyNet net = new StubEnergyNet(Collections.singletonList(
                new StubRoutePath(EnumFacing.EAST, new TileEntityCable[] { source, target }, 0L, sink)));
        EnergyNetHandler handler = new EnergyNetHandler(net, source, EnumFacing.WEST);

        assertThrows(IllegalStateException.class,
                () -> handler.acceptEnergyFromNetwork(EnumFacing.WEST, 32L, 2L));
        assertEquals(128L, handler.getEnergyCanBeInserted());
        assertEquals(2L, handler.acceptEnergyFromNetwork(EnumFacing.WEST, 32L, 2L));
        assertEquals(64L, net.supplied);
    }

    @Test
    void saturatesEnergyFluxAndCapacityWithoutLongOverflow() {
        IEnergyContainer sink = mock(IEnergyContainer.class);
        when(sink.inputsEnergy(EnumFacing.WEST)).thenReturn(true);
        when(sink.getEnergyCanBeInserted()).thenReturn(Long.MAX_VALUE);
        when(sink.acceptEnergyFromNetwork(EnumFacing.WEST, Long.MAX_VALUE / 2L, 4L)).thenReturn(4L);
        StubCable source = new StubCable(new BlockPos(0, 64, 0), Long.MAX_VALUE / 2L, 8L, 0);
        StubCable target = new StubCable(new BlockPos(1, 64, 0), Long.MAX_VALUE / 2L, 8L, 0);
        StubEnergyNet net = new StubEnergyNet(Collections.singletonList(
                new StubRoutePath(EnumFacing.EAST, new TileEntityCable[] { source, target }, 0L, sink)));
        EnergyNetHandler handler = new EnergyNetHandler(net, source, EnumFacing.WEST);

        assertEquals(Long.MAX_VALUE, handler.getEnergyCapacity());
        assertEquals(4L, handler.acceptEnergyFromNetwork(EnumFacing.WEST, Long.MAX_VALUE / 2L, 4L));
        assertEquals(Long.MAX_VALUE, net.supplied);
        assertEquals(Long.MAX_VALUE, net.delivered);
    }

    private static final class StubCable extends TileEntityCable {

        private final WireProperties props;
        private final long maxVoltage;
        int appliedHeat;

        private StubCable(BlockPos pos, long voltage, long amperage, int loss) {
            setPos(pos);
            this.maxVoltage = voltage;
            this.props = new WireProperties(voltage, (int) amperage, loss);
        }

        @Override
        @SuppressWarnings({ "rawtypes", "unchecked" })
        public Class<Insulation> getPipeTypeClass() {
            return (Class) StubPipeType.class;
        }

        @Override
        public WireProperties getNodeData() {
            return props;
        }

        @Override
        public long getMaxVoltage() {
            return maxVoltage;
        }

        @Override
        public long getMaxAmperage() {
            return props.getAmperage();
        }

        @Override
        public void applyHeat(int amount) {
            this.appliedHeat += amount;
        }
    }

    private enum StubPipeType implements IPipeType<WireProperties> {
        TEST;

        @Override public String getName() { return "test"; }
        @Override public float getThickness() { return 0.5f; }
        @Override public WireProperties modifyProperties(WireProperties base) { return base; }
        @Override public boolean isPaintable() { return true; }
    }

    private static final class StubRoutePath extends EnergyRoutePath {
        private final IEnergyContainer destination;
        private StubRoutePath(EnumFacing destFacing, TileEntityCable[] path, long maxLoss, IEnergyContainer dest) {
            super(destFacing, path, path.length, maxLoss);
            this.destination = dest;
        }
        @Override public IEnergyContainer getHandler() { return destination; }
    }

    private static final class StubEnergyNet extends EnergyNet {
        private final List<EnergyRoutePath> routes;
        long supplied;
        long delivered;
        private StubEnergyNet(List<EnergyRoutePath> routes) { super(null); this.routes = routes; }
        @Override public List<EnergyRoutePath> getNetData(BlockPos pipePos) { return routes; }
        @Override public void addEnergyFluxPerSec(long input, long output) { supplied += input; delivered += output; }
    }
}
