package gregtech.common.pipelike.optical.net;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.pipenet.Node;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.OpticalCableProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.optical.tile.TileEntityOpticalPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(HeadlessMteTestExtension.class)
class OpticalPipeNetTest {

    private static Capability<IOpticalComputationProvider> prevCompCap;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCaps() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        prevCompCap = GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER;
        if (GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER == null) {
            Capability<IOpticalComputationProvider> cap = Mockito.mock(Capability.class);
            Mockito.when(cap.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
            GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER = cap;
        }
    }

    @AfterAll
    static void tearDownCaps() {
        GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER = prevCompCap;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void cachesPerKindAndFaceSkipsFailedAndClearsOnUpdates() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        ProbeOpticalPipeNet net = new ProbeOpticalPipeNet(WorldOpticalPipeNet.getWorldPipeNet(world));
        BlockPos p0 = new BlockPos(4, 64, 4);
        assertNull(net.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.DATA));
        wireSinglePipe(world, p0);

        OpticalRoutePath found = net.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION);
        assertNotNull(found);
        assertSame(found, net.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION));
        assertNull(net.getNetData(p0, EnumFacing.EAST, OpticalRoutePath.Kind.DATA));
        assertNull(net.getNetData(p0, EnumFacing.EAST, OpticalRoutePath.Kind.DATA));
        net.onNeighbourUpdate(p0);
        OpticalRoutePath afterNeighbour = net.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION);
        assertNotSame(found, afterNeighbour);
        net.onPipeConnectionsUpdate();
        OpticalRoutePath afterConn = net.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION);
        assertNotSame(afterNeighbour, afterConn);
        net.onChunkUnload();
        assertNotSame(afterConn, net.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION));
    }

    @Test
    void transferNodeDataClearsBothNetsAndWorldNetReusesSavedData() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WorldOpticalPipeNet worldNet = WorldOpticalPipeNet.getWorldPipeNet(world);
        ProbeOpticalPipeNet parent = new ProbeOpticalPipeNet(worldNet);
        ProbeOpticalPipeNet child = new ProbeOpticalPipeNet(worldNet);
        BlockPos p0 = new BlockPos(4, 64, 4);
        wireSinglePipe(world, p0);

        OpticalRoutePath parentBefore = parent.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION);
        OpticalRoutePath childBefore = child.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION);
        child.transfer(Collections.singletonMap(p0,
                new Node<>(OpticalCableProperties.DEFAULT, 0, Node.DEFAULT_MARK, false)), parent);

        assertSame(worldNet, WorldOpticalPipeNet.getWorldPipeNet(world));
        assertNotNull(worldNet.createNetInstance());
        assertEquals(1, child.getAllNodes().size());
        assertNotSame(childBefore, child.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION));
        assertNotSame(parentBefore, parent.getNetData(p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION));
    }

    @Test
    void readsDefaultsWhenNbtKeysAreMissingOrPartiallyPresent() {
        ProbeOpticalPipeNet net = new ProbeOpticalPipeNet(null);
        OpticalCableProperties empty = net.read(new NBTTagCompound());
        NBTTagCompound onlyCwut = new NBTTagCompound();
        onlyCwut.setInteger("MaxCWUt", 512);
        OpticalCableProperties partialCwut = net.read(onlyCwut);
        NBTTagCompound onlyDecay = new NBTTagCompound();
        onlyDecay.setInteger("DecayDistance", 24);
        OpticalCableProperties partialDecay = net.read(onlyDecay);

        assertEquals(OpticalCableProperties.DEFAULT, empty);
        assertEquals(512, partialCwut.getMaxCWUt());
        assertEquals(OpticalCableProperties.DEFAULT.getDecayDistance(), partialCwut.getDecayDistance());
        assertEquals(OpticalCableProperties.DEFAULT.getMaxCWUt(), partialDecay.getMaxCWUt());
        assertEquals(24, partialDecay.getDecayDistance());
    }

    @Property
    void nbtRoundTripPreservesArbitraryCableProperties(
            @ForAll @IntRange(min = 0, max = 65536) int maxCwut,
            @ForAll @IntRange(min = 1, max = 256) int decay) {
        ProbeOpticalPipeNet net = new ProbeOpticalPipeNet(null);
        OpticalCableProperties input = new OpticalCableProperties(maxCwut, decay);
        NBTTagCompound tag = new NBTTagCompound();

        net.write(input, tag);
        OpticalCableProperties output = net.read(tag);

        assertEquals(input, output);
        assertEquals(maxCwut, tag.getInteger("MaxCWUt"));
        assertEquals(decay, tag.getInteger("DecayDistance"));
    }

    private static void wireSinglePipe(LongDistanceTestWorld world, BlockPos p0) {
        world.putTile(p0, new StubOpticalPipe(new OpticalCableProperties(128, 4), EnumFacing.WEST, EnumFacing.EAST), true);
        world.putTile(p0.east(), new LongDistanceTestWorld.CapTile<>(
                GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER,
                Mockito.mock(IOpticalComputationProvider.class)), true);
    }

    private static final class ProbeOpticalPipeNet extends OpticalPipeNet {

        ProbeOpticalPipeNet(WorldOpticalPipeNet worldNet) { super(worldNet); }
        void write(OpticalCableProperties data, NBTTagCompound tag) { writeNodeData(data, tag); }
        OpticalCableProperties read(NBTTagCompound tag) { return readNodeData(tag); }
        void transfer(Map<BlockPos, Node<OpticalCableProperties>> nodes, OpticalPipeNet parent) {
            transferNodeData(nodes, parent);
        }
    }

    private static final class StubOpticalPipe extends TileEntityOpticalPipe {

        private final OpticalCableProperties props;
        private final int mask;

        StubOpticalPipe(OpticalCableProperties props, EnumFacing... sides) {
            this.props = props;
            int bits = 0;
            for (EnumFacing side : sides) bits |= 1 << side.getIndex();
            this.mask = bits;
        }

        @Override public OpticalCableProperties getOpticalProperties() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return (mask & (1 << side.getIndex())) != 0; }
    }
}
