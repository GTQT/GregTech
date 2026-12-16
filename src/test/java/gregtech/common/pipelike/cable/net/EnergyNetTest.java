package gregtech.common.pipelike.cable.net;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.pipenet.Node;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.cable.tile.TileEntityCable;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyNetTest {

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
    void worldENetReusesSavedInstanceAndRoundTripsNodeProperties() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        WorldENet first = WorldENet.getWorldENet(world);
        assertSame(first, WorldENet.getWorldENet(world));

        EnergyNet net = first.createNetInstance();
        WireProperties original = new WireProperties(2048L, 8, 3);
        NBTTagCompound tag = new NBTTagCompound();
        net.writeNodeData(original, tag);
        WireProperties restored = net.readNodeData(tag);
        assertEquals(2048L, restored.getVoltage());
        assertEquals(8, restored.getAmperage());
        assertEquals(3, restored.getLossPerBlock());
    }

    @Test
    void rollsFluxWindowAfterTwentyTicksOnInputOrOutputQuery() {
        QueuedUnloadTestWorld server = new QueuedUnloadTestWorld(false);
        EnergyNet net = WorldENet.getWorldENet(server).createNetInstance();
        server.getWorldInfo().setWorldTotalTime(10L);
        net.addEnergyFluxPerSec(400L, 360L);
        assertEquals(0L, net.getEnergyFluxInputPerSec());

        server.getWorldInfo().setWorldTotalTime(29L);
        assertEquals(0L, net.getEnergyFluxOutputPerSec());

        server.getWorldInfo().setWorldTotalTime(30L);
        assertEquals(360L, net.getEnergyFluxOutputPerSec());
        assertEquals(400L, net.getEnergyFluxPerSec());

        server.getWorldInfo().setWorldTotalTime(50L);
        net.addEnergyFluxPerSec(100L, 80L);
        assertEquals(80L, net.getEnergyFluxOutputPerSec());
        server.getWorldInfo().setWorldTotalTime(70L);
        assertEquals(0L, net.getEnergyFluxOutputPerSec());
    }

    @Test
    void handlesClearCacheClientWorldAndNullWorldFluxQueries() {
        QueuedUnloadTestWorld server = new QueuedUnloadTestWorld(false);
        EnergyNet net = WorldENet.getWorldENet(server).createNetInstance();
        net.addEnergyFluxPerSec(250L);
        net.clearCache();
        assertEquals(250L, net.getEnergyFluxInputPerSec());
        assertEquals(250L, net.getEnergyFluxOutputPerSec());

        QueuedUnloadTestWorld client = new QueuedUnloadTestWorld(true);
        EnergyNet clientNet = WorldENet.getWorldENet(client).createNetInstance();
        clientNet.addEnergyFluxPerSec(100L);
        assertEquals(0L, clientNet.getEnergyFluxInputPerSec());

        EnergyNet orphan = new EnergyNet(new WorldENet("orphan"));
        orphan.addEnergyFluxPerSec(80L);
        orphan.clearCache();
        assertEquals(80L, orphan.getEnergyFluxInputPerSec());
    }

    @Test
    void sortsCachesAndInvalidatesNetDataAcrossLifecycleHooks() {
        QueuedUnloadTestWorld world = buildTwoSinkWorld();
        BlockPos p0 = new BlockPos(2, 64, 2);
        WorldENet worldENet = WorldENet.getWorldENet(world);
        EnergyNet net = worldENet.createNetInstance();
        assertTrue(net.getNetData(new BlockPos(9, 64, 9)).isEmpty());
        List<EnergyRoutePath> first = net.getNetData(new BlockPos.MutableBlockPos(p0));
        assertEquals(2, first.size());
        assertEquals(1, first.get(0).getDistance());
        assertEquals(2, first.get(1).getDistance());
        assertSame(first, net.getNetData(p0));
        net.onNeighbourUpdate(p0);
        List<EnergyRoutePath> afterNeighbour = net.getNetData(p0);
        assertNotSame(first, afterNeighbour);
        net.onPipeConnectionsUpdate();
        List<EnergyRoutePath> afterConn = net.getNetData(p0);
        assertNotSame(afterNeighbour, afterConn);
        net.onChunkUnload();
        List<EnergyRoutePath> afterUnload = net.getNetData(p0);
        assertNotSame(afterConn, afterUnload);

        EnergyNet child = worldENet.createNetInstance();
        List<EnergyRoutePath> childBefore = child.getNetData(p0);
        child.transferNodeData(Collections.singletonMap(p0,
                new Node<>(new WireProperties(32L, 1, 1), 63, Node.DEFAULT_MARK, false)), net);
        assertTrue(child.containsNode(p0));
        assertNotSame(childBefore, child.getNetData(p0));
        assertNotSame(afterUnload, net.getNetData(p0));
    }

    private static QueuedUnloadTestWorld buildTwoSinkWorld() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        world.putTile(new BlockPos(2, 64, 2), new TestCable(1, EnumFacing.EAST, EnumFacing.WEST));
        world.putTile(new BlockPos(3, 64, 2), new TestCable(1, EnumFacing.WEST, EnumFacing.EAST));
        world.putTile(new BlockPos(1, 64, 2), new SinkTile(EnumFacing.EAST));
        world.putTile(new BlockPos(4, 64, 2), new SinkTile(EnumFacing.WEST));
        return world;
    }

    private static final class TestCable extends TileEntityCable {

        private final WireProperties props;
        private final int mask;

        private TestCable(int loss, EnumFacing... sides) {
            this.props = new WireProperties(128L, 4, loss);
            int bits = 0;
            for (EnumFacing side : sides) bits |= 1 << side.getIndex();
            this.mask = bits;
        }

        @Override public WireProperties getNodeData() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return (mask & (1 << side.getIndex())) != 0; }
    }

    private static final class SinkTile extends TileEntity {

        private final EnumFacing acceptedSide;
        private final IEnergyContainer container = mock(IEnergyContainer.class);

        private SinkTile(EnumFacing acceptedSide) {
            this.acceptedSide = acceptedSide;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> cap, EnumFacing facing) {
            return cap == GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER && facing == acceptedSide ? (T) container : null;
        }
    }
}
