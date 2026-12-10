package gregtech.api.pipenet.longdist;

import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pipenet.WorldPipeNet;
import gregtech.api.util.GTLog;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMaps;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

public class LongDistanceNetwork {

    // all pipes and endpoints in this net
    private final ObjectOpenHashSet<BlockPos> longDistancePipeBlocks = new ObjectOpenHashSet<>();
    private final LongDistancePipeType pipeType;
    private final WorldData world;
    // stores all currently loaded connected endpoints
    private final List<ILDEndpoint> endpoints = new ArrayList<>();
    // all persisted endpoint positions (both loaded and unloaded)
    private final List<BlockPos> endpointPoss = new ArrayList<>();
    private final Object2ObjectMap<BlockPos, EnumFacing> endpointSides = new Object2ObjectOpenHashMap<>();
    @Nullable
    private BlockPos activeInputPos;
    @Nullable
    private BlockPos activeOutputPos;

    protected LongDistanceNetwork(LongDistancePipeType pipeType, WorldData world) {
        this.pipeType = pipeType;
        this.world = world;
    }

    @Nullable
    public static LongDistanceNetwork get(World world, BlockPos pos) {
        return WorldData.get(world).getNetwork(pos);
    }

    /**
     * Calculates one or more networks synchronously on the server thread from the given starting points.
     */
    protected void recalculateNetwork(Collection<BlockPos> starts) {
        recalculateNetwork(starts, NetworkBuilder.wrapWorld(this.world.getWorld()));
    }

    void recalculateNetwork(Collection<BlockPos> starts, @Nullable NetworkBuilder.WorldAccess worldAccess) {
        ObjectOpenHashSet<BlockPos> savedPipes = new ObjectOpenHashSet<>(this.longDistancePipeBlocks);
        savedPipes.removeAll(this.endpointPoss);
        invalidateNetwork(true);
        new NetworkBuilder(this.world, this, starts, worldAccess, savedPipes).run();
    }

    /**
     * Called from the {@link NetworkBuilder} to set the gathered data
     */
    protected void setData(Collection<BlockPos> pipes, List<ILDEndpoint> endpoints) {
        invalidateEndpoints();
        for (BlockPos oldPos : this.longDistancePipeBlocks) {
            this.world.removeNetwork(oldPos);
        }
        this.longDistancePipeBlocks.clear();
        for (BlockPos pos : pipes) {
            this.longDistancePipeBlocks.add(pos.toImmutable());
        }
        this.endpoints.clear();
        this.endpointPoss.clear();
        this.endpointSides.clear();
        addEndpoint(endpoints);
        if (this.longDistancePipeBlocks.isEmpty()) {
            invalidateNetwork(false);
            return;
        }
        for (BlockPos pos : this.longDistancePipeBlocks) {
            this.world.putNetwork(pos, this);
        }
        this.world.markDirty();
    }

    /**
     * Removes the pipe at the given position and recalculates all neighbour positions if necessary
     */
    public void onRemovePipe(BlockPos pos) {
        List<BlockPos> neighbours = removePipe(pos);
        if (neighbours.size() > 1) {
            recalculateNetwork(neighbours);
        } else if (neighbours.size() == 1 && this.endpointPoss.contains(neighbours.get(0))) {
            clearLiveLinks();
        }
    }

    private List<BlockPos> removePipe(BlockPos pos) {
        BlockPos immutablePos = pos.toImmutable();
        this.longDistancePipeBlocks.remove(immutablePos);
        this.world.removeNetwork(immutablePos);
        if (this.longDistancePipeBlocks.isEmpty()) {
            invalidateNetwork(false);
            return Collections.emptyList();
        }
        List<BlockPos> neighbours = new ArrayList<>();
        BlockPos.MutableBlockPos offsetPos = new BlockPos.MutableBlockPos();
        for (EnumFacing facing : EnumFacing.VALUES) {
            offsetPos.setPos(immutablePos).move(facing);
            LongDistanceNetwork network = this.world.getNetwork(offsetPos);
            EnumFacing pipeSide = this.endpointSides.get(offsetPos);
            if (network == this && (pipeSide == null || pipeSide == facing.getOpposite())) {
                neighbours.add(offsetPos.toImmutable());
            }
        }
        return neighbours;
    }

