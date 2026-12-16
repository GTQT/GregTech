package gregtech.common.pipelike.cable.tile;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.cable.Insulation;
import gregtech.common.pipelike.cable.net.EnergyNetHandler;
import gregtech.common.pipelike.cable.net.WorldENet;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class TileEntityCableTest {

    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private static Capability<IEnergyContainer> prevEnergyCap;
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

    @AfterEach
    void cleanupScheduler() {
        if (world != null) {
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Test
    void tracksAmperageVoltageCountersMetadataAndDataInfo() {
        world = new QueuedUnloadTestWorld();
        StubCable cable = new StubCable(new WireProperties(128L, 2, 1), 1 << EnumFacing.NORTH.getIndex());
        assertEquals(0L, cable.getWorldTime());
        assertSame(Insulation.class, cable.getPipeTypeClass());
        assertFalse(cable.supportsTicking() || cable.canHaveBlockedFaces());
        assertEquals(293, cable.getDefaultTemp());
        assertEquals(3000, cable.getMeltTemp());
        assertEquals(0x404040, cable.getDefaultPaintingColor());

        world.putTile(new BlockPos(0, 64, 0), cable);
        world.getWorldInfo().setWorldTotalTime(5L);
        assertEquals(5L, cable.getWorldTime());
        assertFalse(cable.incrementAmperage(2L, 128L));
        assertEquals(128L, cable.getCurrentMaxVoltage());
        assertTrue(cable.getAverageVoltage() > 0.0 && cable.getAverageAmperage() > 0.0);
        assertTrue(cable.incrementAmperage(1L, 64L));
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(333, cable.getTemperature());
        assertEquals(2, cable.getPipeBoxes().size());
        assertEquals(2, cable.getDataInfo().size());

        TileEntityCableTickable tickable = new TileEntityCableTickable();
        world.putTile(new BlockPos(5, 64, 5), tickable);
        assertTrue(tickable.supportsTicking());
        tickable.update();
    }

    @Test
    void schedulesTemperatureTickCoolsBackToAmbientAndMeltsAtMeltTemp() {
        world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(1, 64, 1);
        world.putState(pos.down(), Blocks.STONE.getDefaultState());
        StubCable cable = new StubCable(new WireProperties(32L, 1, 1), 0);
        world.putTile(pos, cable);

        cable.applyHeat(20);
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(313, cable.getTemperature());
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertTrue(cable.getTemperature() < 313);

        for (int i = 0; i < 40; i++) {
            TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        }
        assertEquals(293, cable.getTemperature());

        cable.applyHeat(3000);
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(Blocks.FIRE, world.chunkAt(pos).getBlockState(pos).getBlock());
    }

    @Test
    void refreshesCapabilityNetworkAndHandlesClientCapability() {
        world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(2, 64, 2);
        StubCable cable = new StubCable(new WireProperties(128L, 2, 1), 63);
        world.putTile(pos, cable);
        WorldENet worldENet = WorldENet.getWorldENet(world);
        worldENet.addNode(pos, cable.getNodeData(), 0, 63, false);

        IEnergyContainer cap = cable.getCapabilityInternal(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.UP);
        IEnergyContainer def = cable.getCapabilityInternal(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null);
        Object firstNet = ((EnergyNetHandler) cap).getNet();
        assertNotNull(firstNet);
        assertSame(firstNet, ((EnergyNetHandler) def).getNet());

        worldENet.removeNode(pos);
        worldENet.addNode(pos, cable.getNodeData(), 0, 63, false);
        IEnergyContainer refreshed = cable.getCapabilityInternal(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.UP);
        assertNotSame(firstNet, ((EnergyNetHandler) refreshed).getNet());
        assertSame(((EnergyNetHandler) refreshed).getNet(), ((EnergyNetHandler) def).getNet());

        QueuedUnloadTestWorld client = new QueuedUnloadTestWorld(true);
        StubCable clientCable = new StubCable(new WireProperties(32L, 1, 1), 0);
        client.putTile(pos, clientCable);
        assertSame(IEnergyContainer.DEFAULT,
                clientCable.getCapabilityInternal(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.UP));
    }

    @Test
    void handlesCustomTemperaturePacketAndStopsTickingOnInvalidate() {
        world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(2, 64, 2);
        StubCable cable = new StubCable(new WireProperties(128L, 2, 1), 63);
        world.putTile(pos, cable);

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(450);
        cable.receiveCustomData(GregtechDataCodes.CABLE_TEMPERATURE, buf);
        assertEquals(450, cable.getTemperature());
        assertEquals(6, cable.getPipeBoxes().size());

        cable.invalidate();
        cable.applyHeat(50);
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(450, cable.getTemperature());
    }

    private static final class StubCable extends TileEntityCable {

        private final WireProperties props;
        private final int connections;

        private StubCable(WireProperties props, int connections) {
            this.props = props;
            this.connections = connections;
        }

        @Override public WireProperties getNodeData() { return props; }
        @Override public int getConnections() { return connections; }
        @Override public boolean isConnected(EnumFacing side) { return (connections & (1 << side.getIndex())) != 0; }
    }
}
