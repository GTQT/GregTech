package gregtech.common.pipelike.heat.net;

import gregtech.api.GregTechAPI;
import gregtech.api.pipenet.Node;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

@ExtendWith(HeadlessMteTestExtension.class)
class HeatNetLifecycleEdgeTest {

    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private QueuedUnloadTestWorld world;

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

    @AfterEach
    void cleanupScheduler() {
        if (world != null) {
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Test
    void enforcesTwentyTickFluxAndTimeoutBoundariesAndStopsExpiredTask() {
        HeatNet net = buildThreeNodeNet();
        BlockPos p0 = new BlockPos(0, 64, 0);
        world.getWorldInfo().setWorldTotalTime(10L);
        net.reportHeatSource(p0, 900);
        net.addHeatInput(300L);
        tickServer();
        assertEquals(0L, net.getLastHeatInputPerSec());

        world.getWorldInfo().setWorldTotalTime(29L);
        tickServer();
        assertEquals(0L, net.getLastHeatInputPerSec());
        assertEquals(900, net.getNetworkTemperature());

        world.getWorldInfo().setWorldTotalTime(30L);
        tickServer();
        assertEquals(300L, net.getLastHeatInputPerSec());
        assertEquals(900, net.getNetworkTemperature());

        world.getWorldInfo().setWorldTotalTime(31L);
        tickServer();
        assertEquals(HeatNet.AMBIENT_TEMPERATURE, net.getNetworkTemperature());
        net.addHeatInput(777L);
        world.getWorldInfo().setWorldTotalTime(55L);
        tickServer();
        assertEquals(300L, net.getLastHeatInputPerSec());
    }

    @Test
    void handlesColdSplitCacheClearingSplitChildExpiryAndOrphanTransfer() {
        WorldHNet worldHNet = buildTwoNodeNet();
        BlockPos p0 = new BlockPos(0, 64, 0);
        BlockPos p1 = new BlockPos(1, 64, 0);
        worldHNet.updateBlockedConnections(p0, EnumFacing.EAST, true);
        worldHNet.updateBlockedConnections(p0, EnumFacing.EAST, false);
        HeatNet joined = worldHNet.getNetFromPos(p0);
        List<HeatRoutePath> cached = joined.getNetData(p0);
        world.getWorldInfo().setWorldTotalTime(5L);
        joined.reportHeatSource(p0, 1000);

        worldHNet.updateBlockedConnections(p0, EnumFacing.EAST, true);
        HeatNet splitChild = worldHNet.getNetFromPos(p0);
        assertNotSame(cached, joined.getNetData(p1));
        assertEquals(1000, splitChild.getNetworkTemperature());

        world.getWorldInfo().setWorldTotalTime(26L);
        tickServer();
        assertEquals(HeatNet.AMBIENT_TEMPERATURE, splitChild.getNetworkTemperature());

        splitChild.reportHeatSource(p0, 950);
        HeatNet orphan = new HeatNet(new WorldHNet("orphan"));
        Node<HeatConductorProperties> node = new Node<>(new HeatConductorProperties(2000, 100, 0.02f), 63, 0, false);
        orphan.transferNodeData(Collections.singletonMap(p0, node), splitChild);
        assertEquals(950, orphan.getNetworkTemperature());
    }

    @Test
    void stopsTickingWhenWorldTimeIsNegativeOrNetInvalidated() {
        world = new QueuedUnloadTestWorld();
        BlockPos p0 = new BlockPos(0, 64, 0);
        WorldHNet worldHNet = WorldHNet.getWorldHNet(world);
        worldHNet.addNode(p0, new HeatConductorProperties(1200, 64, 0.05f), 0, 63, false);
        HeatNet net = worldHNet.getNetFromPos(p0);
        world.getWorldInfo().setWorldTotalTime(10L);
        net.reportHeatSource(p0, 800);
        net.addHeatInput(100L);
        world.getWorldInfo().setWorldTotalTime(-1L);
        tickServer();
        world.getWorldInfo().setWorldTotalTime(40L);
        tickServer();
        assertEquals(0L, net.getLastHeatInputPerSec());

        net.reportHeatSource(p0, 800);
        net.addHeatInput(200L);
        worldHNet.removeNode(p0);
        tickServer();
        world.getWorldInfo().setWorldTotalTime(70L);
        tickServer();
        assertEquals(0L, net.getLastHeatInputPerSec());
    }

    private HeatNet buildThreeNodeNet() {
        world = new QueuedUnloadTestWorld();
        BlockPos p0 = new BlockPos(0, 64, 0);
        BlockPos p1 = new BlockPos(1, 64, 0);
        StubConductor c0 = new StubConductor(2000, 100, 0.02f);
        StubConductor invalidPipe = new StubConductor(2000, 100, 0.02f);
        world.putTile(p0, c0);
        world.putTile(p1, invalidPipe);
        invalidPipe.invalidate();
        WorldHNet worldHNet = WorldHNet.getWorldHNet(world);
        worldHNet.addNode(p0, c0.getNodeData(), 0, 63, false);
        worldHNet.addNode(p1, c0.getNodeData(), 0, 63, false);
        worldHNet.addNode(new BlockPos(2, 64, 0), c0.getNodeData(), 0, 63, false);
        return worldHNet.getNetFromPos(p0);
    }

    private WorldHNet buildTwoNodeNet() {
        world = new QueuedUnloadTestWorld();
        BlockPos p0 = new BlockPos(0, 64, 0);
        BlockPos p1 = new BlockPos(1, 64, 0);
        StubConductor c0 = new StubConductor(2000, 100, 0.02f);
        StubConductor c1 = new StubConductor(2000, 100, 0.02f);
        world.putTile(p0, c0);
        world.putTile(p1, c1);
        WorldHNet worldHNet = WorldHNet.getWorldHNet(world);
        worldHNet.addNode(p0, c0.getNodeData(), 0, 63, false);
        worldHNet.addNode(p1, c1.getNodeData(), 0, 63, false);
        return worldHNet;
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