    protected void addEndpoint(ILDEndpoint endpoint) {
        BlockPos pos = endpoint.pos().toImmutable();
        boolean replaced = replaceLoadedEndpoint(pos, endpoint);
        EnumFacing side = getPipeSide(endpoint);
        EnumFacing previous = side == null ? this.endpointSides.remove(pos) : this.endpointSides.put(pos, side);
        if (!this.endpointPoss.contains(pos)) {
            this.endpointPoss.add(pos);
            if (this.activeInputPos != null && !isValid()) {
                invalidateEndpoints();
            } else {
                if (replaced || !isValid()) {
                    clearLiveLinks();
                }
                this.world.markDirty();
            }
        } else if (previous != side) {
            if (previous != null || side == null) {
                invalidateEndpoints();
            } else {
                if (replaced) {
                    clearLiveLinks();
                }
                this.world.markDirty();
            }
        } else if (replaced) {
            clearLiveLinks();
        }
    }

    private boolean updateEndpointSide(BlockPos pos, @Nullable EnumFacing side) {
        EnumFacing previous = side == null ? this.endpointSides.remove(pos) : this.endpointSides.put(pos, side);
        return side != previous;
    }

    @Nullable
    private static EnumFacing getPipeSide(ILDEndpoint endpoint) {
        if (endpoint.isInput()) {
            return endpoint.getOutputFacing();
        }
        return endpoint.isOutput() ? endpoint.getFrontFacing() : null;
    }

    protected void addEndpoint(Collection<ILDEndpoint> endpoints) {
        for (ILDEndpoint endpoint : endpoints) {
            addEndpoint(endpoint);
        }
    }

    private boolean replaceLoadedEndpoint(BlockPos pos, ILDEndpoint endpoint) {
        boolean replaced = false;
        for (int i = this.endpoints.size() - 1; i >= 0; i--) {
            ILDEndpoint existing = this.endpoints.get(i);
            if (existing == endpoint) {
                return replaced;
            }
            if (pos.equals(existing.pos())) {
                existing.invalidateLink();
                this.endpoints.remove(i);
                replaced = true;
            }
        }
        this.endpoints.add(endpoint);
        return replaced;
    }

    public void onEndpointLoad(ILDEndpoint endpoint) {
        if (this.pipeType.isValidPart(endpoint) && endpoint.isValid()) {
            addEndpoint(endpoint);
        }
    }

    public void onEndpointUnload(ILDEndpoint endpoint) {
        endpoint.invalidateLink();
        if (this.endpoints.remove(endpoint)) {
            clearLiveLinks();
        }
    }

    public void onRemoveEndpoint(ILDEndpoint endpoint) {
        detachEndpointFromSavedTopology(endpoint);
    }

    public void detachEndpointFromSavedTopology(ILDEndpoint endpoint) {
        BlockPos pos = endpoint.pos();
        if (pos == null || !this.endpointPoss.contains(pos)) {
            endpoint.invalidateLink();
            return;
        }
        removeEndpoint(endpoint);
        if (removePipe(pos).size() > 1) {
            splitSavedTopology();
        }
    }

    private void removeEndpoint(ILDEndpoint endpoint) {
        endpoint.invalidateLink();
        BlockPos pos = endpoint.pos().toImmutable();
        boolean removedLoaded = this.endpoints.remove(endpoint);
        boolean removedPos = this.endpointPoss.remove(pos);
        this.endpointSides.remove(pos);
        if (pos.equals(this.activeInputPos) || pos.equals(this.activeOutputPos)) {
            invalidateEndpoints();
        } else if (removedLoaded) {
            clearLiveLinks();
        }
        if (removedPos) {
            this.world.markDirty();
        }
    }

