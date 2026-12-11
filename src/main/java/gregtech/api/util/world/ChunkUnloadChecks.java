package gregtech.api.util.world;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;

import org.jetbrains.annotations.Nullable;

/**
 * Server-safe chunk liveness checks that inspect {@link ChunkProviderServer#loadedChunks}
 * directly without invoking {@link ChunkProviderServer#getLoadedChunk(int, int)}, which
 * clears {@link Chunk#unloadQueued} as a side effect in Minecraft 1.12.2.
 */
public final class ChunkUnloadChecks {

    private ChunkUnloadChecks() {}

    public static boolean isChunkPendingUnload(@Nullable World world, @Nullable IChunkProvider chunkProvider,
                                               @Nullable Chunk chunk) {
        if (chunk == null || !chunk.unloadQueued) {
            return false;
        }
        if (chunkProvider instanceof ChunkProviderServer serverProvider) {
            if (!serverProvider.droppedChunks.contains(ChunkPos.asLong(chunk.x, chunk.z))) {
                return false;
            }
            World effectiveWorld = world != null ? world : serverProvider.world;
            return effectiveWorld == null || !effectiveWorld.getPersistentChunks().containsKey(chunk.getPos());
        }
        return true;
    }

    public static boolean isUnloadQueued(@Nullable World world, @Nullable BlockPos pos) {
        if (world == null || pos == null) {
            return false;
        }
        if (world.getChunkProvider() instanceof ChunkProviderServer serverProvider) {
            Chunk chunk = serverProvider.loadedChunks.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
            return chunk == null || !chunk.isLoaded() || isChunkPendingUnload(world, serverProvider, chunk);
        }
        return false;
    }

    public static boolean isBlockActiveAndLoaded(@Nullable World world, @Nullable BlockPos pos) {
        if (world == null || pos == null) {
            return false;
        }
        if (world.getChunkProvider() instanceof ChunkProviderServer) {
            return getActiveLoadedChunk(world, pos) != null;
        }
        return world.isBlockLoaded(pos, false) && !isUnloadQueued(world, pos);
    }

    @Nullable
    public static Chunk getActiveLoadedChunk(@Nullable World world, @Nullable BlockPos pos) {
        if (world == null || pos == null || !world.isValid(pos)) {
            return null;
        }
        IChunkProvider chunkProvider = world.getChunkProvider();
        if (chunkProvider instanceof ChunkProviderServer serverProvider) {
            return getActiveProviderChunk(world, serverProvider, pos.getX() >> 4, pos.getZ() >> 4);
        }
        if (!world.isBlockLoaded(pos, false) || chunkProvider == null) {
            return null;
        }
        return getActiveProviderChunk(world, chunkProvider, pos.getX() >> 4, pos.getZ() >> 4);
    }

    @Nullable
    public static Chunk getLoadedChunkWithoutUnqueue(@Nullable World world, long chunkKey) {
        if (world == null) {
            return null;
        }
        IChunkProvider chunkProvider = world.getChunkProvider();
        if (chunkProvider instanceof ChunkProviderServer serverProvider) {
            Chunk chunk = serverProvider.loadedChunks.get(chunkKey);
            return chunk != null && chunk.isLoaded() ? chunk : null;
        }
        Chunk chunk = chunkProvider == null ? null :
                chunkProvider.getLoadedChunk((int) chunkKey, (int) (chunkKey >> 32));
        return chunk != null && chunk.isLoaded() ? chunk : null;
    }

    @Nullable
    public static Chunk getActiveProviderChunk(@Nullable IChunkProvider chunkProvider, int chunkX, int chunkZ) {
        return getActiveProviderChunk(null, chunkProvider, chunkX, chunkZ);
    }

    @Nullable
    public static Chunk getActiveProviderChunk(@Nullable World world, @Nullable IChunkProvider chunkProvider,
                                               int chunkX, int chunkZ) {
        if (chunkProvider == null) {
            return null;
        }
        if (chunkProvider instanceof ChunkProviderServer serverProvider) {
            Chunk chunk = serverProvider.loadedChunks.get(ChunkPos.asLong(chunkX, chunkZ));
            return chunk != null && chunk.isLoaded() && !isChunkPendingUnload(world, serverProvider, chunk) ?
                    chunk : null;
        }
        Chunk chunk = chunkProvider.getLoadedChunk(chunkX, chunkZ);
        return chunk != null && chunk.isLoaded() && !isChunkPendingUnload(world, chunkProvider, chunk) ? chunk : null;
    }
}
