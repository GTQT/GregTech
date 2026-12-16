package gregtech.common.pipelike.laser.net;

import gregtech.api.capability.ILaserContainer;
import gregtech.api.pipenet.Node;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.laser.LaserPipeProperties;
import gregtech.common.pipelike.laser.tile.TileEntityLaserPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LaserNetHandlerTest {

    private LongDistanceTestWorld world;

    @AfterEach
    void cleanup() {
        if (world != null) {
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Test
    void returnsDefaultValuesWhenNetPipeFacingRouteOrHandlerIsUnavailable() {
        world = new LongDistanceTestWorld(false);
        TileEntityLaserPipe pipe = new TileEntityLaserPipe();
        world.putTile(BlockPos.ORIGIN, pipe, true);
        LaserPipeNet emptyNet = stubNet(null, Collections.emptyMap());

        LaserNetHandler nullNet = new LaserNetHandler(null, pipe, EnumFacing.NORTH);
        LaserNetHandler nullFace = new LaserNetHandler(emptyNet, pipe, null);
        LaserNetHandler nullRoute = new LaserNetHandler(emptyNet, pipe, EnumFacing.NORTH);
        LaserNetHandler nullPipe = new LaserNetHandler(emptyNet, null, EnumFacing.NORTH);

        assertTrue(nullNet.isOneProbeHidden());
        assertEquals(0L, nullNet.getInputAmperage());
        assertEquals(0L, nullNet.getInputVoltage());
        assertEquals(0L, nullNet.acceptEnergyFromNetwork(EnumFacing.NORTH, 512L, 4L));
        assertFalse(nullFace.inputsEnergy(EnumFacing.NORTH));
        assertFalse(nullRoute.outputsEnergy(EnumFacing.NORTH));
        assertEquals(0L, nullPipe.changeEnergy(100L));
        assertEquals(0L, nullRoute.insertEnergy(0L));
        assertEquals(0L, nullRoute.insertEnergy(100L));
        assertEquals(0L, nullRoute.extractEnergy(0L));
        assertEquals(0L, nullRoute.extractEnergy(100L));
        assertEquals(0L, nullRoute.getEnergyStored());
        assertEquals(0L, nullRoute.getEnergyCapacity());
        pipe.invalidate();
        assertEquals(0L, nullRoute.getEnergyStored());
        nullNet.updateNetwork(emptyNet);
        assertSame(emptyNet, nullNet.getNet());
    }

    @Test
    void delegatesReadQueriesWithoutActivatingPipes() {
        world = new LongDistanceTestWorld(false);
        CountingLaserPipe pipe = new CountingLaserPipe();
        world.putTile(BlockPos.ORIGIN, pipe, true);
        ILaserContainer target = Mockito.mock(ILaserContainer.class);
        Mockito.when(target.inputsEnergy(EnumFacing.NORTH)).thenReturn(true);
        Mockito.when(target.inputsEnergy(EnumFacing.SOUTH)).thenReturn(false);
        Mockito.when(target.outputsEnergy(EnumFacing.SOUTH)).thenReturn(true);
        Mockito.when(target.outputsEnergy(EnumFacing.NORTH)).thenReturn(false);
        Mockito.when(target.getEnergyStored()).thenReturn(1234L);
        Mockito.when(target.getEnergyCapacity()).thenReturn(5000L);
        Mockito.when(target.insertEnergy(0L)).thenReturn(99L);
        Mockito.when(target.extractEnergy(0L)).thenReturn(99L);

        LaserNetHandler handler = createHandler(pipe, target, Collections.emptyMap());

        assertTrue(handler.inputsEnergy(EnumFacing.NORTH));
        assertFalse(handler.inputsEnergy(EnumFacing.SOUTH));
        assertTrue(handler.outputsEnergy(EnumFacing.SOUTH));
        assertFalse(handler.outputsEnergy(EnumFacing.NORTH));
        assertEquals(0L, handler.insertEnergy(0L));
        assertEquals(0L, handler.extractEnergy(0L));
        assertEquals(1234L, handler.getEnergyStored());
        assertEquals(5000L, handler.getEnergyCapacity());
        assertEquals(0, pipe.activateCalls);
    }

    @Test
    void throttlesPipeActivationPerTickAndSkipsUnloadedOrNonLaserNodes() {
        world = new LongDistanceTestWorld(false);
        world.getWorldInfo().setWorldTotalTime(10L);
        BlockPos p0 = new BlockPos(4, 64, 4);
        BlockPos otherTile = new BlockPos(5, 64, 4);
        CountingLaserPipe pipe = new CountingLaserPipe();
        world.putTile(p0, pipe, true);
        world.putTile(otherTile, new TileEntity() {}, true);

        Map<BlockPos, Node<LaserPipeProperties>> nodes = new LinkedHashMap<>();
        Node<LaserPipeProperties> node = new Node<>(LaserPipeProperties.INSTANCE, 0, Node.DEFAULT_MARK, false);
        nodes.put(p0, node);
        nodes.put(otherTile, node);
        nodes.put(new BlockPos(64, 64, 64), node);

        ILaserContainer target = Mockito.mock(ILaserContainer.class);
        Mockito.when(target.acceptEnergyFromNetwork(EnumFacing.NORTH, 512L, 2L)).thenReturn(2L);
        Mockito.when(target.changeEnergy(300L)).thenReturn(300L);
        LaserNetHandler handler = createHandler(pipe, target, nodes);

        assertEquals(2L, handler.acceptEnergyFromNetwork(EnumFacing.NORTH, 512L, 2L));
        assertEquals(1, pipe.activateCalls);
        assertEquals(300L, handler.changeEnergy(300L));
        assertEquals(1, pipe.activateCalls);

        world.getWorldInfo().setWorldTotalTime(11L);
        assertEquals(300L, handler.changeEnergy(300L));
        assertEquals(2, pipe.activateCalls);
    }

    private static LaserNetHandler createHandler(CountingLaserPipe pipe, ILaserContainer target,
                                                 Map<BlockPos, Node<LaserPipeProperties>> nodes) {
        LaserRoutePath route = new LaserRoutePath(pipe, EnumFacing.SOUTH, 1) {
            @Override public ILaserContainer getHandler() { return target; }
        };
        return new LaserNetHandler(stubNet(route, nodes), pipe, EnumFacing.NORTH);
    }

    private static LaserPipeNet stubNet(LaserRoutePath route, Map<BlockPos, Node<LaserPipeProperties>> nodes) {
        return new LaserPipeNet(null) {
            @Override public Map<BlockPos, Node<LaserPipeProperties>> getAllNodes() { return nodes; }
            @Override public LaserRoutePath getNetData(BlockPos pipePos, EnumFacing facing) { return route; }
        };
    }

    private static final class CountingLaserPipe extends TileEntityLaserPipe {

        int activateCalls;

        @Override
        public void setActive(boolean active, int duration) {
            activateCalls++;
            super.setActive(active, duration);
        }

        @Override
        public void notifyBlockUpdate() {}
    }
}
