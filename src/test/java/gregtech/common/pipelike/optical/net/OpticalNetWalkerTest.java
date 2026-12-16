package gregtech.common.pipelike.optical.net;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IDataAccessHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.capability.IOpticalDataAccessHatch;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.OpticalCableProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.optical.tile.TileEntityOpticalPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(HeadlessMteTestExtension.class)
class OpticalNetWalkerTest {

    private static Capability<IDataAccessHatch> prevDataCap;
    private static Capability<IOpticalComputationProvider> prevCompCap;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCaps() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        prevDataCap = GregtechTileCapabilities.CAPABILITY_DATA_ACCESS;
        prevCompCap = GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER;
        if (GregtechTileCapabilities.CAPABILITY_DATA_ACCESS == null) {
            Capability<IDataAccessHatch> c = Mockito.mock(Capability.class);
            Mockito.when(c.cast(Mockito.any())).thenAnswer(i -> i.getArgument(0));
            GregtechTileCapabilities.CAPABILITY_DATA_ACCESS = c;
        }
        if (GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER == null) {
            Capability<IOpticalComputationProvider> c = Mockito.mock(Capability.class);
            Mockito.when(c.cast(Mockito.any())).thenAnswer(i -> i.getArgument(0));
            GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER = c;
        }
    }

    @AfterAll
    static void tearDownCaps() {
        GregtechTileCapabilities.CAPABILITY_DATA_ACCESS = prevDataCap;
        GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER = prevCompCap;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void returnsFailedMarkerForUnloadedNonPipeOrUnloadedNeighborWithoutRoute() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos p0 = new BlockPos(4, 64, 4);
        assertSame(OpticalNetWalker.FAILED_MARKER,
                OpticalNetWalker.createNetData(world, p0, EnumFacing.WEST, OpticalRoutePath.Kind.DATA));
        world.putTile(p0, new TileEntity() {}, true);
        assertSame(OpticalNetWalker.FAILED_MARKER,
                OpticalNetWalker.createNetData(world, p0, EnumFacing.WEST, OpticalRoutePath.Kind.DATA));
        BlockPos edge = new BlockPos(15, 64, 4);
        placePipe(world, edge, new OpticalCableProperties(128, 8), EnumFacing.WEST, EnumFacing.EAST);
        assertSame(OpticalNetWalker.FAILED_MARKER,
                OpticalNetWalker.createNetData(world, edge, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION));
    }

    @Test
    void dualCapabilityEndpointHonorsRequestedKindAndFallsBackWhenOnlyOtherExists() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos p0 = new BlockPos(4, 64, 4);
        OpticalCableProperties props = new OpticalCableProperties(128, 8);
        placePipe(world, p0, props, EnumFacing.WEST, EnumFacing.EAST);
        world.putTile(p0.west(), new DualCapTile(true, true), true);
        world.putTile(p0.east(), new DualCapTile(true, true), true);

        OpticalRoutePath compRoute = OpticalNetWalker.createNetData(world, p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION);
        OpticalRoutePath dataRoute = OpticalNetWalker.createNetData(world, p0, EnumFacing.WEST, OpticalRoutePath.Kind.DATA);
        assertEquals(OpticalRoutePath.Kind.COMPUTATION, compRoute.getKind());
        assertEquals(OpticalRoutePath.Kind.DATA, dataRoute.getKind());
        assertEquals(EnumFacing.EAST, compRoute.getTargetFacing());

        world.putTile(p0.east(), new DualCapTile(true, false), true);
        placePipe(world, p0, props, EnumFacing.WEST, EnumFacing.EAST);
        assertEquals(OpticalRoutePath.Kind.DATA,
                OpticalNetWalker.createNetData(world, p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION).getKind());
        world.putTile(p0.east(), new DualCapTile(false, true), true);
        placePipe(world, p0, props, EnumFacing.WEST, EnumFacing.EAST);
        assertEquals(OpticalRoutePath.Kind.COMPUTATION,
                OpticalNetWalker.createNetData(world, p0, EnumFacing.WEST, OpticalRoutePath.Kind.DATA).getKind());
    }

    @Test
    void branchesViaSubWalkersAndStopsBeforeForbiddenChunkOnPrimaryOrFallbackMatch() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        OpticalCableProperties props = new OpticalCableProperties(128, 6);
        BlockPos p0 = new BlockPos(4, 64, 4);
        placePipe(world, p0, props, EnumFacing.WEST, EnumFacing.NORTH, EnumFacing.SOUTH);
        placePipe(world, p0.north(), props, EnumFacing.SOUTH, EnumFacing.NORTH);
        placePipe(world, p0.south(), props, EnumFacing.NORTH, EnumFacing.SOUTH);
        world.putTile(p0.north(2), new TileEntity() {}, true);
        world.putTile(p0.south(2), new DualCapTile(false, true), true);
        OpticalRoutePath route = OpticalNetWalker.createNetData(world, p0, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION);
        assertNotNull(route);
        assertEquals(2, route.getDistance());
        assertEquals(EnumFacing.SOUTH, route.getTargetFacing());

        BlockPos pStop = new BlockPos(14, 64, 4);
        placePipe(world, pStop, props, EnumFacing.WEST, EnumFacing.EAST, EnumFacing.NORTH);
        placePipe(world, pStop.east(), props, EnumFacing.WEST, EnumFacing.EAST);
        world.putTile(pStop.west(), new DualCapTile(true, false), true);
        world.chunkAt(new BlockPos(16, 64, 4), true);
        world.forbidGetTileEntityInChunk(new BlockPos(16, 64, 4));
        assertEquals(OpticalRoutePath.Kind.DATA,
                OpticalNetWalker.createNetData(world, pStop, EnumFacing.NORTH, OpticalRoutePath.Kind.DATA).getKind());
        assertEquals(OpticalRoutePath.Kind.DATA,
                OpticalNetWalker.createNetData(world, pStop, EnumFacing.NORTH, OpticalRoutePath.Kind.COMPUTATION).getKind());
    }

    @Property(tries = 60)
    void bentOpticalSpanResolvesIfAndOnlyIfLengthWithinDecayDistance(
            @ForAll @IntRange(min = 1, max = 5) int legA,
            @ForAll @IntRange(min = 0, max = 5) int legB,
            @ForAll @IntRange(min = 1, max = 10) int decay) {
        setUpCaps();
        try {
            LongDistanceTestWorld world = new LongDistanceTestWorld(false);
            OpticalCableProperties props = new OpticalCableProperties(128, decay);
            BlockPos start = new BlockPos(2, 64, 2);
            for (int i = 0; i < legA; i++) {
                placePipe(world, start.east(i), props, EnumFacing.WEST, (i == legA - 1 && legB > 0) ? EnumFacing.SOUTH : EnumFacing.EAST);
            }
            BlockPos corner = start.east(legA - 1);
            for (int j = 1; j <= legB; j++) placePipe(world, corner.south(j), props, EnumFacing.NORTH, EnumFacing.SOUTH);
            world.putTile(legB > 0 ? corner.south(legB + 1) : start.east(legA), new DualCapTile(false, true), true);
            OpticalRoutePath route = OpticalNetWalker.createNetData(world, start, EnumFacing.WEST, OpticalRoutePath.Kind.COMPUTATION);
            if (legA + legB <= decay) {
                assertNotNull(route);
                assertEquals(legA + legB, route.getDistance());
            } else {
                assertNull(route);
            }
        } finally {
            tearDownCaps();
        }
    }

    private static void placePipe(LongDistanceTestWorld world, BlockPos pos, OpticalCableProperties props, EnumFacing... sides) {
        int mask = 0;
        for (EnumFacing side : sides) mask |= 1 << side.getIndex();
        world.putTile(pos, new WalkOpticalPipe(props, mask), true);
    }

    private static final class WalkOpticalPipe extends TileEntityOpticalPipe {
        private final OpticalCableProperties props;
        private final int mask;
        WalkOpticalPipe(OpticalCableProperties props, int mask) { this.props = props; this.mask = mask; }
        @Override public OpticalCableProperties getOpticalProperties() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return (mask & (1 << side.getIndex())) != 0; }
    }

    private static final class DualCapTile extends TileEntity {
        private final boolean hasData, hasComp;
        DualCapTile(boolean hasData, boolean hasComp) { this.hasData = hasData; this.hasComp = hasComp; }
        @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) {
            return (hasData && c == GregtechTileCapabilities.CAPABILITY_DATA_ACCESS) ||
                    (hasComp && c == GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER);
        }
        @Override public @Nullable <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) {
            if (hasData && c == GregtechTileCapabilities.CAPABILITY_DATA_ACCESS)
                return GregtechTileCapabilities.CAPABILITY_DATA_ACCESS.cast(Mockito.mock(IOpticalDataAccessHatch.class));
            return (hasComp && c == GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER)
                    ? GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER.cast(Mockito.mock(IOpticalComputationProvider.class)) : null;
        }
    }
}
