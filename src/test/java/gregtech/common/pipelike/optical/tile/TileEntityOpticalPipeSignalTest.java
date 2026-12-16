package gregtech.common.pipelike.optical.tile;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.OpticalCableProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(HeadlessMteTestExtension.class)
class TileEntityOpticalPipeSignalTest {

    private static Capability<IOpticalComputationProvider> prevCompCap;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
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
    static void tearDownCap() {
        GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER = prevCompCap;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void multiBlockBentSpanComputesSignalStrengthFromNearestEndpoint() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        OpticalCableProperties props = new OpticalCableProperties(128, 8);
        BlockPos p0 = new BlockPos(4, 64, 4);
        BlockPos p1 = p0.east();
        BlockPos p2 = p1.south();

        SignalOpticalPipe pipe0 = placePipe(world, p0, props, EnumFacing.WEST, EnumFacing.EAST);
        SignalOpticalPipe pipe1 = placePipe(world, p1, props, EnumFacing.WEST, EnumFacing.SOUTH);
        SignalOpticalPipe pipe2 = placePipe(world, p2, props, EnumFacing.NORTH, EnumFacing.SOUTH);
        placeMachine(world, p0.west());
        placeMachine(world, p2.south());

        assertEquals(props.getSignalStrength(1), pipe0.getSignalStrength(), 1e-9);
        assertEquals(props.getSignalStrength(2), pipe1.getSignalStrength(), 1e-9);
        assertEquals(props.getSignalStrength(1), pipe2.getSignalStrength(), 1e-9);
    }

    @Test
    void totalSpanExceedingDecayDistanceReturnsZeroEvenAtMiddleCable() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        OpticalCableProperties props = new OpticalCableProperties(128, 4);
        BlockPos start = new BlockPos(2, 64, 4);

        SignalOpticalPipe[] pipes = new SignalOpticalPipe[5];
        for (int i = 0; i < 5; i++) {
            pipes[i] = placePipe(world, start.east(i), props, EnumFacing.WEST, EnumFacing.EAST);
        }
        placeMachine(world, start.west());
        placeMachine(world, start.east(5));

        assertEquals(0.0d, pipes[2].getSignalStrength(), 1e-9);
    }

    @Test
    void returnsZeroForBranchingDeadEndOrUnloadedEndpoints() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        OpticalCableProperties props = new OpticalCableProperties(128, 8);
        BlockPos p0 = new BlockPos(4, 64, 4);

        SignalOpticalPipe threeWay = placePipe(world, p0, props, EnumFacing.WEST, EnumFacing.EAST, EnumFacing.NORTH);
        assertEquals(0.0d, threeWay.getSignalStrength(), 1e-9);

        SignalOpticalPipe single = placePipe(world, p0.up(), props, EnumFacing.WEST);
        assertEquals(0.0d, single.getSignalStrength(), 1e-9);

        BlockPos edge = new BlockPos(15, 64, 4);
        SignalOpticalPipe atEdge = placePipe(world, edge, props, EnumFacing.WEST, EnumFacing.EAST);
        placeMachine(world, edge.west());
        assertEquals(0.0d, atEdge.getSignalStrength(), 1e-9);
    }

    private static SignalOpticalPipe placePipe(LongDistanceTestWorld world, BlockPos pos, OpticalCableProperties props,
                                               EnumFacing... sides) {
        int mask = 0;
        for (EnumFacing side : sides) mask |= 1 << side.getIndex();
        SignalOpticalPipe pipe = new SignalOpticalPipe(props, mask);
        world.putTile(pos, pipe, true);
        return pipe;
    }

    private static void placeMachine(LongDistanceTestWorld world, BlockPos pos) {
        world.putTile(pos, new LongDistanceTestWorld.CapTile<>(
                GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER,
                Mockito.mock(IOpticalComputationProvider.class)), true);
    }

    private static final class SignalOpticalPipe extends TileEntityOpticalPipe {

        private final OpticalCableProperties props;
        private final int mask;

        SignalOpticalPipe(OpticalCableProperties props, int mask) { this.props = props; this.mask = mask; }
        @Override public OpticalCableProperties getOpticalProperties() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return (mask & (1 << side.getIndex())) != 0; }
    }
}