    private void splitSavedTopology() {
        ObjectOpenHashSet<BlockPos> unvisitedPipes = new ObjectOpenHashSet<>(this.longDistancePipeBlocks);
        unvisitedPipes.removeAll(this.endpointPoss);
        Object2ObjectMap<BlockPos, LongDistanceNetwork> pipeNetworks = new Object2ObjectOpenHashMap<>();
        List<BlockPos> component = new ArrayList<>();
        LongDistanceNetwork owner = this;
        while (!unvisitedPipes.isEmpty()) {
            BlockPos start = unvisitedPipes.iterator().next();
            unvisitedPipes.remove(start);
            component.clear();
            component.add(start);
            for (int i = 0; i < component.size(); i++) {
                BlockPos pipe = component.get(i);
                pipeNetworks.put(pipe, owner);
                for (EnumFacing facing : EnumFacing.VALUES) {
                    BlockPos neighbour = pipe.offset(facing);
                    if (unvisitedPipes.remove(neighbour)) {
                        component.add(neighbour);
                    }
                }
            }
            if (owner != this) {
                for (BlockPos pipe : component) {
                    this.longDistancePipeBlocks.remove(pipe);
                    owner.onPlacePipe(pipe);
                }
            }
            if (!unvisitedPipes.isEmpty()) {
                owner = this.pipeType.createNetwork(this.world);
            }
        }

        BlockPos input = this.activeInputPos;
        BlockPos output = this.activeOutputPos;
        LongDistanceNetwork inputOwner = this;
        LongDistanceNetwork outputOwner = this;
        var positions = this.endpointPoss.iterator();
        while (positions.hasNext()) {
            BlockPos pos = positions.next();
            ILDEndpoint loaded = findLoadedEndpointAt(pos);
            EnumFacing side = loaded == null ? this.endpointSides.get(pos) : getPipeSide(loaded);
            LongDistanceNetwork endpointOwner = findSavedEndpointNetwork(pos, loaded, side, pipeNetworks);
            if (endpointOwner == null) {
                endpointOwner = this.pipeType.createNetwork(this.world);
                if (loaded != null && loaded.getIoType() != ILDEndpoint.IOType.NONE) {
                    loaded.setIoType(ILDEndpoint.IOType.NONE);
                    side = null;
                    World level = this.world.getWorld();
                    if (level != null && level.isBlockLoaded(pos, false)) {
                        loaded.markAsDirty();
                    }
                }
            }
            if (pos.equals(input)) {
                inputOwner = endpointOwner;
            }
            if (pos.equals(output)) {
                outputOwner = endpointOwner;
            }
            if (endpointOwner != this) {
                positions.remove();
                this.longDistancePipeBlocks.remove(pos);
                this.endpointSides.remove(pos);
                endpointOwner.onPlacePipe(pos);
                endpointOwner.endpointPoss.add(pos);
                if (side != null) {
                    endpointOwner.endpointSides.put(pos, side);
                }
                if (loaded != null) {
                    loaded.invalidateLink();
                    this.endpoints.remove(loaded);
                    endpointOwner.endpoints.add(loaded);
                }
            } else if (updateEndpointSide(pos, side)) {
                this.world.markDirty();
            }
        }
        if (input != null && (inputOwner != this || outputOwner != this)) {
            invalidateEndpoints();
            if (inputOwner == outputOwner) {
                inputOwner.restoreActivePositions(input, output);
            }
        }
        if (this.longDistancePipeBlocks.isEmpty()) {
            invalidateNetwork(false);
        }
    }

    @Nullable
    private static LongDistanceNetwork findSavedEndpointNetwork(BlockPos pos, @Nullable ILDEndpoint loaded,
                                                                @Nullable EnumFacing pipeSide,
                                                                Object2ObjectMap<BlockPos, LongDistanceNetwork> pipes) {
        if (loaded != null) {
            if (pipeSide == null) {
                return null;
            }
            EnumFacing otherSide = loaded.isInput() ? loaded.getFrontFacing() : loaded.getOutputFacing();
            return pipes.containsKey(pos.offset(otherSide)) ? null : pipes.get(pos.offset(pipeSide));
        }
        if (pipeSide != null) {
            return pipes.containsKey(pos.offset(pipeSide.getOpposite())) ? null : pipes.get(pos.offset(pipeSide));
        }
        LongDistanceNetwork match = null;
        for (EnumFacing facing : EnumFacing.VALUES) {
            LongDistanceNetwork network = pipes.get(pos.offset(facing));
            if (network == null) {
                continue;
            }
            if (match != null && match != network) {
                return null;
            }
            match = network;
        }
        return match;
    }

