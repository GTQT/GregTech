package gregtech.api.pipenet.longdist;

import gregtech.common.pipelike.fluidpipe.longdistance.LDFluidPipeType;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkBuilderTraversalTest {

    @Test
    void networkBuilderRunsSynchronouslyHandlesNonZeroChunksAndSplitsComponents() {
        assertFalse(Thread.class.isAssignableFrom(NetworkBuilder.class));
        assertTrue(Runnable.class.isAssignableFrom(NetworkBuilder.class));
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("builder_split");
        LongDistanceNetwork orig = LDItemPipeType.INSTANCE.createNetwork(data);
        LongDistanceNetwork stale = LDItemPipeType.INSTANCE.createNetwork(data);
        BlockPos leftPipe = new BlockPos(32, 255, 48), midEpPos = new BlockPos(33, 255, 48);
        BlockPos rightA = new BlockPos(35, 255, 64), rightB = new BlockPos(36, 255, 64);
        BlockPos staleOrphan = new BlockPos(96, 64, 96), nullChunkPos = new BlockPos(144, 64, 144);
        orig.onPlacePipe(leftPipe);
        stale.onPlacePipe(rightA);
        stale.onPlacePipe(staleOrphan);
        GridWorldAccess grid = buildNonZeroGrid(leftPipe, midEpPos, rightA, rightB);
        new NetworkBuilder(data, orig, Arrays.asList(leftPipe, rightA, rightB, nullChunkPos), grid).run();
        assertSame(orig, data.getNetwork(leftPipe));
        assertEquals(2, orig.getTotalSize());
        assertEquals(1, orig.getEndpointAmount());
        assertNull(data.getNetwork(staleOrphan));

        LongDistanceNetwork second = data.getNetwork(rightA);
        assertNotNull(second);
        assertNotSame(orig, second);
        assertNotSame(stale, second);
        assertSame(second, data.getNetwork(rightB));
        assertEquals(2, second.getTotalSize());
        assertEquals(0, second.getEndpointAmount());
        assertEquals(1, grid.unloadedChunks.size());
    }

    @Test
    void networkBuilderClearsEndpointsBetweenDisjointComponentsAndUnloadsOnException() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("builder_finally");
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(data);
        new NetworkBuilder(data, net, Collections.singletonList(BlockPos.ORIGIN)).run();
        GridWorldAccess cleanGrid = new GridWorldAccess();
        new NetworkBuilder(data, net, Collections.emptyList(), cleanGrid).run();

        BlockPos epPos = new BlockPos(16, 64, 16);
        BlockPos p1 = new BlockPos(17, 64, 16);
        BlockPos p2 = new BlockPos(64, 64, 64);
        cleanGrid.generatedChunks.add(chunkKey(1, 1));
        cleanGrid.generatedChunks.add(chunkKey(4, 4));
        cleanGrid.parts.put(epPos, stubEndpoint(epPos));
        cleanGrid.parts.put(p1, () -> LDItemPipeType.INSTANCE);
        cleanGrid.parts.put(p2, () -> LDItemPipeType.INSTANCE);
        net.recalculateNetwork(Arrays.asList(p1, p2), cleanGrid);
        assertEquals(1, net.getEndpointAmount());
        assertEquals(0, data.getNetwork(p2).getEndpointAmount());

        GridWorldAccess failGrid = buildFailingGrid();
        assertThrows(IllegalStateException.class,
                () -> new NetworkBuilder(data, net, Collections.singletonList(new BlockPos(16, 64, 32)), failGrid).run());
        assertTrue(failGrid.unloadedChunks.contains("chunk:1:2"));
        assertTrue(failGrid.unloadedChunks.contains("chunk:2:2"));
    }

    @Test
    void onRemovePipeKeepsSingleBranchAndClearsWorldListWhenLastPipeRemoved() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("remove_pipe");
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(data);
        BlockPos p0 = new BlockPos(32, 64, 48);
        BlockPos p1 = new BlockPos(33, 64, 48);
        BlockPos p2 = new BlockPos(34, 64, 48);
        net.onPlacePipe(p0);
        net.onPlacePipe(p1);
        net.onPlacePipe(p2);

        data.setDirty(false);
        net.onRemovePipe(p2);
        assertTrue(data.isDirty());
        assertSame(net, data.getNetwork(p0));
        net.onPlacePipe(p2);
        net.onRemovePipe(p1);
        assertNull(data.getNetwork(p0));

        LongDistanceNetwork single = LDItemPipeType.INSTANCE.createNetwork(data);
        single.onPlacePipe(p0);
        single.onRemovePipe(p0);
        assertNull(data.getNetwork(p0));
        assertEquals(0, data.writeToNBT(new net.minecraft.nbt.NBTTagCompound())
                .getTagList("nets", 10).tagCount());
    }

    private static GridWorldAccess buildNonZeroGrid(BlockPos left, BlockPos midEp, BlockPos rightA, BlockPos rightB) {
        GridWorldAccess grid = new GridWorldAccess();
        ILDNetworkPart pipePart = () -> LDItemPipeType.INSTANCE;
        grid.loadedChunks.add(chunkKey(2, 3));
        grid.generatedChunks.add(chunkKey(2, 4));
        grid.generatedChunks.add(chunkKey(9, 9));
        grid.nullLoadChunkKey = chunkKey(9, 9);
        grid.parts.put(left, pipePart);
        grid.parts.put(midEp, stubEndpoint(midEp));
        grid.parts.put(new BlockPos(32, 256, 48), pipePart);
        grid.parts.put(new BlockPos(32, 255, 49), () -> LDFluidPipeType.INSTANCE);
        grid.parts.put(new BlockPos(32, 255, 64), () -> LDFluidPipeType.INSTANCE);
        grid.parts.put(new BlockPos(31, 255, 48), pipePart);
        grid.parts.put(rightA, pipePart);
        grid.parts.put(rightB, pipePart);
        return grid;
    }

    private static GridWorldAccess buildFailingGrid() {
        GridWorldAccess failGrid = new GridWorldAccess();
        failGrid.generatedChunks.add(chunkKey(1, 2));
        failGrid.generatedChunks.add(chunkKey(2, 2));
        for (int x = 16; x <= 32; x++) {
            failGrid.parts.put(new BlockPos(x, 64, 32), () -> LDItemPipeType.INSTANCE);
        }
        failGrid.failAt = new BlockPos(32, 64, 32);
        return failGrid;
    }

    private static ILDEndpoint stubEndpoint(BlockPos pos) {
        ILDEndpoint ep = Mockito.mock(ILDEndpoint.class);
        Mockito.when(ep.pos()).thenReturn(pos);
        Mockito.when(ep.getFrontFacing()).thenReturn(EnumFacing.WEST);
        Mockito.when(ep.getOutputFacing()).thenReturn(EnumFacing.EAST);
        Mockito.when(ep.getPipeType()).thenReturn(LDItemPipeType.INSTANCE);
        return ep;
    }

    private static long chunkKey(int cx, int cz) {
        return (((long) cx) << 32) ^ (cz & 0xffffffffL);
    }

    private static final class GridWorldAccess implements NetworkBuilder.WorldAccess {

        final Set<Long> loadedChunks = new HashSet<>();
        final Set<Long> generatedChunks = new HashSet<>();
        final Map<BlockPos, ILDNetworkPart> parts = new HashMap<>();
        final List<Object> unloadedChunks = new ArrayList<>();
        long nullLoadChunkKey = Long.MIN_VALUE;
        BlockPos failAt;

        @Override
        public boolean isOutsideBuildHeight(BlockPos pos) {
            return pos.getY() < 0 || pos.getY() >= 256;
        }

        @Override
        public @Nullable Object getLoadedChunk(int chunkX, int chunkZ) {
            return loadedChunks.contains(chunkKey(chunkX, chunkZ)) ? "loaded:" + chunkX + ":" + chunkZ : null;
        }

        @Override
        public boolean isChunkGeneratedAt(int chunkX, int chunkZ) {
            return generatedChunks.contains(chunkKey(chunkX, chunkZ));
        }

        @Override
        public @Nullable Object loadChunk(int chunkX, int chunkZ) {
            return chunkKey(chunkX, chunkZ) == nullLoadChunkKey ? null : "chunk:" + chunkX + ":" + chunkZ;
        }

        @Override
        public @Nullable ILDNetworkPart getNetworkPart(Object chunk, BlockPos pos) {
            if (pos.equals(failAt)) throw new IllegalStateException("Simulated chunk read failure");
            return parts.get(pos);
        }

        @Override
        public void unloadChunks(Collection<Object> chunks) {
            unloadedChunks.addAll(chunks);
        }
    }
}
