package gregtech.api.pipenet.longdist;

import gregtech.api.pipenet.WorldPipeNet;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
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

public class LongDistanceNetwork {

    // all pipes and endpoints in this net
    private final ObjectOpenHashSet<BlockPos> longDistancePipeBlocks = new ObjectOpenHashSet<>();
    private final LongDistancePipeType pipeType;
    private final WorldData world;
    // stores all connected endpoints, but only the first two are being used
    private final List<ILDEndpoint> endpoints = new ArrayList<>();
    // all endpoint positions, for nbt
    private final List<BlockPos> endpointPoss = new ArrayList<>();
    private int activeInputIndex = -1, activeOutputIndex = -1;
    private @Nullable BlockPos savedActiveInputPos;
    private @Nullable BlockPos savedActiveOutputPos;

    protected LongDistanceNetwork(LongDistancePipeType pipeType, WorldData world) {
        this.pipeType = pipeType;
        this.world = world;
    }

    @Nullable
    public static LongDistanceNetwork get(World world, BlockPos pos) {
        return WorldData.get(world).getNetwork(pos);
    }

    /**
     * Calculates one or more networks based on the given starting points.
     */
    protected void recalculateNetwork(Collection<BlockPos> starts) {
        invalidateNetwork(true);
        new NetworkBuilder(world, this, starts).run();
    }

    /**
     * Called from the {@link NetworkBuilder} to set the gathered data
     */
    protected void setData(Collection<BlockPos> pipes, List<ILDEndpoint> endpoints) {
        invalidateEndpoints();
        this.longDistancePipeBlocks.clear();
        for (BlockPos pos : pipes) {
            this.longDistancePipeBlocks.add(pos.toImmutable());
        }
        this.endpoints.clear();
        this.endpointPoss.clear();
        addEndpoint(endpoints);
        if (this.longDistancePipeBlocks.isEmpty()) {
            invalidateNetwork(false);
            return;
        }
        for (BlockPos pos : this.longDistancePipeBlocks) {
            this.world.putNetwork(pos, this);
        }
    }

    /**
     * Removes the pipe at the given position and recalculates all neighbour positions if necessary
     */
    public void onRemovePipe(BlockPos pos) {
        // remove the network from that pos
        this.longDistancePipeBlocks.remove(pos);
        this.world.removeNetwork(pos);
        if (this.longDistancePipeBlocks.isEmpty()) {
            invalidateNetwork(false);
            return;
        }
        // find amount of neighbour networks
        List<BlockPos> neighbours = new ArrayList<>();
        BlockPos.MutableBlockPos offsetPos = new BlockPos.MutableBlockPos();
        for (EnumFacing facing : EnumFacing.VALUES) {
            offsetPos.setPos(pos).move(facing);
            LongDistanceNetwork network = world.getNetwork(offsetPos);
            if (network == this) {
                neighbours.add(offsetPos.toImmutable());
            }
        }
        if (neighbours.size() > 1) {
            // the pipe had more than 1 neighbour
            // the network might need to be recalculated for each neighbour
            recalculateNetwork(neighbours);
        }
    }

    protected void addEndpoint(ILDEndpoint endpoint) {
        if (!this.endpoints.contains(endpoint)) {
            this.endpoints.add(endpoint);
        }
        BlockPos pos = endpoint.pos().toImmutable();
        if (!this.endpointPoss.contains(pos)) {
            this.endpointPoss.add(pos);
            this.world.markDirty();
        }
    }

    protected void addEndpoint(Collection<ILDEndpoint> endpoints) {
        for (ILDEndpoint endpoint : endpoints) {
            addEndpoint(endpoint);
        }
    }

    public void onRemoveEndpoint(ILDEndpoint endpoint) {
        // invalidate all linked endpoints
        endpoint.invalidateLink();
        BlockPos pos = endpoint.pos();
        this.endpointPoss.remove(pos);
        if (pos.equals(this.savedActiveInputPos) || pos.equals(this.savedActiveOutputPos)) {
            invalidateEndpoints();
        } else {
            clearLiveLinks();
        }
        this.endpoints.remove(endpoint);
        onRemovePipe(pos);
    }