    /**
     * Adds a new pipe to the network
     */
    public void onPlacePipe(BlockPos pos) {
        BlockPos immutablePos = pos.toImmutable();
        this.longDistancePipeBlocks.add(immutablePos);
        this.world.putNetwork(immutablePos, this);
    }

    /**
     * Adds a new endpoint to the network
     */
    public void onPlaceEndpoint(ILDEndpoint endpoint) {
        addEndpoint(endpoint);
        onPlacePipe(endpoint.pos());
    }

    /**
     * Merge a network into this network
     */
    protected void mergePipeNet(LongDistanceNetwork network) {
        if (network == this) {
            return;
        }
        if (getPipeType() != network.getPipeType()) {
            throw new IllegalStateException("Can't merge unequal pipe types, " + getPipeType().getName() + " and " +
                    network.getPipeType().getName() + " !");
        }
        for (BlockPos pos : network.longDistancePipeBlocks) {
            BlockPos immutablePos = pos.toImmutable();
            this.world.putNetwork(immutablePos, this);
            this.longDistancePipeBlocks.add(immutablePos);
        }
        for (BlockPos pos : network.endpointPoss) {
            BlockPos immutablePos = pos.toImmutable();
            if (!this.endpointPoss.contains(immutablePos)) {
                this.endpointPoss.add(immutablePos);
            }
        }
        this.endpointSides.putAll(network.endpointSides);
        for (ILDEndpoint endpoint : network.endpoints) {
            replaceLoadedEndpoint(endpoint.pos(), endpoint);
        }
        if (!isValid()) {
            invalidateEndpoints();
        } else {
            if (this.activeInputPos == null && network.activeInputPos != null) {
                restoreActivePositions(network.activeInputPos, network.activeOutputPos);
            }
            clearLiveLinks();
        }
        network.invalidateNetwork(false);
        this.world.markDirty();
    }

    /**
     * invalidate this network
     */
    protected void invalidateNetwork(boolean removeFromWorld) {
        invalidateNetwork(removeFromWorld, true);
    }

    private void invalidateNetwork(boolean removeFromWorld, boolean markDirty) {
        if (removeFromWorld) {
            for (BlockPos pos : this.longDistancePipeBlocks) {
                this.world.removeNetwork(pos, markDirty);
            }
        }
        this.longDistancePipeBlocks.clear();
        this.world.networkList.remove(this);
        invalidateEndpoints(markDirty);
        this.endpoints.clear();
        this.endpointPoss.clear();
        this.endpointSides.clear();
        if (markDirty) {
            this.world.markDirty();
        }
    }

    public void invalidateEndpoints() {
        invalidateEndpoints(true);
    }

    private void invalidateEndpoints(boolean markDirty) {
        this.activeInputPos = null;
        this.activeOutputPos = null;
        clearLiveLinks();
        if (markDirty) {
            this.world.markDirty();
        }
    }

    private void clearLiveLinks() {
        for (ILDEndpoint endpoint : this.endpoints) {
            endpoint.invalidateLink();
        }
    }

    void restoreActivePositions(BlockPos inPos, BlockPos outPos) {
        if (isValid() && !inPos.equals(outPos) &&
                this.endpointPoss.contains(inPos) && this.endpointPoss.contains(outPos)) {
            this.activeInputPos = inPos.toImmutable();
            this.activeOutputPos = outPos.toImmutable();
        } else {
            this.activeInputPos = null;
            this.activeOutputPos = null;
        }
    }

    @Nullable
    private ILDEndpoint findLoadedEndpointAt(BlockPos pos) {
        for (int i = 0; i < this.endpoints.size(); i++) {
            ILDEndpoint ep = this.endpoints.get(i);
            if (pos.equals(ep.pos())) {
                return ep;
            }
        }
        return null;
    }

    private void pruneInvalidEndpoints() {
        pruneInvalidEndpoints(true);
    }

