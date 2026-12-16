package gregtech.common.pipelike.heat.tile;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IHeatable;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.heat.HeatConductorType;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.common.pipelike.heat.net.HeatNetHandler;
import gregtech.common.pipelike.heat.net.WorldHNet;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.world.WorldEvent;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class TileEntityHeatConductorTest {

    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private static Capability<IHeatable> prevHeatCap;
    private QueuedUnloadTestWorld world;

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

    @AfterEach
    void cleanupScheduler() {
        if (world != null) {
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Test
    void tracksMetadataPerTickTransferBudgetAndDataInfo() {
        world = new QueuedUnloadTestWorld();
        StubConductor pipe = new StubConductor(1000, 120, 0.05f);
        assertSame(HeatConductorType.class, pipe.getPipeTypeClass());
        assertFalse(pipe.supportsTicking());
        assertEquals(293, pipe.getDefaultTemp());
        assertEquals(293, pipe.getTemperature());
        assertEquals(0x8B0000, pipe.getDefaultPaintingColor());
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
    void clampsTemperatureWithinMarginExplodesAboveLimitAndHandlesSyncPackets() {
        world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(1, 64, 1);
        StubConductor pipe = new StubConductor(1000, 100, 0.05f);
        pipe.setTemperature(500);
        assertEquals(500, pipe.getTemperature());

        world.putTile(pos, pipe);
        pipe.setTemperature(100);
        assertEquals(293, pipe.getTemperature());

        pipe.setTemperature(1150);
        assertEquals(1000, pipe.getTemperature());
        pipe.setTemperature(1000);
        assertEquals(1000, pipe.getTemperature());

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(640);
        pipe.receiveCustomData(GregtechDataCodes.CONDUCTOR_TEMPERATURE, buf);
        assertEquals(640, pipe.getTemperature());

        PacketBuffer sameBuf = new PacketBuffer(Unpooled.buffer());
        sameBuf.writeVarInt(640);
        pipe.receiveCustomData(GregtechDataCodes.CONDUCTOR_TEMPERATURE, sameBuf);
        assertEquals(640, pipe.getTemperature());

        pipe.setTemperature(1200);
        assertEquals(Blocks.AIR, world.chunkAt(pos).getBlockState(pos).getBlock());
    }

    @Test
    void syncsNetworkOnLoadAndUpdatesHandlersOnNetworkChange() {
        world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(2, 64, 2);
        StubConductor pipe = new StubConductor(1500, 100, 0.05f);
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
        StubConductor clientPipe = new StubConductor(1000, 100, 0.05f);
        client.putTile(new BlockPos(2, 64, 2), clientPipe);
        clientPipe.onLoad();
        assertEquals(293, clientPipe.getTemperature());
        assertSame(IHeatable.DEFAULT,
                clientPipe.getCapabilityInternal(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, EnumFacing.UP));
    }

    private static final class StubConductor extends TileEntityHeatConductor {

        private final HeatConductorProperties props;

        private StubConductor(int maxTemp, int transfer, float loss) {
            this.props = new HeatConductorProperties(maxTemp, transfer, loss);
        }

        @Override public HeatConductorProperties getNodeData() { return props; }
    }
}
