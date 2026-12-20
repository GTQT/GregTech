package gregtech.common.pipelike.heat.tile;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.heat.HeatConductorType;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.common.pipelike.heat.net.HeatNetHandler;
import gregtech.common.pipelike.heat.net.WorldHNet;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class TileEntityHeatConductorTest {

    private QueuedUnloadTestWorld world;

    @AfterEach
    void cleanupScheduler() {
        if (world != null) {
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Test
    void tracksMetadataPerTickTransferBudgetAndDataInfo() {
        world = new QueuedUnloadTestWorld();
        TestConductor pipe = new TestConductor(1000, 120, 0.05f);
        assertSame(HeatConductorType.class, pipe.getPipeTypeClass());
        assertFalse(pipe.supportsTicking());
        assertEquals(293, pipe.getDefaultTemp());
        assertEquals(293, pipe.getTemperature());
        assertEquals(0x404040, pipe.getDefaultPaintingColor());
        assertEquals(0L, pipe.getRemainingTransferBudget());

        world.putTile(new BlockPos(0, 64, 0), pipe);
        world.getWorldInfo().setWorldTotalTime(1L);
        assertEquals(120L, pipe.getRemainingTransferBudget());
        pipe.consumeTransferBudget(50L);
        pipe.consumeTransferBudget(0L);
        pipe.consumeTransferBudget(-5L);
        assertEquals(70L, pipe.getRemainingTransferBudget());

        world.getWorldInfo().setWorldTotalTime(2L);
        assertEquals(120L, pipe.getRemainingTransferBudget());

        List<ITextComponent> info = pipe.getDataInfo();
        assertEquals(2, info.size());

        TileEntityHeatConductorTickable tickable = new TileEntityHeatConductorTickable();
        world.putTile(new BlockPos(5, 64, 5), tickable);
        assertTrue(tickable.supportsTicking());
        tickable.update();
    }

    @Test
    void clampsOvertemperatureWithoutDestroyingThePipe() {
        world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(1, 64, 1);
        TestConductor pipe = new TestConductor(1000, 100, 0.05f);
        pipe.setTemperature(500);
        assertEquals(500, pipe.getTemperature());

        world.putTile(pos, pipe);
        pipe.setTemperature(100);
        assertEquals(293, pipe.getTemperature());

        pipe.setTemperature(1150);
        assertEquals(1000, pipe.getTemperature());

        pipe.setTemperature(640);
        assertEquals(640, pipe.getTemperature());
        pipe.setTemperature(1200);
        assertEquals(1000, pipe.getTemperature());
        assertSame(Blocks.STONE, world.getBlockState(pos).getBlock());
        assertSame(pipe, world.getTileEntity(pos));
        assertFalse(pipe.isInvalid());
    }

    @Test
    void syncsNetworkOnLoadAndUpdatesHandlersOnNetworkChange() {
        world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(2, 64, 2);
        TestConductor pipe = new TestConductor(1500, 100, 0.05f);
        world.putTile(pos, pipe);
        world.getWorldInfo().setWorldTotalTime(1L);
        WorldHNet worldHNet = WorldHNet.getWorldHNet(world);
        worldHNet.addNode(pos, pipe.getNodeData(), 0, 63, false);
        HeatNet firstNet = worldHNet.getNetFromPos(pos);
        firstNet.reportHeatSource(pos, 850);
        pipe.setTemperature(293);
        pipe.onLoad();
        assertEquals(850, pipe.getTemperature());

        IHeatable cap = pipe.getCapabilityInternal(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, EnumFacing.UP);
        IHeatable def = pipe.getCapabilityInternal(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, null);
        assertSame(firstNet, ((HeatNetHandler) cap).getNet());
        assertSame(firstNet, ((HeatNetHandler) def).getNet());

        worldHNet.removeNode(pos);
        worldHNet.addNode(pos, pipe.getNodeData(), 0, 63, false);
        IHeatable refreshed = pipe.getCapabilityInternal(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, EnumFacing.UP);
        assertNotSame(firstNet, ((HeatNetHandler) refreshed).getNet());
        assertSame(((HeatNetHandler) refreshed).getNet(), ((HeatNetHandler) def).getNet());
        assertEquals(293, pipe.getTemperature());
    }

    @Test
    void returnsDefaultCapabilityAndSkipsSyncOnClientWorld() {
        QueuedUnloadTestWorld client = new QueuedUnloadTestWorld(true);
        TestConductor clientPipe = new TestConductor(1000, 100, 0.05f);
        client.putTile(new BlockPos(2, 64, 2), clientPipe);
        clientPipe.onLoad();
        assertEquals(293, clientPipe.getTemperature());

        clientPipe.setTemperature(800);
        assertEquals(800, clientPipe.getTemperature());
        assertEquals(1, client.lightChecks);
        assertSame(IHeatable.DEFAULT,
                clientPipe.getCapabilityInternal(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, EnumFacing.UP));
    }
}