    private void pruneInvalidEndpoints(boolean markDirty) {
        boolean unbindLive = false;
        boolean dirty = false;
        for (int i = this.endpoints.size() - 1; i >= 0; i--) {
            ILDEndpoint ep = this.endpoints.get(i);
            if (!ep.isValid()) {
                ep.invalidateLink();
                this.endpoints.remove(i);
                BlockPos pos = ep.pos();
                if (pos != null && removeEndpointPos(pos, markDirty)) {
                    dirty = true;
                }
                unbindLive = true;
            }
        }
        World level = this.world.getWorld();
        if (level != null) {
            for (int i = this.endpointPoss.size() - 1; i >= 0; i--) {
                BlockPos pos = this.endpointPoss.get(i);
                if (findLoadedEndpointAt(pos) != null) {
                    continue;
                }
                if (isStaleEndpointInLoadedChunk(level, pos)) {
                    if (removeEndpointPos(pos, markDirty)) {
                        dirty = true;
                    }
                    unbindLive = true;
                }
            }
        }
        if (dirty && this.longDistancePipeBlocks.isEmpty()) {
            invalidateNetwork(false, markDirty);
            return;
        }
        if (unbindLive) {
            clearLiveLinks();
        }
        if (isIOIndexInvalid()) {
            invalidateEndpoints(markDirty);
        } else if (dirty && markDirty) {
            this.world.markDirty();
        }
    }

    private boolean removeEndpointPos(BlockPos pos, boolean markDirty) {
        if (!this.endpointPoss.remove(pos)) {
            return false;
        }
        this.endpointSides.remove(pos);
        this.longDistancePipeBlocks.remove(pos);
        if (this.world.getNetwork(pos) == this) {
            this.world.removeNetwork(pos, markDirty);
        }
        return true;
    }

    private boolean isStaleEndpointInLoadedChunk(World level, BlockPos pos) {
        Chunk chunk = WorldData.getLoadedChunk(level, pos);
        if (chunk == null) {
            return false;
        }
        TileEntity tileEntity = chunk.getTileEntityMap().get(pos);
        if (tileEntity != null) {
            return tileEntity.isInvalid() ||
                    !(tileEntity instanceof IGregTechTileEntity gte) ||
                    !(gte.getMetaTileEntity() instanceof ILDEndpoint endpoint) ||
                    !this.pipeType.isValidPart(endpoint) ||
                    !endpoint.isValid();
        }
        IBlockState state = chunk.getBlockState(pos);
        return !state.getBlock().hasTileEntity(state);
    }

    /**
     * Finds the first other endpoint for the given endpoint connected to this network.
     *
     * @param endpoint endpoint to find another endpoint for
     * @return other endpoint or null if none is found
     */
    @Nullable
    public ILDEndpoint getOtherEndpoint(ILDEndpoint endpoint) {
        if (endpoint == null) {
            return null;
        }
        pruneInvalidEndpoints();
        if (!isValid()) {
            endpoint.invalidateLink();
            return null;
        }
        if ((!endpoint.isInput() && !endpoint.isOutput()) || !endpoint.isValid()) {
            return null;
        }

        BlockPos epPos = endpoint.pos();
        if (findLoadedEndpointAt(epPos) != endpoint) {
            return null;
        }

        if (this.activeInputPos != null) {
            ILDEndpoint in = findLoadedEndpointAt(this.activeInputPos);
            ILDEndpoint out = findLoadedEndpointAt(this.activeOutputPos);
            if ((in != null && !in.isInput()) || (out != null && !out.isOutput()) ||
                    (in != null && out != null && !this.pipeType.satisfiesMinLength(in, out))) {
                invalidateEndpoints();
            } else if (epPos.equals(this.activeInputPos)) {
                return out;
            } else if (epPos.equals(this.activeOutputPos)) {
                return in;
            } else {
                return null;
            }
        }

        ILDEndpoint other = findMatchingEndpoint(endpoint);
        if (other != null) {
            BlockPos firstPos = epPos.toImmutable();
            BlockPos secondPos = other.pos().toImmutable();
            this.activeInputPos = endpoint.isInput() ? firstPos : secondPos;
            this.activeOutputPos = endpoint.isOutput() ? firstPos : secondPos;
            this.world.markDirty();
            return other;
        }
        return null;
    }

    @Nullable
    private ILDEndpoint findMatchingEndpoint(ILDEndpoint endpoint) {
        boolean wantOutput = endpoint.isInput();
        for (int i = 0; i < this.endpoints.size(); i++) {
            ILDEndpoint other = this.endpoints.get(i);
            if (other != endpoint &&
                    (wantOutput ? other.isOutput() : other.isInput()) &&
                    (wantOutput ? this.pipeType.satisfiesMinLength(endpoint, other) :
                            this.pipeType.satisfiesMinLength(other, endpoint))) {
                return other;
            }
        }
        return null;
    }

