package gregtech.api.pipenet.longdist;

import gregtech.api.modules.IModuleManager;
import gregtech.common.pipelike.fluidpipe.longdistance.LDFluidPipeType;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BlockLongDistancePipePlacementTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void placePipeGuardsUnavailableBoundaryChunksFiltersEndpointSidesAndDeduplicatesLoops() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("place_pipe");
        BlockPos edgePos = new BlockPos(15, 64, 0);
        AtomicBoolean readUnavailable = new AtomicBoolean(false);
        Map<BlockPos, ILDNetworkPart> parts = new HashMap<>();
        Map<BlockPos, ILDEndpoint> endpoints = new HashMap<>();
        BlockLongDistancePipe.PlacementAccess access = createAccess(
                data, pos -> (pos.getX() >> 4) == 0, readUnavailable, parts, endpoints);

        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, edgePos, access);
        assertFalse(readUnavailable.get());
        LongDistanceNetwork net1 = data.getNetwork(edgePos);
        assertNotNull(net1);
        BlockPos sideEpPos = new BlockPos(14, 64, 1);
        ILDEndpoint sideEp = stubEndpoint(sideEpPos, EnumFacing.UP);
        LDItemPipeType.INSTANCE.createNetwork(data).onPlaceEndpoint(sideEp);
        parts.put(sideEpPos, sideEp);
        endpoints.put(sideEpPos, sideEp);
        parts.put(edgePos, () -> LDItemPipeType.INSTANCE);
        BlockPos p2 = new BlockPos(14, 64, 0);
        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, p2, access);
        assertSame(net1, data.getNetwork(p2));
        BlockPos p3 = new BlockPos(15, 65, 0);
        net1.onPlacePipe(p3);
        parts.put(p2, () -> LDItemPipeType.INSTANCE);
        parts.put(p3, () -> LDItemPipeType.INSTANCE);
        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, new BlockPos(14, 65, 0), access);
        assertEquals(4, net1.getTotalSize());
    }

    @Test
    void placePipeMergesDistinctNetworksRegistersBridgePosAndConnectsAlignedEndpointAxis() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("merge_pipe");
        Map<BlockPos, ILDNetworkPart> parts = new HashMap<>();
        Map<BlockPos, ILDEndpoint> endpoints = new HashMap<>();
        BlockLongDistancePipe.PlacementAccess access = createAccess(
                data, pos -> true, new AtomicBoolean(), parts, endpoints);

        BlockPos epPos = new BlockPos(5, 64, 4);
        ILDEndpoint alignedEp = stubEndpoint(epPos, EnumFacing.SOUTH);
        LDItemPipeType.INSTANCE.createNetwork(data).onPlaceEndpoint(alignedEp);
        parts.put(epPos, alignedEp);
        endpoints.put(epPos, alignedEp);

        LongDistanceNetwork pipeNet = LDItemPipeType.INSTANCE.createNetwork(data);
        BlockPos southPipe = new BlockPos(5, 64, 6);
        pipeNet.onPlacePipe(southPipe);
        parts.put(southPipe, () -> LDItemPipeType.INSTANCE);
        parts.put(new BlockPos(6, 64, 5), () -> LDFluidPipeType.INSTANCE);

        BlockPos bridge = new BlockPos(5, 64, 5);
        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, bridge, access);
        assertSame(data.getNetwork(epPos), data.getNetwork(southPipe));
        assertSame(data.getNetwork(epPos), data.getNetwork(bridge));
    }

    @Test
    void placePipeRecalculatesUnmappedNeighborAndReleasesPooledBlockPosOnReturnAndThrow() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("pool_release");
        BlockPos target = new BlockPos(5, 64, 5);
        BlockPos neighbor = target.north();
        Map<BlockPos, ILDNetworkPart> parts = new HashMap<>();
        parts.put(neighbor, () -> LDItemPipeType.INSTANCE);
        BlockLongDistancePipe.PlacementAccess access = createAccess(
                data, pos -> true, new AtomicBoolean(), parts, Collections.emptyMap());

        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, target, access);
        assertNotNull(data.getNetwork(neighbor));
        BlockPos.PooledMutableBlockPos probeAfterReturn = BlockPos.PooledMutableBlockPos.retain();
        probeAfterReturn.release();

        LongDistanceNetwork mismatched = LDFluidPipeType.INSTANCE.createNetwork(data);
        mismatched.onPlacePipe(neighbor);
        assertThrows(IllegalStateException.class,
                () -> BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, target, access));
        BlockPos.PooledMutableBlockPos probeAfterThrow = BlockPos.PooledMutableBlockPos.retain();
        try {
            assertSame(probeAfterReturn, probeAfterThrow);
        } finally {
            probeAfterThrow.release();
        }
    }

    private static BlockLongDistancePipe.PlacementAccess createAccess(
            LongDistanceNetwork.WorldData data, Predicate<BlockPos> chunkCheck,
            AtomicBoolean badRead, Map<BlockPos, ILDNetworkPart> parts, Map<BlockPos, ILDEndpoint> endpoints) {
        return new BlockLongDistancePipe.PlacementAccess() {
            @Override
            public boolean isChunkAvailable(BlockPos pos) {
                return chunkCheck.test(pos);
            }

            @Override
            public @Nullable ILDNetworkPart getNetworkPart(BlockPos pos) {
                if (!chunkCheck.test(pos)) badRead.set(true);
                return parts.get(pos);
            }

            @Override
            public @Nullable ILDEndpoint getEndpoint(BlockPos pos) {
                return endpoints.get(pos);
            }

            @Override
            public @Nullable LongDistanceNetwork getNetwork(BlockPos pos) {
                return data.getNetwork(pos);
            }

            @Override
            public @NotNull LongDistanceNetwork createNetwork(LongDistancePipeType type) {
                return new LongDistanceNetwork(type, data) {
                    @Override
                    protected void recalculateNetwork(Collection<BlockPos> starts) {
                        starts.forEach(this::onPlacePipe);
                    }
                };
            }
        };
    }

    private static ILDEndpoint stubEndpoint(BlockPos pos, EnumFacing frontFacing) {
        ILDEndpoint ep = Mockito.mock(ILDEndpoint.class);
        Mockito.when(ep.pos()).thenReturn(pos);
        Mockito.when(ep.getPipeType()).thenReturn(LDItemPipeType.INSTANCE);
        Mockito.when(ep.getFrontFacing()).thenReturn(frontFacing);
        return ep;
    }
}
