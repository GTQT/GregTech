package gregtech.common.pipelike.heat.net;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class HeatNetTest {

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
    void worldHNetReusesSavedInstanceAndRoundTripsNodeProperties() {
        world = new QueuedUnloadTestWorld();
        WorldHNet first = WorldHNet.getWorldHNet(world);
        assertSame(first, WorldHNet.getWorldHNet(world));

        HeatNet net = first.createNetInstance();
        HeatConductorProperties original = new HeatConductorProperties(1600, 250, 0.04f);
        NBTTagCompound tag = new NBTTagCompound();
        net.writeNodeData(original, tag);
        HeatConductorProperties restored = net.readNodeData(tag);

        assertEquals(1600, restored.getMaxTemperature());
        assertEquals(250, restored.getHeatTransfer());
        assertEquals(0.04f, restored.getHeatLossPerBlock(), 1e-6f);
    }

    @Test
    void broadcastsToLoadedPipesSkipsUnloadedAndExpiresAfterTimeout() {
        HeatNet net = buildBorderNet();
        BlockPos loadedPos = new BlockPos(15, 64, 0);
        StubConductor loaded = (StubConductor) world.getTileEntity(loadedPos);
        world.getWorldInfo().setWorldTotalTime(10L);
        net.reportHeatSource(loadedPos, HeatNet.AMBIENT_TEMPERATURE);

        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(loadedPos);
        net.reportHeatSource(mutable, 900);
        mutable.setPos(9, 9, 9);
        assertEquals(900, loaded.getTemperature());
        assertFalse(world.serverChunks.chunkExists(1, 0));

        net.reportHeatSource(loadedPos, 700);
        net.addHeatInput(500L);
        net.addHeatInput(0L);
        net.addHeatOutput(450L);
        net.addHeatOutput(-1L);
        tickServer();
        assertEquals(700, net.getNetworkTemperature());
        world.getWorldInfo().setWorldTotalTime(30L);
        tickServer();
        assertEquals(500L, net.getLastHeatInputPerSec());
        assertEquals(450L, net.getLastHeatOutputPerSec());
        world.getWorldInfo().setWorldTotalTime(31L);
        tickServer();
        assertEquals(HeatNet.AMBIENT_TEMPERATURE, net.getNetworkTemperature());
    }

    private HeatNet buildBorderNet() {
        world = new QueuedUnloadTestWorld();
        BlockPos loadedPos = new BlockPos(15, 64, 0);
        StubConductor loaded = new StubConductor(2000, 100, 0.02f);
        world.putTile(loadedPos, loaded);
        WorldHNet worldHNet = WorldHNet.getWorldHNet(world);
        worldHNet.addNode(loadedPos, loaded.getNodeData(), 0, 63, false);
        worldHNet.addNode(new BlockPos(16, 64, 0), loaded.getNodeData(), 0, 63, false);
        return worldHNet.getNetFromPos(loadedPos);
    }

    @Test
    void splitAndMergeMoveHeatSourcesInCorrectDirection() {
        world = new QueuedUnloadTestWorld();
        BlockPos pA = new BlockPos(0, 64, 0);
        BlockPos pB = new BlockPos(1, 64, 0);
        StubConductor cA = new StubConductor(2000, 100, 0.02f);
        StubConductor cB = new StubConductor(2000, 100, 0.02f);
        world.putTile(pA, cA);
        world.putTile(pB, cB);
        WorldHNet worldHNet = WorldHNet.getWorldHNet(world);
        worldHNet.addNode(pA, cA.getNodeData(), 0, 63, false);
        worldHNet.addNode(pB, cB.getNodeData(), 0, 63, false);
        world.getWorldInfo().setWorldTotalTime(5L);
        worldHNet.getNetFromPos(pA).reportHeatSource(pA, 1100);

        worldHNet.updateBlockedConnections(pA, EnumFacing.EAST, true);
        HeatNet netA = worldHNet.getNetFromPos(pA);
        HeatNet netB = worldHNet.getNetFromPos(pB);
        assertNotSame(netA, netB);
        assertEquals(1100, netA.getNetworkTemperature());
        assertEquals(HeatNet.AMBIENT_TEMPERATURE, netB.getNetworkTemperature());
        assertEquals(HeatNet.AMBIENT_TEMPERATURE, cB.getTemperature());

        netB.reportHeatSource(pB, 800);
        worldHNet.updateBlockedConnections(pA, EnumFacing.EAST, false);
        assertEquals(1100, worldHNet.getNetFromPos(pA).getNetworkTemperature());
    }

    @Test
    void ignoresNullOrClientWorldAndStopsTaskWhenInvalidated() {
        HeatNet orphan = new HeatNet(new WorldHNet("orphan"));
        orphan.reportHeatSource(BlockPos.ORIGIN, 900);
        assertEquals(HeatNet.AMBIENT_TEMPERATURE, orphan.getNetworkTemperature());

        QueuedUnloadTestWorld client = new QueuedUnloadTestWorld(true);
        HeatNet clientNet = WorldHNet.getWorldHNet(client).createNetInstance();
        clientNet.reportHeatSource(BlockPos.ORIGIN, 900);
        assertEquals(900, clientNet.getNetworkTemperature());

        world = new QueuedUnloadTestWorld();
        WorldHNet worldHNet = WorldHNet.getWorldHNet(world);
        worldHNet.addNode(BlockPos.ORIGIN, new HeatConductorProperties(1200, 64, 0.05f), 0, 63, false);
        HeatNet serverNet = worldHNet.getNetFromPos(BlockPos.ORIGIN);
        world.getWorldInfo().setWorldTotalTime(1L);
        serverNet.reportHeatSource(BlockPos.ORIGIN, 800);
        worldHNet.removeNode(BlockPos.ORIGIN);
        assertFalse(serverNet.isValid());
        tickServer();
    }

    private void tickServer() {
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
    }

    private static final class StubConductor extends TileEntityHeatConductor {

        private final HeatConductorProperties props;

        private StubConductor(int maxTemp, int transfer, float loss) {
            this.props = new HeatConductorProperties(maxTemp, transfer, loss);
        }

        @Override public HeatConductorProperties getNodeData() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return true; }
    }
}