    public boolean isIOIndexInvalid() {
        if (this.activeInputPos == null) {
            return false;
        }
        return !isValid() || !this.endpointPoss.contains(this.activeInputPos) ||
                !this.endpointPoss.contains(this.activeOutputPos);
    }

    @Nullable
    public BlockPos getActiveInputPos() {
        return isIOIndexInvalid() ? null : this.activeInputPos;
    }

    @Nullable
    public BlockPos getActiveOutputPos() {
        return isIOIndexInvalid() ? null : this.activeOutputPos;
    }

    @Nullable
    public ILDEndpoint getActiveInputIndex() {
        pruneInvalidEndpoints();
        return this.activeInputPos != null ? findLoadedEndpointAt(this.activeInputPos) : null;
    }

    @Nullable
    public ILDEndpoint getActiveOutputIndex() {
        pruneInvalidEndpoints();
        return this.activeOutputPos != null ? findLoadedEndpointAt(this.activeOutputPos) : null;
    }

    /**
     * @return the total amount of connected and valid ld pipe blocks and endpoints
     */
    public int getTotalSize() {
        return this.longDistancePipeBlocks.size();
    }

    /**
     * @return the total amount of connected and valid endpoints
     */
    public int getEndpointAmount() {
        return this.endpointPoss.size();
    }

    /**
     * @return the total amount of connected and valid ld pipe blocks
     */
    public int getPipeAmount() {
        return getTotalSize() - getEndpointAmount();
    }

    /**
     * @return if this network has more than one valid endpoint
     */
    public boolean isValid() {
        return getEndpointAmount() == 2;
    }

    public boolean isPipeAt(BlockPos pos) {
        return this.longDistancePipeBlocks.contains(pos) && !this.endpointPoss.contains(pos);
    }

    public LongDistancePipeType getPipeType() {
        return pipeType;
    }

    /**
     * Stores all pipe data for a world/dimension
     */
    public static class WorldData extends WorldSavedData {

        // A chunk pos to block pos to network map
        private final Long2ObjectMap<Object2ObjectMap<BlockPos, LongDistanceNetwork>> networks = new Long2ObjectOpenHashMap<>();
        // All existing networks in this world
        private final ObjectOpenHashSet<LongDistanceNetwork> networkList = new ObjectOpenHashSet<>();
        private WeakReference<World> worldRef = new WeakReference<>(null);

        public WorldData(String name) {
            super(name);
        }

        public static WorldData get(World world) {
            String dataId = WorldPipeNet.getDataID("long_dist_pipe", world);
            WorldData netWorldData = (WorldData) world.loadData(WorldData.class, dataId);
            if (netWorldData == null) {
                netWorldData = new WorldData(dataId);
                world.setData(dataId, netWorldData);
            }
            netWorldData.setWorldAndInit(world);
            return netWorldData;
        }

        @Nullable
        public static WorldData getExisting(World world) {
            if (world == null || world.getMapStorage() == null) {
                return null;
            }
            String dataId = WorldPipeNet.getDataID("long_dist_pipe", world);
            return (WorldData) world.loadData(WorldData.class, dataId);
        }

        public static void onWorldUnload(World world) {
            WorldData netWorldData = getExisting(world);
            if (netWorldData != null) {
                netWorldData.unloadWorld();
            }
        }

        protected void unloadWorld() {
            pruneAllInvalidEndpoints(true);
            for (LongDistanceNetwork ld : this.networkList) {
                ld.clearLiveLinks();
                ld.endpoints.clear();
            }
            this.worldRef.clear();
        }

        private void pruneAllInvalidEndpoints(boolean markDirty) {
            if (this.networkList.isEmpty()) {
                return;
            }
            for (LongDistanceNetwork ld : this.networkList.toArray(new LongDistanceNetwork[0])) {
                ld.pruneInvalidEndpoints(markDirty);
            }
        }

        public void onEndpointUnload(ILDEndpoint endpoint) {
            BlockPos pos = endpoint.pos();
            if (pos == null) {
                return;
            }
            LongDistanceNetwork network = getNetwork(pos);
            if (network != null) {
                network.onEndpointUnload(endpoint);
            }
        }

