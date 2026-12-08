package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.ILaserContainer;
import gregtech.api.capability.impl.EnergyContainerList;
import gregtech.common.pipelike.laser.net.LaserNetHandler;
import gregtech.common.pipelike.laser.net.LaserPipeNet;
import gregtech.common.pipelike.laser.net.LaserRoutePath;
import gregtech.common.pipelike.laser.tile.TileEntityLaserPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CreativeEnergyTransferContractTest {

    @RegisterExtension
    static final HeadlessMteTestExtension HEADLESS = new HeadlessMteTestExtension();

    @Test
    void activeSinkAcceptsOnlyInsertionThroughAllEntryPoints() {
        MetaTileEntityCreativeEnergy sink = creativeEnergy(true, false);
        IEnergyContainer list = new EnergyContainerList(Collections.singletonList(sink));
        IEnergyContainer laser = laserHandler(sink);

        for (IEnergyContainer container : Arrays.asList(sink, list, laser)) {
            assertEquals(24L, container.changeEnergy(24L));
            assertEquals(24L, container.insertEnergy(24L));
            assertEquals(0L, container.changeEnergy(-24L));
            assertEquals(0L, container.extractEnergy(24L));
        }
    }

    @Test
    void activeSourceAcceptsOnlyExtractionThroughAllEntryPoints() {
        MetaTileEntityCreativeEnergy source = creativeEnergy(true, true);
        IEnergyContainer list = new EnergyContainerList(Collections.singletonList(source));
        IEnergyContainer laser = laserHandler(source);

        for (IEnergyContainer container : Arrays.asList(source, list, laser)) {
            assertEquals(0L, container.changeEnergy(24L));
            assertEquals(0L, container.insertEnergy(24L));
            assertEquals(-24L, container.changeEnergy(-24L));
            assertEquals(24L, container.extractEnergy(24L));
            assertEquals(-Long.MAX_VALUE, container.changeEnergy(Long.MIN_VALUE));
        }
    }

    @Test
    void inactiveContainerRejectsTransfersInEitherModeThroughAllEntryPoints() {
        for (boolean source : new boolean[] { false, true }) {
            MetaTileEntityCreativeEnergy inactive = creativeEnergy(false, source);
            IEnergyContainer list = new EnergyContainerList(Collections.singletonList(inactive));
            for (IEnergyContainer container : Arrays.asList(inactive, list, laserHandler(inactive))) {
                assertEquals(0L, container.changeEnergy(24L));
                assertEquals(0L, container.insertEnergy(24L));
                assertEquals(0L, container.changeEnergy(-24L));
                assertEquals(0L, container.extractEnergy(24L));
            }
        }
    }

    @Test
    void listDistributesRequestsThroughChildTransfersUntilSatisfied() {
        IEnergyContainer first = mock(IEnergyContainer.class);
        IEnergyContainer second = mock(IEnergyContainer.class);
        IEnergyContainer unused = mock(IEnergyContainer.class);
        when(first.insertEnergy(10L)).thenReturn(4L);
        when(second.insertEnergy(6L)).thenReturn(6L);
        when(first.extractEnergy(10L)).thenReturn(7L);
        when(second.extractEnergy(3L)).thenReturn(3L);

        IEnergyContainer list = new EnergyContainerList(Arrays.asList(first, second, unused));
        assertEquals(10L, list.insertEnergy(10L));
        assertEquals(10L, list.extractEnergy(10L));
        verifyNoInteractions(unused);
    }

    @Test
    void laserUsesTheTargetsDirectionalTransferMethods() {
        ILaserContainer target = mock(ILaserContainer.class);
        when(target.insertEnergy(24L)).thenReturn(16L);
        when(target.extractEnergy(24L)).thenReturn(8L);
        IEnergyContainer laser = laserHandler(target);

        assertEquals(16L, laser.insertEnergy(24L));
        assertEquals(8L, laser.extractEnergy(24L));
        assertEquals(0L, laser.changeEnergy(24L));
    }

    private static MetaTileEntityCreativeEnergy creativeEnergy(boolean active, boolean source) {
        MetaTileEntityCreativeEnergy container = new MetaTileEntityCreativeEnergy();
        NBTTagCompound settings = new NBTTagCompound();
        settings.setBoolean("Active", active);
        settings.setBoolean("Source", source);
        container.readFromNBT(settings);
        return container;
    }

    private static LaserNetHandler laserHandler(ILaserContainer target) {
        TileEntityLaserPipe pipe = new TileEntityLaserPipe();
        pipe.setWorld(new HeadlessServerWorld());
        LaserRoutePath route = new LaserRoutePath(pipe, EnumFacing.NORTH, 1) {

            @Override
            public ILaserContainer getHandler() {
                return target;
            }
        };
        LaserPipeNet network = new LaserPipeNet(null) {

            @Override
            public LaserRoutePath getNetData(BlockPos pipePos, EnumFacing facing) {
                return route;
            }
        };
        return new LaserNetHandler(network, pipe, EnumFacing.SOUTH);
    }
}
