package gregtech.api.pipenet.longdist;

import gregtech.api.util.world.ChunkUnloadChecks;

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
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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
    private final Set<BlockPos> savedPipes;

    public NetworkBuilder(LongDistanceNetwork.WorldData worldData, LongDistanceNetwork network,
                          Collection<BlockPos> starts) {
        this(worldData, network, starts, wrapWorld(Objects.requireNonNull(worldData).getWorld()));
    }

    NetworkBuilder(LongDistanceNetwork.WorldData worldData, LongDistanceNetwork network,
                   Collection<BlockPos> starts, @Nullable WorldAccess worldAccess) {
        this(worldData, network, starts, worldAccess, Collections.emptySet());
    }

    NetworkBuilder(LongDistanceNetwork.WorldData worldData, LongDistanceNetwork network,
                   Collection<BlockPos> starts, @Nullable WorldAccess worldAccess, Set<BlockPos> savedPipes) {
        this.savedPipes = savedPipes;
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
                return ChunkUnloadChecks.getActiveProviderChunk(world, world.getChunkProvider(), chunkX, chunkZ);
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
        checkStart(start);
        while (!this.currentPoints.isEmpty()) {
            BlockPos current = this.currentPoints.remove(0);
            for (EnumFacing facing : EnumFacing.VALUES) {
                this.pos.setPos(current).move(facing);
                if (this.walked.contains(this.pos)) {
                    continue;
                }
                checkPos(this.pos, facing);
            }
        }
        this.network.setData(this.pipes, this.endpoints);
    }

    private void checkStart(BlockPos start) {
        ILDNetworkPart part = resolvePart(start);
        if (!this.network.getPipeType().isValidPart(part)) {
            return;
        }
        if (part instanceof ILDEndpoint endpoint) {
            BlockPos front = start.offset(endpoint.getFrontFacing());
            BlockPos back = start.offset(endpoint.getOutputFacing());
            boolean frontPipe = hasPipe(front);
            boolean backPipe = hasPipe(back);
            if (frontPipe != backPipe) {
                BlockPos startPipe = frontPipe ? front : back;
                if (isOrdinaryPipe(resolvePart(startPipe))) {
                    addEndpoint(start, endpoint, frontPipe ? ILDEndpoint.IOType.OUTPUT : ILDEndpoint.IOType.INPUT);
                    addPipe(startPipe);
                    return;
                }
            }
            addEndpoint(start, endpoint, ILDEndpoint.IOType.NONE);
        } else {
            addPipe(start);
        }
    }

    private void checkPos(BlockPos targetPos, EnumFacing direction) {
        BlockPos bp = targetPos.toImmutable();
        ILDNetworkPart part = resolvePart(bp);
        if (!this.network.getPipeType().isValidPart(part)) {
            this.walked.add(bp);
            return;
        }
        if (part instanceof ILDEndpoint endpoint) {
            EnumFacing front = endpoint.getFrontFacing();
            if (front.getAxis() == direction.getAxis() && !hasPipe(bp.offset(direction))) {
                addEndpoint(bp, endpoint, front == direction.getOpposite() ? ILDEndpoint.IOType.OUTPUT :
                        ILDEndpoint.IOType.INPUT);
            }
        } else {
            addPipe(bp);
        }
    }

    private boolean hasPipe(BlockPos targetPos) {
        if (this.worldAccess.isOutsideBuildHeight(targetPos)) {
            return false;
        }
        Object chunk = this.worldAccess.getLoadedChunk(targetPos.getX() >> 4, targetPos.getZ() >> 4);
        if (chunk != null) {
            return isOrdinaryPipe(this.worldAccess.getNetworkPart(chunk, targetPos));
        }
        LongDistanceNetwork saved = this.worldData.getNetwork(targetPos);
        return saved == null ? this.savedPipes.contains(targetPos) :
                saved.getPipeType() == this.network.getPipeType() && saved.isPipeAt(targetPos);
    }

    private boolean isOrdinaryPipe(@Nullable ILDNetworkPart part) {
        return !(part instanceof ILDEndpoint) && this.network.getPipeType().isValidPart(part);
    }

    private void addPipe(BlockPos targetPos) {
        addPosition(targetPos);
        this.currentPoints.add(targetPos.toImmutable());
    }

    private void addEndpoint(BlockPos targetPos, ILDEndpoint endpoint, ILDEndpoint.IOType ioType) {
        LongDistanceNetwork existing = this.worldData.getNetwork(targetPos);
        if (existing != null && existing != this.network) {
            existing.detachEndpointFromSavedTopology(endpoint);
        }
        endpoint.invalidateLink();
        addPosition(targetPos);
        this.endpoints.add(endpoint);
        if (endpoint.getIoType() != ioType) {
            endpoint.setIoType(ioType);
            endpoint.markAsDirty();
        }
    }

    private void addPosition(BlockPos targetPos) {
        BlockPos immutablePos = targetPos.toImmutable();
        this.walked.add(immutablePos);
        LongDistanceNetwork existing = this.worldData.getNetwork(immutablePos);
        if (existing != null && existing != this.network) {
            existing.invalidateNetwork(true);
        }
        this.pipes.add(immutablePos);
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