        private static long getChunkPos(BlockPos pos) {
            return ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        }

        /**
         * Set world and bind only endpoints whose chunks are already loaded (never force-loading unloaded chunks).
         */
        protected void setWorldAndInit(World world) {
            if (this.worldRef.get() != world) {
                this.worldRef = new WeakReference<>(world);
                bindLoadedEndpoints(pos -> world.isBlockLoaded(pos, false),
                        pos -> getExistingEndpoint(world, pos));
            }
        }

        @Nullable
        private static Chunk getLoadedChunk(@Nullable World world, @Nullable BlockPos pos) {
            if (world == null || pos == null || !world.isBlockLoaded(pos, false)) {
                return null;
            }
            IChunkProvider chunkProvider = world.getChunkProvider();
            if (chunkProvider == null) {
                return null;
            }
            Chunk chunk = chunkProvider.getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4);
            return chunk != null && chunk.isLoaded() ? chunk : null;
        }

        @Nullable
        private static ILDEndpoint getExistingEndpoint(World world, BlockPos pos) {
            Chunk chunk = getLoadedChunk(world, pos);
            if (chunk == null) {
                return null;
            }
            TileEntity tileEntity = chunk.getTileEntityMap().get(pos);
            if (tileEntity != null && !tileEntity.isInvalid() &&
                    tileEntity instanceof IGregTechTileEntity gte &&
                    gte.getMetaTileEntity() instanceof ILDEndpoint endpoint) {
                return endpoint;
            }
            return null;
        }

        void bindLoadedEndpoints(Predicate<BlockPos> isBlockLoaded, Function<BlockPos, ILDEndpoint> endpointLookup) {
            if (this.networkList.isEmpty()) {
                return;
            }
            World world = this.worldRef.get();
            for (LongDistanceNetwork ld : this.networkList.toArray(new LongDistanceNetwork[0])) {
                ld.endpoints.clear();
                for (int i = 0; i < ld.endpointPoss.size(); i++) {
                    BlockPos pos = ld.endpointPoss.get(i);
                    if (isBlockLoaded.test(pos)) {
                        ILDEndpoint endpoint = endpointLookup.apply(pos);
                        if (ld.pipeType.isValidPart(endpoint) && endpoint.isValid()) {
                            ld.replaceLoadedEndpoint(pos, endpoint);
                        }
                    }
                }
                if (world != null) {
                    ld.pruneInvalidEndpoints(true);
                }
            }
        }

        public LongDistanceNetwork getNetwork(BlockPos pos) {
            return this.networks.getOrDefault(getChunkPos(pos), Object2ObjectMaps.emptyMap()).get(pos);
        }

        private void putNetwork(BlockPos pos, LongDistanceNetwork network) {
            BlockPos immutablePos = pos.toImmutable();
            long chunkPos = getChunkPos(immutablePos);
            Object2ObjectMap<BlockPos, LongDistanceNetwork> chunkNetworks = this.networks.get(chunkPos);
            if (chunkNetworks == null) {
                chunkNetworks = new Object2ObjectOpenHashMap<>();
                this.networks.put(chunkPos, chunkNetworks);
            }
            chunkNetworks.put(immutablePos, network);
            this.networkList.add(network);
            markDirty();
        }

        private void removeNetwork(BlockPos pos) {
            removeNetwork(pos, true);
        }

        private void removeNetwork(BlockPos pos, boolean markDirty) {
            long chunkPos = getChunkPos(pos);
            Object2ObjectMap<BlockPos, LongDistanceNetwork> chunkNetworks = this.networks.get(chunkPos);
            if (chunkNetworks != null) {
                chunkNetworks.remove(pos);
                if (chunkNetworks.isEmpty()) {
                    this.networks.remove(chunkPos);
                }
            }
            if (markDirty) {
                markDirty();
            }
        }