    /**
     * Adds a new pipe to the network
     */
    public void onPlacePipe(BlockPos pos) {
        this.longDistancePipeBlocks.add(pos.toImmutable());
        this.world.putNetwork(pos, this);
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
        if (network == this) return;
        if (getPipeType() != network.getPipeType()) {
            throw new IllegalStateException("Can't merge unequal pipe types, " + getPipeType().getName() + " and " +
                    network.getPipeType().getName() + " !");
        }
        for (BlockPos pos : network.longDistancePipeBlocks) {
            this.world.putNetwork(pos, this);
            this.longDistancePipeBlocks.add(pos);
        }
        for (BlockPos pos : network.endpointPoss) {
            if (!this.endpointPoss.contains(pos)) {
                this.endpointPoss.add(pos);
            }
        }
        addEndpoint(network.endpoints);
        clearLiveLinks();
        network.invalidateNetwork(false);
    }

    /**
     * invalidate this network
     */
    protected void invalidateNetwork(boolean removeFromWorld) {
        if (removeFromWorld) {
            for (BlockPos pos : this.longDistancePipeBlocks) {
                this.world.removeNetwork(pos);
            }
        }
        this.longDistancePipeBlocks.clear();
        this.world.networkList.remove(this);
        invalidateEndpoints();
        this.endpoints.clear();
        this.endpointPoss.clear();
    }

    public void invalidateEndpoints() {
        this.savedActiveInputPos = null;
        this.savedActiveOutputPos = null;
        clearLiveLinks();
        this.world.markDirty();
    }

    private void clearLiveLinks() {
        this.activeInputIndex = -1;
        this.activeOutputIndex = -1;
        for (ILDEndpoint endpoint : this.endpoints) {
            endpoint.invalidateLink();
        }
    }

    private void resolveLoadedEndpoints() {
        World backingWorld = this.world.getWorld();
        boolean removed = false;
        for (int i = this.endpoints.size() - 1; i >= 0; i--) {
            ILDEndpoint endpoint = this.endpoints.get(i);
            if (!isEndpointLoaded(endpoint, backingWorld)) {
                endpoint.invalidateLink();
                this.endpoints.remove(i);
                removed = true;
            }
        }
        if (removed) clearLiveLinks();
        if (backingWorld != null && this.endpoints.size() < this.endpointPoss.size()) {
            for (BlockPos pos : this.endpointPoss) {
                if (!backingWorld.isBlockLoaded(pos, false)) continue;
                ILDEndpoint resolved = ILDEndpoint.tryGet(backingWorld, pos);
                if (resolved != null && resolved.isValid() && !this.endpoints.contains(resolved)) {
                    this.endpoints.add(resolved);
                }
            }
        }
        if ((this.activeInputIndex < 0 || this.activeOutputIndex < 0) &&
                this.savedActiveInputPos != null && this.savedActiveOutputPos != null) {
            int input = -1, output = -1;
            for (int i = 0; i < this.endpoints.size(); i++) {
                ILDEndpoint endpoint = this.endpoints.get(i);
                if (endpoint.isInput() && this.savedActiveInputPos.equals(endpoint.pos())) input = i;
                if (endpoint.isOutput() && this.savedActiveOutputPos.equals(endpoint.pos())) output = i;
            }
            if (input >= 0 && output >= 0 && input != output) {
                this.activeInputIndex = input;
                this.activeOutputIndex = output;
            }
        }
    }

    private static boolean isEndpointLoaded(ILDEndpoint endpoint, @Nullable World world) {
        return endpoint.isValid() && (world == null || world.isBlockLoaded(endpoint.pos(), false));
    }

    @Nullable
    public ILDEndpoint getOtherEndpoint(ILDEndpoint endpoint) {
        resolveLoadedEndpoints();
        // return null for invalid network configurations
        if (!isValid() || (!endpoint.isInput() && !endpoint.isOutput()) ||
                !isEndpointLoaded(endpoint, this.world.getWorld())) return null;

        // check if endpoint really exists in this network
        int thisIndex = this.endpoints.indexOf(endpoint);
        if (thisIndex < 0) {
            // endpoint not found in this network, something is wrong, recalculate network
            recalculateNetwork(Collections.singleton(endpoint.getPos()));
            return null;
        }

        if (!isIOIndexInvalid()) {
            // there is an active input and output endpoint
            ILDEndpoint in = this.endpoints.get(this.activeInputIndex);
            ILDEndpoint out = this.endpoints.get(this.activeOutputIndex);
            if (!this.pipeType.satisfiesMinLength(in, out)) {
                invalidateEndpoints();
            } else if (in == endpoint) {
                return out;
            } else if (out == endpoint) {
                return in;
            } else {
                return null;
            }
        } else if (this.activeInputIndex >= 0 || this.activeOutputIndex >= 0) {
            invalidateEndpoints();
        }

        // find a valid endpoint in this net
        int otherIndex = find(endpoint);
        if (otherIndex >= 0) {
            // found other endpoint
            ILDEndpoint other = this.endpoints.get(otherIndex);
            // set active endpoints
            this.activeOutputIndex = endpoint.isOutput() ? thisIndex : otherIndex;
            this.activeInputIndex = endpoint.isInput() ? thisIndex : otherIndex;
            this.savedActiveInputPos = this.endpoints.get(this.activeInputIndex).pos().toImmutable();
            this.savedActiveOutputPos = this.endpoints.get(this.activeOutputIndex).pos().toImmutable();
            this.world.markDirty();
            return other;
        }
        return null;
    }

