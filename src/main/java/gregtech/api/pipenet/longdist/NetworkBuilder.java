package gregtech.api.pipenet.longdist;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Synchronous server-thread network builder for long-distance pipe graphs.
 */
public class NetworkBuilder implements Runnable {

    interface WorldAccess {

        boolean isOutsideBuildHeight(BlockPos pos);

        @Nullable
        Object getLoadedChunk(int chunkX, int chunkZ);

        boolean isChunkGeneratedAt(int chunkX, int chunkZ);

        @Nullable
        Object loadChunk(int chunkX, int chunkZ);

        @Nullable
        ILDNetworkPart getNetworkPart(Object chunk, BlockPos pos);

        void unloadChunks(Collection<Object> loadedChunks);
    }

    private final ObjectList<BlockPos> starts = new ObjectArrayList<>();
    private final LongDistanceNetwork.WorldData worldData;
    private final LongDistanceNetwork originalNetwork;
    private LongDistanceNetwork network;
    @Nullable
    private final WorldAccess worldAccess;
    private final ObjectList<BlockPos> currentPoints = new ObjectArrayList<>();
    private final ObjectOpenHashSet<BlockPos> walked = new ObjectOpenHashSet<>();
    private final List<BlockPos> pipes = new ArrayList<>();
    private final List<ILDEndpoint> endpoints = new ArrayList<>();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final ObjectOpenHashSet<Object> loadedChunks = new ObjectOpenHashSet<>();

    public NetworkBuilder(LongDistanceNetwork.WorldData worldData, LongDistanceNetwork network,
                          Collection<BlockPos> starts) {
        this(worldData, network, starts, wrapWorld(Objects.requireNonNull(worldData).getWorld()));
    }

    NetworkBuilder(LongDistanceNetwork.WorldData worldData, LongDistanceNetwork network,
                   Collection<BlockPos> starts, @Nullable WorldAccess worldAccess) {
        this.worldData = Objects.requireNonNull(worldData);
        this.originalNetwork = Objects.requireNonNull(network);
        this.network = network;
        this.worldAccess = worldAccess;
        this.starts.addAll(Objects.requireNonNull(starts));
    }

    @Nullable
    static WorldAccess wrapWorld(@Nullable World world) {
        if (world == null) {
            return null;
        }
        return new WorldAccess() {

            @Override
            public boolean isOutsideBuildHeight(BlockPos pos) {
                return world.isOutsideBuildHeight(pos);
            }

            @Override
            public @Nullable Object getLoadedChunk(int chunkX, int chunkZ) {
                return world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
            }

            @Override
            public boolean isChunkGeneratedAt(int chunkX, int chunkZ) {
                return world.getChunkProvider().isChunkGeneratedAt(chunkX, chunkZ);
            }

            @Override
            public @Nullable Object loadChunk(int chunkX, int chunkZ) {
                return world.getChunkProvider().provideChunk(chunkX, chunkZ);
            }

            @Override
            public @Nullable ILDNetworkPart getNetworkPart(Object chunkObj, BlockPos pos) {
                Chunk chunk = (Chunk) chunkObj;
                IBlockState state = chunk.getBlockState(pos);
                if (state.getBlock().isAir(state, world, pos)) {
                    return null;
                }
                return ILDNetworkPart.tryGet(world, pos, state);
            }

            @Override
            public void unloadChunks(Collection<Object> loadedChunks) {
                if (loadedChunks.isEmpty()) {
                    return;
                }
                IChunkProvider chunkProvider = world.getChunkProvider();
                if (chunkProvider instanceof ChunkProviderServer chunkProviderServer) {
                    for (Object chunk : loadedChunks) {
                        chunkProviderServer.queueUnload((Chunk) chunk);
                    }
                }
            }
        };
    }

    @Override
    public void run() {
        if (this.worldAccess == null || this.starts.isEmpty()) {
            return;
        }
        ObjectOpenHashSet<LongDistanceNetwork> builtNetworks = new ObjectOpenHashSet<>();
        try {
            BlockPos start = this.starts.remove(0);
            checkNetwork(start);
            builtNetworks.add(this.network);
            while (!this.starts.isEmpty()) {
                start = this.starts.remove(0);
                LongDistanceNetwork existing = this.worldData.getNetwork(start);
                if (existing != null && builtNetworks.contains(existing)) {
                    continue;
                }
                this.network = this.originalNetwork.getPipeType().createNetwork(this.worldData);
                this.currentPoints.clear();
                this.walked.clear();
                this.pipes.clear();
                this.endpoints.clear();
                checkNetwork(start);
                builtNetworks.add(this.network);
            }
        } finally {
            this.worldAccess.unloadChunks(this.loadedChunks);
        }
    }

    private void checkNetwork(BlockPos start) {
        checkPos(start);
        while (!this.currentPoints.isEmpty()) {
            BlockPos current = this.currentPoints.remove(0);
            for (EnumFacing facing : EnumFacing.VALUES) {
                this.pos.setPos(current).move(facing);
                if (this.walked.contains(this.pos)) {
                    continue;
                }
                checkPos(this.pos);
            }
        }
        this.network.setData(this.pipes, this.endpoints);
    }

    private void checkPos(BlockPos targetPos) {
        BlockPos bp = targetPos.toImmutable();
        this.walked.add(bp);
        ILDNetworkPart part = resolvePart(bp);
        if (!this.network.getPipeType().isValidPart(part)) {
            return;
        }
        LongDistanceNetwork existing = this.worldData.getNetwork(bp);
        if (existing != null && existing != this.network) {
            existing.invalidateNetwork(true);
        }
        this.pipes.add(bp);
        if (part instanceof ILDEndpoint endpoint) {
            this.endpoints.add(endpoint);
        } else {
            this.currentPoints.add(bp);
        }
    }

    @Nullable
    private ILDNetworkPart resolvePart(BlockPos targetPos) {
        if (this.worldAccess.isOutsideBuildHeight(targetPos)) {
            return null;
        }
        int chunkX = targetPos.getX() >> 4;
        int chunkZ = targetPos.getZ() >> 4;
        Object chunk = this.worldAccess.getLoadedChunk(chunkX, chunkZ);
        if (chunk == null) {
            if (!this.worldAccess.isChunkGeneratedAt(chunkX, chunkZ)) {
                return null;
            }
            chunk = this.worldAccess.loadChunk(chunkX, chunkZ);
            if (chunk == null) {
                return null;
            }
            this.loadedChunks.add(chunk);
        }
        return this.worldAccess.getNetworkPart(chunk, targetPos);
    }
}