        @Override
        public void readFromNBT(@NotNull NBTTagCompound nbtTagCompound) {
            boolean wasDirty = isDirty();
            this.networks.clear();
            this.networkList.clear();
            NBTTagList list = nbtTagCompound.getTagList("nets", Constants.NBT.TAG_COMPOUND);
            for (NBTBase nbt : list) {
                NBTTagCompound tag = (NBTTagCompound) nbt;
                String pipeTypeName = tag.getString("class");
                LongDistancePipeType pipeType = LongDistancePipeType.getPipeType(pipeTypeName);
                if (pipeType == null) {
                    GTLog.logger.error("Skipping long distance pipe network with unknown pipe type '{}'",
                            pipeTypeName);
                    continue;
                }
                LongDistanceNetwork ld = pipeType.createNetwork(this);
                this.networkList.add(ld);
                NBTTagList posList = tag.getTagList("pipes", Constants.NBT.TAG_LONG);
                for (NBTBase nbtPos : posList) {
                    BlockPos pos = BlockPos.fromLong(((NBTTagLong) nbtPos).getLong());
                    putNetwork(pos, ld);
                    ld.longDistancePipeBlocks.add(pos);
                }
                NBTTagList endpoints = tag.getTagList("endpoints", Constants.NBT.TAG_LONG);
                byte[] sides = tag.getByteArray("endpointSides");
                for (int i = 0; i < endpoints.tagCount(); i++) {
                    BlockPos pos = BlockPos.fromLong(((NBTTagLong) endpoints.get(i)).getLong());
                    if (!ld.endpointPoss.contains(pos)) {
                        ld.endpointPoss.add(pos);
                        if (i < sides.length && sides[i] >= 0 && sides[i] < EnumFacing.VALUES.length) {
                            ld.endpointSides.put(pos, EnumFacing.VALUES[sides[i]]);
                        }
                    }
                }
                if (tag.hasKey("inPos", Constants.NBT.TAG_LONG) && tag.hasKey("outPos", Constants.NBT.TAG_LONG)) {
                    ld.restoreActivePositions(
                            BlockPos.fromLong(tag.getLong("inPos")),
                            BlockPos.fromLong(tag.getLong("outPos")));
                } else if (tag.hasKey("in", Constants.NBT.TAG_ANY_NUMERIC) &&
                        tag.hasKey("out", Constants.NBT.TAG_ANY_NUMERIC)) {
                    int legacyIn = tag.getInteger("in");
                    int legacyOut = tag.getInteger("out");
                    if (legacyIn >= 0 && legacyIn < ld.endpointPoss.size() &&
                            legacyOut >= 0 && legacyOut < ld.endpointPoss.size()) {
                        ld.restoreActivePositions(ld.endpointPoss.get(legacyIn), ld.endpointPoss.get(legacyOut));
                    }
                }
            }
            setDirty(wasDirty);
        }

        @NotNull
        @Override
        public NBTTagCompound writeToNBT(@NotNull NBTTagCompound nbtTagCompound) {
            pruneAllInvalidEndpoints(false);
            NBTTagList list = new NBTTagList();
            for (LongDistanceNetwork network : this.networkList) {
                NBTTagCompound tag = new NBTTagCompound();
                list.appendTag(tag);

                tag.setString("class", network.getPipeType().getName());
                if (network.activeInputPos != null) {
                    tag.setLong("inPos", network.activeInputPos.toLong());
                    tag.setLong("outPos", network.activeOutputPos.toLong());
                }

                NBTTagList posList = new NBTTagList();
                tag.setTag("pipes", posList);
                for (BlockPos pos : network.longDistancePipeBlocks) {
                    posList.appendTag(new NBTTagLong(pos.toLong()));
                }

                NBTTagList endpoints = new NBTTagList();
                tag.setTag("endpoints", endpoints);
                byte[] sides = new byte[network.endpointPoss.size()];
                for (int i = 0; i < sides.length; i++) {
                    BlockPos pos = network.endpointPoss.get(i);
                    endpoints.appendTag(new NBTTagLong(pos.toLong()));
                    EnumFacing side = network.endpointSides.get(pos);
                    sides[i] = side == null ? -1 : (byte) side.getIndex();
                }
                if (!network.endpointSides.isEmpty()) {
                    tag.setByteArray("endpointSides", sides);
                }
            }
            nbtTagCompound.setTag("nets", list);
            return nbtTagCompound;
        }

        public World getWorld() {
            return this.worldRef.get();
        }
    }
}