    private int find(ILDEndpoint endpoint) {
        World backingWorld = this.world.getWorld();
        for (int i = 0; i < this.endpoints.size(); i++) {
            ILDEndpoint other = this.endpoints.get(i);
            if (endpoint != other &&
                    isEndpointLoaded(other, backingWorld) &&
                    (endpoint.isInput() ? other.isOutput() : other.isInput()) &&
                    this.pipeType.satisfiesMinLength(endpoint, other)) {
                // found valid endpoint with minimum distance
                return i;
            }
        }
        return -1;
    }

    public boolean isIOIndexInvalid() {
        if (this.activeInputIndex < 0 || this.activeInputIndex >= this.endpoints.size() ||
                this.activeOutputIndex < 0 || this.activeOutputIndex >= this.endpoints.size() ||
                this.activeInputIndex == this.activeOutputIndex) return true;
        ILDEndpoint in = this.endpoints.get(this.activeInputIndex);
        ILDEndpoint out = this.endpoints.get(this.activeOutputIndex);
        World backingWorld = this.world.getWorld();
        return !isEndpointLoaded(in, backingWorld) || !isEndpointLoaded(out, backingWorld) ||
                !in.isInput() || !out.isOutput();
    }

    public ILDEndpoint getActiveInputIndex() {
        resolveLoadedEndpoints();
        return isIOIndexInvalid() ? null : this.endpoints.get(this.activeInputIndex);
    }

    public ILDEndpoint getActiveOutputIndex() {
        resolveLoadedEndpoints();
        return isIOIndexInvalid() ? null : this.endpoints.get(this.activeOutputIndex);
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
        return this.endpointPoss.isEmpty() ? this.endpoints.size() :
                Math.max(this.endpoints.size(), this.endpointPoss.size());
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
        return getEndpointAmount() > 1;
    }

    public LongDistancePipeType getPipeType() {
        return pipeType;
    }

    /**
     * Stores all pipe data for a world/dimension
     */
    public static class WorldData extends WorldSavedData {

        // A chunk pos to block pos to network map map
        private final Long2ObjectMap<Object2ObjectMap<BlockPos, LongDistanceNetwork>> networks = new Long2ObjectOpenHashMap<>();
        // All existing networks in this world
        private final ObjectOpenHashSet<LongDistanceNetwork> networkList = new ObjectOpenHashSet<>();
        private WeakReference<World> worldRef = new WeakReference<>(null);

        public WorldData(String name) {
            super(name);
        }

        public static WorldData get(World world) {
            String DATA_ID = WorldPipeNet.getDataID("long_dist_pipe", world);
            WorldData netWorldData = (WorldData) world.loadData(WorldData.class, DATA_ID);
            if (netWorldData == null) {
                netWorldData = new WorldData(DATA_ID);
                world.setData(DATA_ID, netWorldData);
            }
            netWorldData.setWorldAndInit(world);
            return netWorldData;
        }

        @Nullable
        public static WorldData getExisting(World world) {
            String DATA_ID = WorldPipeNet.getDataID("long_dist_pipe", world);
            return (WorldData) world.loadData(WorldData.class, DATA_ID);
        }

        public void onWorldUnload() {
            for (LongDistanceNetwork ld : this.networkList) {
                ld.clearLiveLinks();
                ld.endpoints.clear();
            }
            this.worldRef.clear();
            markDirty();
        }

        public void onEndpointUnload(ILDEndpoint endpoint) {
            LongDistanceNetwork network = getNetwork(endpoint.pos());
            if (network == null) return;
            for (int i = 0; i < network.endpoints.size(); i++) {
                if (network.endpoints.get(i) == endpoint) {
                    network.clearLiveLinks();
                    network.endpoints.remove(i);
                    return;
                }
            }
        }

        private static long getChunkPos(BlockPos pos) {
            return ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        }

