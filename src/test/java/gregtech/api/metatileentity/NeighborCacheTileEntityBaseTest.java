package gregtech.api.metatileentity;

import gregtech.api.util.world.DummySaveHandler;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.WorldInfo;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NeighborCacheTileEntityBaseTest {

    @Test
    void crossChunkLookupPreservesUnloadQueuedFlagAndDropsUnloadedChunk() {
        long eastKey = ChunkPos.asLong(1, 0);
        ChunkProviderServer provider = new ChunkProviderServer(null, null, null);
        TestWorld world = new TestWorld(provider);
        BlockPos selfPos = new BlockPos(15, 64, 0);
        BlockPos eastPos = new BlockPos(16, 64, 0);

        TileEntity eastTile = tileAt(eastPos);
        Chunk eastChunk = loadedChunk(eastPos, eastTile, true);
        eastChunk.unloadQueued = true;
        provider.loadedChunks.put(eastKey, eastChunk);

        TestNeighborTile tile = new TestNeighborTile(world, selfPos);
        assertSame(eastTile, tile.getNeighbor(EnumFacing.EAST));
        assertTrue(eastChunk.unloadQueued);

        when(eastChunk.isLoaded()).thenReturn(false);
        assertNull(tile.getNeighbor(EnumFacing.EAST));
        assertTrue(eastChunk.unloadQueued);
    }

    @Test
    void crossChunkReloadReplacesDetachedZombieTileEntityWithoutInvalidation() {
        long eastKey = ChunkPos.asLong(1, 0);
        ChunkProviderServer provider = new ChunkProviderServer(null, null, null);
        TestWorld world = new TestWorld(provider);
        BlockPos selfPos = new BlockPos(15, 64, 0);
        BlockPos eastPos = new BlockPos(16, 64, 0);

        TileEntity firstTile = tileAt(eastPos);
        provider.loadedChunks.put(eastKey, loadedChunk(eastPos, firstTile, true));

        TestNeighborTile tile = new TestNeighborTile(world, selfPos);
        assertSame(firstTile, tile.getNeighbor(EnumFacing.EAST));
        assertFalse(firstTile.isInvalid());

        TileEntity reloadedTile = tileAt(eastPos);
        provider.loadedChunks.put(eastKey, loadedChunk(eastPos, reloadedTile, true));
        assertSame(reloadedTile, tile.getNeighbor(EnumFacing.EAST));
    }

    private static TileEntity tileAt(BlockPos pos) {
        TileEntity tile = new TileEntity() {};
        tile.setPos(pos);
        return tile;
    }

    private static Chunk loadedChunk(BlockPos pos, TileEntity tile, boolean loaded) {
        Chunk chunk = mock(Chunk.class);
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        tiles.put(pos, tile);
        when(chunk.isLoaded()).thenReturn(loaded);
        when(chunk.getTileEntityMap()).thenReturn(tiles);
        return chunk;
    }

    private static final class TestNeighborTile extends NeighborCacheTileEntityBase {

        private TestNeighborTile(World world, BlockPos pos) {
            setWorld(world);
            setPos(pos);
        }

        @Override
        public World world() { return getWorld(); }

        @Override
        public BlockPos pos() { return getPos(); }

        @Override
        public void notifyBlockUpdate() {}

        @Override
        public void markAsDirty() {}

        @Override
        public void writeInitialSyncData(PacketBuffer buf) {}

        @Override
        public void receiveInitialSyncData(PacketBuffer buf) {}

        @Override
        public void receiveCustomData(int dataId, PacketBuffer buf) {}
    }

    private static final class TestWorld extends World {

        private final ChunkProviderServer serverProvider;

        private TestWorld(ChunkProviderServer serverProvider) {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), false);
            this.serverProvider = serverProvider;
            this.chunkProvider = serverProvider;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return serverProvider;
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            Chunk chunk = serverProvider.loadedChunks.get(ChunkPos.asLong(x, z));
            return chunk != null && chunk.isLoaded();
        }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            Chunk chunk = serverProvider.loadedChunks.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
            return chunk != null && chunk.isLoaded() ? chunk.getTileEntityMap().get(pos) : null;
        }
    }
}