        /**
         * set world and load all endpoints
         */
        protected void setWorldAndInit(World world) {
            if (this.worldRef.get() != world) {
                this.worldRef = new WeakReference<>(world);
                for (LongDistanceNetwork ld : this.networkList) {
                    ld.resolveLoadedEndpoints();
                }
            }
        }

        public LongDistanceNetwork getNetwork(BlockPos pos) {
            return this.networks.getOrDefault(getChunkPos(pos), Object2ObjectMaps.emptyMap()).get(pos);
        }

        private void putNetwork(BlockPos pos, LongDistanceNetwork network) {
            long chunkPos = getChunkPos(pos);
            Object2ObjectMap<BlockPos, LongDistanceNetwork> chunkNetworks = this.networks.get(chunkPos);
            if (chunkNetworks == null) {
                chunkNetworks = new Object2ObjectOpenHashMap<>();
                this.networks.put(chunkPos, chunkNetworks);
            }
            chunkNetworks.put(pos.toImmutable(), network);
            this.networkList.add(network);
            markDirty();
        }

        private void removeNetwork(BlockPos pos) {
            long chunkPos = getChunkPos(pos);
            Object2ObjectMap<BlockPos, LongDistanceNetwork> chunkNetworks = this.networks.get(chunkPos);
            if (chunkNetworks != null) {
                chunkNetworks.remove(pos);
                if (chunkNetworks.isEmpty()) {
                    this.networks.remove(chunkPos);
                }
            }
            markDirty();
        }

        @Override
        public void readFromNBT(@NotNull NBTTagCompound nbtTagCompound) {
            boolean dirty = isDirty();
            this.networks.clear();
            this.networkList.clear();
            NBTTagList list = nbtTagCompound.getTagList("nets", Constants.NBT.TAG_COMPOUND);
            for (NBTBase nbt : list) {
                NBTTagCompound tag = (NBTTagCompound) nbt;
                LongDistancePipeType pipeType = LongDistancePipeType.getPipeType(tag.getString("class"));
                LongDistanceNetwork ld = pipeType.createNetwork(this);
                this.networkList.add(ld);
                NBTTagList posList = tag.getTagList("pipes", Constants.NBT.TAG_LONG);
                for (NBTBase nbtPos : posList) {
                    BlockPos pos = BlockPos.fromLong(((NBTTagLong) nbtPos).getLong());
                    putNetwork(pos, ld);
                    ld.longDistancePipeBlocks.add(pos);
                }
                NBTTagList endpoints = tag.getTagList("endpoints", Constants.NBT.TAG_LONG);
                for (NBTBase nbtPos : endpoints) {
                    BlockPos pos = BlockPos.fromLong(((NBTTagLong) nbtPos).getLong());
                    if (!ld.endpointPoss.contains(pos)) {
                        ld.endpointPoss.add(pos);
                    }
                }
                int input = tag.getInteger("in");
                int output = tag.getInteger("out");
                if (input != output && input >= 0 && input < ld.endpointPoss.size() &&
                        output >= 0 && output < ld.endpointPoss.size()) {
                    ld.savedActiveInputPos = ld.endpointPoss.get(input).toImmutable();
                    ld.savedActiveOutputPos = ld.endpointPoss.get(output).toImmutable();
                }
            }
            setDirty(dirty);
        }

        @NotNull
        @Override
        public NBTTagCompound writeToNBT(@NotNull NBTTagCompound nbtTagCompound) {
            NBTTagList list = new NBTTagList();
            for (LongDistanceNetwork network : this.networkList) {
                NBTTagCompound tag = new NBTTagCompound();
                list.appendTag(tag);

                String name = network.getPipeType().getName();
                tag.setString("class", name);
                boolean livePair = !network.isIOIndexInvalid();
                BlockPos input = livePair ? network.endpoints.get(network.activeInputIndex).pos() :
                        network.savedActiveInputPos;
                BlockPos output = livePair ? network.endpoints.get(network.activeOutputIndex).pos() :
                        network.savedActiveOutputPos;
                tag.setInteger("in", network.endpointPoss.indexOf(input));
                tag.setInteger("out", network.endpointPoss.indexOf(output));

                NBTTagList posList = new NBTTagList();
                tag.setTag("pipes", posList);
                for (BlockPos pos : network.longDistancePipeBlocks) {
                    posList.appendTag(new NBTTagLong(pos.toLong()));
                }

                NBTTagList endpoints = new NBTTagList();
                tag.setTag("endpoints", endpoints);
                for (BlockPos endpointPos : network.endpointPoss) {
                    endpoints.appendTag(new NBTTagLong(endpointPos.toLong()));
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
