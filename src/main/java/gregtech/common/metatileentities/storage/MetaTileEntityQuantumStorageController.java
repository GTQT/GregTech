package gregtech.common.metatileentities.storage;

import gregtech.api.GTValues;
import gregtech.api.capability.DualHandler;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IFilter;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.INotifiableHandler;
import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.IQuantumStorage;
import gregtech.api.capability.impl.EnergyContainerList;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.ITieredMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.Textures;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRedstoneComparator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import static gregtech.api.capability.IQuantumStorage.Type.ENERGY;
import static gregtech.api.capability.IQuantumStorage.Type.PROXY;
import static gregtech.api.capability.IQuantumStorage.Type.VALUES;

public class MetaTileEntityQuantumStorageController extends MetaTileEntity implements IQuantumController {

    private static final int MAX_DISTANCE_RADIUS = 16;
    private final Map<BlockPos, Object> memberChunks = new HashMap<>();
    private final List<IEnergyContainer> energyContainers = new ArrayList<>();
    private final Map<IQuantumStorage.Type, Set<BlockPos>> typePosMap = new EnumMap<>(IQuantumStorage.Type.class);
    private final BlockPos[] bounds = new BlockPos[2];
    private final QuantumControllerHandler handler = new QuantumControllerHandler();
    private final Object inventoryIdentity = new Object();
    private boolean needsRebuild = true;
    private boolean rebuildingNetwork;
    private EnergyContainerList energyHandler = new EnergyContainerList(Collections.emptyList());
    /** The "definitive" set of positions of storage instances */
    private Set<BlockPos> storagePositions = new HashSet<>();
    private Map<BlockPos, WeakReference<IQuantumStorage<?>>> activeMembers = new HashMap<>();
    private final Map<BlockPos, WeakReference<IQuantumStorage<?>>> notifiedInactiveProxies = new HashMap<>();
    private long energyConsumption = 0;
    private boolean isDead = false;
    private boolean unloaded;
    private boolean replacedController;
    private boolean isPowered = false;

    public MetaTileEntityQuantumStorageController(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
        for (var type : VALUES) {
            typePosMap.put(type, new HashSet<>());
        }
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityQuantumStorageController(metaTileEntityId);
    }

    @Override
    public void update() {
        super.update();
        if (getWorld().isRemote || !isQuantumOnline()) return;

        if (getOffsetTimer() % 10 == 0) {
            refreshUnloadedChunks();
            boolean isPowered = energyHandler.getEnergyStored() > energyConsumption && energyConsumption > 0;
            if (isPowered) energyHandler.removeEnergy(energyConsumption);

            if (isPowered != this.isPowered) {
                this.isPowered = isPowered;
                if (!isPowered) handler.markDirty();

                writeCustomData(GregtechDataCodes.UPDATE_ENERGY, buf -> {
                    buf.writeBoolean(this.isPowered);
                    buf.writeBlockPos(this.bounds[0] != null ? this.bounds[0] : getPos());
                    buf.writeBlockPos(this.bounds[1] != null ? this.bounds[1] : getPos());
                });
                onHandlerUpdate();
            }
        }
    }

    public boolean isPowered() {
        return isPowered && isQuantumOnline();
    }

    @Override
    public boolean isQuantumOnline() {
        if (!isValid() || isDead || unloaded) return false;
        World world = getWorld();
        BlockPos pos = getPos();
        return world instanceof WorldServer ? GTUtility.getOnlineTileEntity(world, pos) == getHolder() :
                GTUtility.isChunkOnline(world, pos);
    }

    @Override
    public void receiveCustomData(int dataId, @NotNull PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == GregtechDataCodes.UPDATE_ENERGY) {
            this.isPowered = buf.readBoolean();
            getWorld().markBlockRangeForRenderUpdate(buf.readBlockPos(), buf.readBlockPos());
            scheduleRenderUpdate();
        } else if (dataId == GregtechDataCodes.UPDATE_ENERGY_PER) {
            this.energyConsumption = buf.readLong();
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        var front = isPowered() ?
                Textures.QUANTUM_CONTROLLER_FRONT_ACTIVE :
                Textures.QUANTUM_CONTROLLER_FRONT_INACTIVE;
        var sides = isPowered() ?
                Textures.QUANTUM_CONTROLLER_ACTIVE :
                Textures.QUANTUM_CONTROLLER_INACTIVE;

        var newPipeline = ArrayUtils.add(pipeline,
                new ColourMultiplier(GTUtility.convertRGBtoOpaqueRGBA_CL(getPaintingColorForRendering())));

        front.renderSided(getFrontFacing(), renderState, translation, newPipeline);

        for (EnumFacing facing : EnumFacing.VALUES) {
            if (facing == getFrontFacing()) continue;
            sides.renderSided(facing, renderState, translation, newPipeline);
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(Textures.QUANTUM_CONTROLLER_ACTIVE.getParticleSprite(), getPaintingColorForRendering());
    }

    @Override
    protected boolean openGUIOnRightClick() {
        return false; // todo use mui2 for ui?
    }

    @Override
    public boolean isValidFrontFacing(EnumFacing facing) {
        return true;
    }

    @Nullable
    private IQuantumStorage<?> getValidStorage(BlockPos pos, @Nullable IQuantumStorage<?> storage) {
        World world = getWorld();
        if (world == null || world.isRemote || !GTUtility.isChunkOnline(world, pos) || storage == null ||
                !storage.isQuantumOnline() || !getPos().equals(storage.getControllerPos()) ||
                storage instanceof MetaTileEntity mte && !mte.isValid()) {
            return null;
        }
        return storage;
    }

    @Nullable
    private IQuantumStorage<?> findOwnedStorage(BlockPos pos) {
        World world = getWorld();
        if (world == null || world.isRemote) return null;
        MetaTileEntity tile = GTUtility.getOnlineMetaTileEntity(world, pos);
        return tile instanceof IQuantumStorage<?> storage && tile.isValid() &&
                getPos().equals(storage.getControllerPos()) ? storage : null;
    }

    @Nullable
    private IQuantumStorage<?> findStorage(BlockPos pos) {
        IQuantumStorage<?> storage = findOwnedStorage(pos);
        return storage != null && storage.isQuantumOnline() ? storage : null;
    }

    @Nullable
    private IQuantumStorage<?> getActiveStorage(BlockPos pos) {
        return activeMembers.containsKey(pos) ? findStorage(pos) : null;
    }

    @Nullable
    public final IQuantumStorage<?> getStorage(BlockPos pos) {
        if (rebuildingNetwork || !isQuantumOnline()) return null;
        refreshUnloadedChunks();
        return getActiveStorage(pos);
    }

    public static void tryFindNetwork(IQuantumStorage<?> member) {
        World world = member.getWorld();
        if (world == null || world.isRemote || !member.isQuantumOnline() || member.isConnected()) return;
        if (!GTUtility.isChunkOnline(world, member.getPos())) return;

        for (EnumFacing side : EnumFacing.VALUES) {
            BlockPos neighbor = member.getPos().offset(side);
            MetaTileEntity tile = GTUtility.getOnlineMetaTileEntity(world, neighbor);
            if (tile == null || !tile.isValid()) continue;

            IQuantumController candidate;
            if (tile instanceof IQuantumStorage<?> storage) {
                BlockPos ownerPos = storage.getControllerPos();
                if (ownerPos == null || !storage.isQuantumOnline()) continue;
                MetaTileEntity ownerTile = GTUtility.getOnlineMetaTileEntity(world, ownerPos);
                if (!(ownerTile instanceof IQuantumController owner) || !ownerTile.isValid() ||
                        !owner.isQuantumOnline()) continue;
                boolean active = owner.isActiveStorage(neighbor);
                if (member.isConnected()) return;
                if (!active) continue;
                candidate = owner;
            } else if (tile instanceof IQuantumController owner) {
                candidate = owner;
            } else {
                continue;
            }
            if (candidate.isQuantumOnline() && candidate.canConnect(member)) {
                candidate.rebuildNetwork();
                if (member.isConnected()) return;
            }
        }

        if (!(world instanceof WorldServer server)) return;
        for (EnumFacing side : EnumFacing.VALUES) {
            BlockPos neighbor = member.getPos().offset(side);
            MetaTileEntity tile = getQueuedMetaTileEntity(server, neighbor);
            if (tile instanceof MetaTileEntityQuantumStorageController owner) {
                if (owner.canRegisterPendingMember(member)) owner.needsRebuild = true;
                continue;
            }

            boolean neighborQueued = tile != null;
            if (!neighborQueued) tile = GTUtility.getOnlineMetaTileEntity(world, neighbor);
            if (!(tile instanceof IQuantumStorage<?> storage) || !tile.isValid() || !storage.isQuantumOnline()) {
                continue;
            }
            BlockPos ownerPos = storage.getControllerPos();
            if (ownerPos == null) continue;
            MetaTileEntity ownerTile = getQueuedMetaTileEntity(server, ownerPos);
            if (ownerTile == null && neighborQueued) ownerTile = GTUtility.getOnlineMetaTileEntity(server, ownerPos);
            if (ownerTile instanceof MetaTileEntityQuantumStorageController owner && owner.containsStorage(neighbor) &&
                    owner.canRegisterPendingMember(member)) {
                owner.needsRebuild = true;
            }
        }
    }

    @Nullable
    private static MetaTileEntity getQueuedMetaTileEntity(WorldServer world, BlockPos pos) {
        if (world.isOutsideBuildHeight(pos)) return null;
        Chunk chunk = world.getChunkProvider().loadedChunks.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
        if (chunk == null || !chunk.isLoaded() || !chunk.unloadQueued) return null;
        TileEntity tile = chunk.getTileEntity(pos, Chunk.EnumCreateEntityType.CHECK);
        return tile instanceof IGregTechTileEntity holder ? holder.getMetaTileEntity() : null;
    }

    private boolean canRegisterPendingMember(IQuantumStorage<?> member) {
        return isValid() && !isDead && !unloaded && isInRange(member.getPos());
    }

    @Override
    public boolean canConnect(IQuantumStorage<?> storage) {
        return isQuantumOnline() && isInRange(storage.getPos());
    }

    @Override
    public boolean containsStorage(BlockPos pos) {
        return storagePositions.contains(pos);
    }

    @Override
    public boolean isActiveStorage(BlockPos pos) {
        if (rebuildingNetwork || !isQuantumOnline()) return false;
        refreshUnloadedChunks();
        return getActiveStorage(pos) != null;
    }

    @Override
    public Object getInventoryIdentity() {
        return inventoryIdentity;
    }

    private boolean isInRange(BlockPos pos) {
        return isInRange(getPos(), pos);
    }

    private static boolean isInRange(BlockPos origin, BlockPos pos) {
        return Math.abs((long) origin.getX() - pos.getX()) <= MAX_DISTANCE_RADIUS &&
                Math.abs((long) origin.getY() - pos.getY()) <= MAX_DISTANCE_RADIUS &&
                Math.abs((long) origin.getZ() - pos.getZ()) <= MAX_DISTANCE_RADIUS;
    }

    @Override
    public void onRemoval() {
        disconnectStorages();
    }

    @Override
    protected void onReplaced(@Nullable MetaTileEntity replacement) {
        disconnectStorages();
        if (replacement instanceof MetaTileEntityQuantumStorageController controller) {
            controller.replacedController = true;
        }
    }

    private void disconnectStorages() {
        World world = getWorld();
        if (world == null || world.isRemote) return;

        isDead = true;
        for (BlockPos pos : storagePositions) {
            IQuantumStorage<?> storage = findStorage(pos);
            if (storage != null) {
                storage.setDisconnected();
            }
        }
        storagePositions.clear();
        clearOnlineMembers();
    }

    @Override
    public void onPlacement(@Nullable EntityLivingBase placer) {
        super.onPlacement(placer);
        World world = getWorld();
        if (world == null || world.isRemote) return;
        storagePositions.clear();
        rebuildNetwork();
    }

    @Override
    public void onLoad() {
        unloaded = false;
        super.onLoad();
        if (replacedController) {
            storagePositions.clear();
            replacedController = false;
        }
        rebuildNetwork(true);
    }

    @Override
    public void onUnload() {
        super.onUnload();
        unloaded = true;
        clearOnlineMembers();
    }

    private void clearOnlineMembers() {
        activeMembers.clear();
        notifiedInactiveProxies.clear();
        memberChunks.clear();
        handler.markDirty();
        energyContainers.clear();
        energyHandler = new EnergyContainerList(Collections.emptyList());
        typePosMap.values().forEach(Set::clear);
    }

    @Override
    public void onMemberUnloaded(BlockPos pos, IQuantumStorage<?> member) {
        World world = getWorld();
        if (world == null || world.isRemote || !isQuantumOnline() || !containsStorage(pos)) return;
        IQuantumStorage<?> current = findStorage(pos);
        if (current != null && current != member) {
            // Removing a pending holder can reveal the still-valid holder in the chunk.
            WeakReference<IQuantumStorage<?>> active = activeMembers.get(pos);
            if (active == null || active.get() != member) return;
        }
        activeMembers.remove(pos);
        needsRebuild = true;
        handler.markDirty();
    }

    @Override
    public void onMemberLoaded(BlockPos pos, IQuantumStorage<?> member) {
        if (!isQuantumOnline() || !containsStorage(pos) || findStorage(pos) != member) return;
        needsRebuild = true;
        handler.markDirty();
    }

    @Override
    public void rebuildNetwork() {
        rebuildNetwork(false);
    }

    private void rebuildNetwork(boolean loading) {
        World world = getWorld();
        if (rebuildingNetwork || world == null || world.isRemote) return;
        if (!isQuantumOnline()) {
            needsRebuild = true;
            return;
        }

        Set<BlockPos> inactiveProxies = new HashSet<>();
        Set<BlockPos> disconnect = new HashSet<>();
        rebuildingNetwork = true;
        needsRebuild = false;
        try {
            rebuildTopology(world, loading, disconnect);
            handler.markDirty();
            calculateEnergyUsage(inactiveProxies);
            notifiedInactiveProxies.keySet().retainAll(inactiveProxies);
            markDirty();
        } finally {
            rebuildingNetwork = false;
        }

        for (BlockPos pos : disconnect) {
            if (containsStorage(pos)) continue;
            IQuantumStorage<?> storage = findStorage(pos);
            if (storage != null) {
                storage.setDisconnected();
            }
        }
        onHandlerUpdate();
        for (BlockPos pos : inactiveProxies) {
            if (!containsStorage(pos) || activeMembers.containsKey(pos)) continue;
            IQuantumStorage<?> storage = findStorage(pos);
            if (storage == null || storage.getType() != PROXY) continue;
            WeakReference<IQuantumStorage<?>> notified = notifiedInactiveProxies.get(pos);
            if (notified != null && notified.get() == storage) continue;
            notifiedInactiveProxies.put(pos, new WeakReference<>(storage));
            notifyCapabilityNeighbors(world, pos);
        }
    }

    private void rebuildTopology(World world, boolean loading, Set<BlockPos> disconnect) {
        Set<BlockPos> oldPositions = storagePositions;
        Map<BlockPos, WeakReference<IQuantumStorage<?>>> onlineMembers = new HashMap<>();
        memberChunks.clear();

        BlockPos origin = getPos();
        Queue<BlockPos> searchQueue = new ArrayDeque<>();
        Set<BlockPos> checked = new HashSet<>();
        checked.add(origin);
        for (EnumFacing side : EnumFacing.VALUES) {
            searchQueue.add(origin.offset(side));
        }

        int minX = origin.getX();
        int minY = origin.getY();
        int minZ = origin.getZ();
        int maxX = minX;
        int maxY = minY;
        int maxZ = minZ;

        while (!searchQueue.isEmpty()) {
            BlockPos pos = searchQueue.remove();
            if (!checked.add(pos) || !isInRange(pos)) continue;
            MetaTileEntity mte = GTUtility.getOnlineMetaTileEntity(world, pos);
            if (mte == null && !GTUtility.isChunkOnline(world, pos)) {
                // A chunk on the search boundary may contain new members when it returns.
                memberChunks.put(getChunkOrigin(pos), null);
                continue;
            }
            if (!(mte instanceof IQuantumStorage<?> storage) || !mte.isValid() || !storage.isQuantumOnline()) {
                continue;
            }
            if (hasOtherOwner(world, storage)) continue;

            storage.setConnected(this);
            if (getValidStorage(pos, storage) == null) continue;
            onlineMembers.put(pos, new WeakReference<>(storage));

            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());

            for (EnumFacing side : EnumFacing.VALUES) {
                BlockPos adjacent = pos.offset(side);
                if (!checked.contains(adjacent)) searchQueue.add(adjacent);
            }
        }

        bounds[0] = new BlockPos(minX, minY, minZ);
        bounds[1] = new BlockPos(maxX, maxY, maxZ);

        Set<BlockPos> deferredOld = new HashSet<>();
        Set<BlockPos> ownedPositions = new HashSet<>(onlineMembers.keySet());
        Queue<BlockPos> retained = new ArrayDeque<>(onlineMembers.keySet());
        retained.add(origin);
        for (BlockPos pos : oldPositions) {
            if (onlineMembers.containsKey(pos)) continue;
            IQuantumStorage<?> storage = findOwnedStorage(pos);
            boolean online = storage != null && storage.isQuantumOnline();
            if (online) disconnect.add(pos);
            if (isInRange(pos) && (online || !GTUtility.isChunkOnline(world, pos) || loading && storage != null)) {
                deferredOld.add(pos);
            }
        }
        while (!retained.isEmpty()) {
            BlockPos pos = retained.remove();
            for (EnumFacing side : EnumFacing.VALUES) {
                BlockPos adjacent = pos.offset(side);
                if (deferredOld.remove(adjacent)) {
                    ownedPositions.add(adjacent);
                    disconnect.remove(adjacent);
                    retained.add(adjacent);
                }
            }
        }

        activeMembers = onlineMembers;
        storagePositions = ownedPositions;
    }

    private boolean hasOtherOwner(World world, IQuantumStorage<?> storage) {
        BlockPos ownerPos = storage.getControllerPos();
        if (ownerPos == null || getPos().equals(ownerPos)) return false;
        if (!GTUtility.isChunkOnline(world, ownerPos)) {
            // Retry when a plausible former owner can be checked without loading its chunk.
            if (!world.isOutsideBuildHeight(ownerPos) && isInRange(storage.getPos(), ownerPos)) {
                memberChunks.put(getChunkOrigin(ownerPos), null);
            }
            return true;
        }
        MetaTileEntity tile = GTUtility.getOnlineMetaTileEntity(world, ownerPos);
        return tile instanceof IQuantumController owner && tile.isValid() && owner.containsStorage(storage.getPos());
    }

    @Override
    public void onHandlerUpdate() {
        World world = getWorld();
        if (rebuildingNetwork || world == null || world.isRemote || !isQuantumOnline()) return;
        notifyCapabilityNeighbors(world, getPos());
        for (BlockPos pos : new ArrayList<>(typePosMap.get(PROXY))) {
            if (getActiveStorage(pos) != null) notifyCapabilityNeighbors(world, pos);
        }
    }

    static void notifyCapabilityNeighbors(@Nullable World world, @Nullable BlockPos pos) {
        if (world == null || world.isRemote || pos == null || !GTUtility.isChunkOnline(world, pos)) return;
        for (EnumFacing side : EnumFacing.VALUES) {
            BlockPos neighbor = pos.offset(side);
            TileEntity tile = GTUtility.getOnlineTileEntity(world, neighbor);
            if (tile == null || tile.isInvalid()) continue;

            Block block;
            if (world instanceof WorldServer server) {
                Chunk chunk = GTUtility.getOnlineChunk(server, neighbor);
                if (chunk == null) continue;
                block = chunk.getBlockState(neighbor).getBlock();
            } else {
                block = world.getBlockState(neighbor).getBlock();
            }
            if (block instanceof BlockRedstoneComparator) continue;
            if (block instanceof BlockPipe<?, ?, ?> pipeBlock) {
                pipeBlock.onNeighborCapabilityChange(world, neighbor, pos);
            } else {
                block.onNeighborChange(world, neighbor, pos);
            }
        }
    }

    private void refreshUnloadedChunks() {
        if (needsRebuild) {
            rebuildNetwork();
            return;
        }
        World world = getWorld();
        for (var memberChunk : memberChunks.entrySet()) {
            if (getMemberChunk(world, memberChunk.getKey()) != memberChunk.getValue()) {
                rebuildNetwork();
                return;
            }
        }
    }

    @Nullable
    private static Object getMemberChunk(World world, BlockPos pos) {
        return world instanceof WorldServer server ? GTUtility.getOnlineChunk(server, pos) :
                GTUtility.isChunkOnline(world, pos) ? world : null;
    }

    private static BlockPos getChunkOrigin(BlockPos pos) {
        return new BlockPos(pos.getX() & ~15, 0, pos.getZ() & ~15);
    }

    private void calculateEnergyUsage(Set<BlockPos> inactiveProxies) {
        World world = getWorld();
        typePosMap.values().forEach(Set::clear);
        energyContainers.clear();
        energyConsumption = 0;
        for (BlockPos pos : storagePositions) {
            BlockPos chunkOrigin = getChunkOrigin(pos);
            if (!memberChunks.containsKey(chunkOrigin)) {
                memberChunks.put(chunkOrigin, getMemberChunk(world, chunkOrigin));
            }
            IQuantumStorage<?> storage = findStorage(pos);
            if (storage == null) continue;
            if (!activeMembers.containsKey(pos)) {
                if (storage.getType() == PROXY) inactiveProxies.add(pos);
                continue;
            }
            typePosMap.get(storage.getType()).add(pos);
            energyConsumption += getTypeEnergy(storage);
            if (storage.getType() == ENERGY) {
                energyContainers.add((IEnergyContainer) storage.getTypeValue());
            }
        }
        energyHandler = new EnergyContainerList(energyContainers);
        writeCustomData(GregtechDataCodes.UPDATE_ENERGY_PER, buf -> buf.writeLong(energyConsumption));
    }

    public long getTypeEnergy(IQuantumStorage<?> storage) {
        return switch (storage.getType()) {
            case ITEM, FLUID -> {
                int tier = storage instanceof ITieredMetaTileEntity tieredMTE ? tieredMTE.getTier() : 1;
                yield tier > 5 ?
                        GTValues.VH[GTValues.HV] :
                        GTValues.VH[GTValues.LV];
            }
            case PROXY -> 8L;
            case EXTENDER -> 2L;
            case ENERGY -> 1L;
        };
    }

    @Override
    public int getCount(IQuantumStorage.Type type) {
        return typePosMap.get(type).size();
    }

    public final long getEnergyUsage() {
        return energyConsumption;
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeBoolean(this.isPowered);
        buf.writeLong(this.energyConsumption);
    }

    @Override
    public void receiveInitialSyncData(@NotNull PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.isPowered = buf.readBoolean();
        this.energyConsumption = buf.readLong();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        NBTTagCompound tagCompound = super.writeToNBT(data);
        NBTTagList list = new NBTTagList();
        for (BlockPos pos : storagePositions) {
            list.appendTag(new NBTTagLong(pos.toLong()));
        }
        tagCompound.setTag("StorageInstances", list);
        if (bounds[0] != null && bounds[1] != null) {
            tagCompound.setLong("MinBound", bounds[0].toLong());
            tagCompound.setLong("MaxBound", bounds[1].toLong());
        }
        tagCompound.setBoolean("isPowered", this.isPowered);
        return tagCompound;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        NBTTagList list = data.getTagList("StorageInstances", Constants.NBT.TAG_LONG);
        for (int i = 0; i < list.tagCount(); i++) {
            storagePositions.add(BlockPos.fromLong(((NBTTagLong) list.get(i)).getLong()));
        }
        if (data.hasKey("MinBound", Constants.NBT.TAG_LONG) && data.hasKey("MaxBound", Constants.NBT.TAG_LONG)) {
            this.bounds[0] = BlockPos.fromLong(data.getLong("MinBound"));
            this.bounds[1] = BlockPos.fromLong(data.getLong("MaxBound"));
        }
        this.isPowered = data.getBoolean("isPowered");
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getCapability(@NotNull Capability<T> capability, EnumFacing side) {
        if (isPowered()) {
            if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && handler.getSlots() > 0) {
                return (T) handler.getItemDelegate();
            } else if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && handler.getTanks() > 0) {
                return (T) handler.getFluidDelegate();
            }
        }

        return super.getCapability(capability, side);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        tooltip.add(I18n.format("gregtech.machine.quantum_chest.tooltip"));
    }

    @Override
    public DualHandler getHandler() {
        return this.handler;
    }

    private class QuantumControllerHandler extends DualHandler {

        private static final IItemHandlerModifiable EMPTY_ITEM = new ItemHandlerList();
        private static final IMultipleTankHandler EMPTY_TANK = new FluidTankList(false);
        private static final IFluidTankProperties[] NO_PROPERTIES = new IFluidTankProperties[0];

        private final IItemHandlerModifiable itemView = new LiveItemHandler();
        private final IMultipleTankHandler fluidView = new LiveFluidHandler();
        private final ITankEntry emptyEntry = new LiveTankEntry(-1, 0, 0);
        private List<ITankEntry> tanks = Collections.emptyList();
        private IFluidTankProperties[] properties = NO_PROPERTIES;
        private long revision;
        private boolean dirty = true;

        private QuantumControllerHandler() {
            super(EMPTY_ITEM, EMPTY_TANK, true);
        }

        private void markDirty() {
            itemDelegate = EMPTY_ITEM;
            fluidDelegate = EMPTY_TANK;
            tanks = Collections.emptyList();
            properties = NO_PROPERTIES;
            revision++;
            dirty = true;
        }

        private boolean hasOnlineDelegate() {
            if (rebuildingNetwork || !isPowered()) return false;
            refreshUnloadedChunks();
            if (!isPowered()) return false;
            if (dirty) rebuildCache();
            return true;
        }

        private void rebuildCache() {
            List<IItemHandler> items = new ArrayList<>();
            List<IFluidTank> fluids = new ArrayList<>();
            for (BlockPos pos : activeMembers.keySet()) {
                IQuantumStorage<?> storage = getActiveStorage(pos);
                if (storage == null) continue;
                switch (storage.getType()) {
                    case ITEM -> items.add((IItemHandler) storage.getTypeValue());
                    case FLUID -> {
                        Object value = storage.getTypeValue();
                        if (value instanceof IMultipleTankHandler tanks) {
                            fluids.addAll(tanks.getFluidTanks());
                        } else {
                            fluids.add((IFluidTank) value);
                        }
                    }
                }
            }

            itemDelegate = new ItemHandlerList(items);
            fluidDelegate = new FluidTankList(false, fluids);
            List<ITankEntry> entries = new ArrayList<>();
            List<IFluidTankProperties> properties = new ArrayList<>();
            for (int index = 0; index < fluidDelegate.getTanks(); index++) {
                int propertyCount = fluidDelegate.getTankAt(index).getTankProperties().length;
                var tank = new LiveTankEntry(index, revision, propertyCount);
                entries.add(tank);
                Collections.addAll(properties, tank.properties);
            }
            this.tanks = Collections.unmodifiableList(entries);
            this.properties = properties.toArray(NO_PROPERTIES);
            dirty = false;
        }

        @Override
        public int getSlots() {
            return hasOnlineDelegate() ? super.getSlots() : 0;
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return hasOnlineDelegate() ? super.getStackInSlot(slot) : ItemStack.EMPTY;
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return hasOnlineDelegate() ? super.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return hasOnlineDelegate() ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return hasOnlineDelegate() ? super.getSlotLimit(slot) : 0;
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (slot >= 0 && slot < getSlots()) super.setStackInSlot(slot, stack);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return slot >= 0 && slot < getSlots() && itemDelegate.isItemValid(slot, stack);
        }

        @Override
        public @NotNull IItemHandlerModifiable getItemDelegate() {
            return itemView;
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return hasOnlineDelegate() ? properties.clone() : NO_PROPERTIES;
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return hasOnlineDelegate() ? super.fill(resource, doFill) : 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return hasOnlineDelegate() ? super.drain(resource, doDrain) : null;
        }

        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return hasOnlineDelegate() ? super.drain(maxDrain, doDrain) : null;
        }

        @Override
        public @NotNull List<ITankEntry> getFluidTanks() {
            return hasOnlineDelegate() ? tanks : Collections.emptyList();
        }

        @Override
        public int getTanks() {
            return getFluidTanks().size();
        }

        @Override
        public @NotNull ITankEntry getTankAt(int index) {
            List<ITankEntry> tanks = getFluidTanks();
            return index >= 0 && index < tanks.size() ? tanks.get(index) : emptyEntry;
        }

        @Override
        public boolean allowSameFluidFill() {
            return hasOnlineDelegate() && super.allowSameFluidFill();
        }

        @Override
        public @NotNull IMultipleTankHandler getFluidDelegate() {
            return fluidView;
        }

        @Override
        public @NotNull Collection<INotifiableHandler> getBackingNotifiers() {
            return Collections.singletonList(this);
        }

        private final class LiveItemHandler implements IItemHandlerModifiable, InventoryView {

            @Override
            @Nullable
            public Object getInventoryIdentity() {
                return isPowered() ? inventoryIdentity : null;
            }

            @Override
            public boolean isDirectControllerView() {
                return true;
            }

            @Override
            public int getSlots() {
                return QuantumControllerHandler.this.getSlots();
            }

            @Override
            public @NotNull ItemStack getStackInSlot(int slot) {
                return QuantumControllerHandler.this.getStackInSlot(slot);
            }

            @Override
            public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return QuantumControllerHandler.this.insertItem(slot, stack, simulate);
            }

            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                return QuantumControllerHandler.this.extractItem(slot, amount, simulate);
            }

            @Override
            public int getSlotLimit(int slot) {
                return QuantumControllerHandler.this.getSlotLimit(slot);
            }

            @Override
            public void setStackInSlot(int slot, @NotNull ItemStack stack) {
                QuantumControllerHandler.this.setStackInSlot(slot, stack);
            }

            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return QuantumControllerHandler.this.isItemValid(slot, stack);
            }
        }

        private final class LiveFluidHandler implements IMultipleTankHandler {

            @Override
            public IFluidTankProperties[] getTankProperties() {
                return QuantumControllerHandler.this.getTankProperties();
            }

            @Override
            public int fill(FluidStack resource, boolean doFill) {
                return QuantumControllerHandler.this.fill(resource, doFill);
            }

            @Override
            public FluidStack drain(FluidStack resource, boolean doDrain) {
                return QuantumControllerHandler.this.drain(resource, doDrain);
            }

            @Override
            public FluidStack drain(int maxDrain, boolean doDrain) {
                return QuantumControllerHandler.this.drain(maxDrain, doDrain);
            }

            @Override
            public @NotNull List<ITankEntry> getFluidTanks() {
                return QuantumControllerHandler.this.getFluidTanks();
            }

            @Override
            public int getTanks() {
                return QuantumControllerHandler.this.getTanks();
            }

            @Override
            public @NotNull ITankEntry getTankAt(int index) {
                return QuantumControllerHandler.this.getTankAt(index);
            }

            @Override
            public boolean allowSameFluidFill() {
                return QuantumControllerHandler.this.allowSameFluidFill();
            }
        }

        private final class LiveTankEntry implements ITankEntry, IFilter<FluidStack> {

            private final int index;
            private final long revision;
            private final IFluidTankProperties[] properties;

            private LiveTankEntry(int index, long revision, int propertyCount) {
                this.index = index;
                this.revision = revision;
                this.properties = new IFluidTankProperties[propertyCount];
                for (int slot = 0; slot < propertyCount; slot++) {
                    this.properties[slot] = new LiveTankProperty(slot);
                }
            }

            @Nullable
            private ITankEntry current() {
                return index >= 0 && revision == QuantumControllerHandler.this.revision && hasOnlineDelegate() &&
                        revision == QuantumControllerHandler.this.revision ? fluidDelegate.getTankAt(index) : null;
            }

            @Override
            public @NotNull IMultipleTankHandler getParent() {
                return fluidView;
            }

            @Override
            public @NotNull IFluidTank getDelegate() {
                return this;
            }

            @Override
            public IFilter<FluidStack> getFilter() {
                ITankEntry tank = current();
                return tank != null && tank.getFilter() != null ? this : null;
            }

            @Override
            public boolean test(@NotNull FluidStack stack) {
                ITankEntry tank = current();
                IFilter<FluidStack> filter = tank == null ? null : tank.getFilter();
                return filter != null && filter.test(stack);
            }

            @Override
            public int getPriority() {
                ITankEntry tank = current();
                IFilter<FluidStack> filter = tank == null ? null : tank.getFilter();
                return filter == null ? IFilter.noPriority() : filter.getPriority();
            }

            @Override
            public @NotNull NBTTagCompound serializeNBT() {
                ITankEntry tank = current();
                return tank == null ? new NBTTagCompound() : tank.serializeNBT().copy();
            }

            @Override
            public void deserializeNBT(NBTTagCompound nbt) {
                ITankEntry tank = current();
                if (tank != null) tank.deserializeNBT(nbt.copy());
            }

            @Override
            public FluidStack getFluid() {
                ITankEntry tank = current();
                FluidStack fluid = tank == null ? null : tank.getFluid();
                return fluid == null ? null : fluid.copy();
            }

            @Override
            public int getFluidAmount() {
                ITankEntry tank = current();
                return tank == null ? 0 : tank.getFluidAmount();
            }

            @Override
            public int getCapacity() {
                ITankEntry tank = current();
                return tank == null ? 0 : tank.getCapacity();
            }

            @Override
            public FluidTankInfo getInfo() {
                return new FluidTankInfo(getFluid(), getCapacity());
            }

            @Override
            public IFluidTankProperties[] getTankProperties() {
                return current() == null ? NO_PROPERTIES : properties.clone();
            }

            @Override
            public int fill(FluidStack resource, boolean doFill) {
                ITankEntry tank = current();
                int filled = tank == null ? 0 : tank.fill(resource, doFill);
                if (doFill && filled > 0) onContentsChanged(this);
                return filled;
            }

            @Override
            public FluidStack drain(FluidStack resource, boolean doDrain) {
                ITankEntry tank = current();
                FluidStack drained = tank == null ? null : tank.drain(resource, doDrain);
                if (doDrain && drained != null) onContentsChanged(this);
                return drained;
            }

            @Override
            public FluidStack drain(int maxDrain, boolean doDrain) {
                ITankEntry tank = current();
                FluidStack drained = tank == null ? null : tank.drain(maxDrain, doDrain);
                if (doDrain && drained != null) onContentsChanged(this);
                return drained;
            }

            private final class LiveTankProperty implements IFluidTankProperties {

                private final int index;

                private LiveTankProperty(int index) {
                    this.index = index;
                }

                @Nullable
                private IFluidTankProperties currentProperty() {
                    ITankEntry tank = current();
                    if (tank == null) return null;
                    IFluidTankProperties[] properties = tank.getTankProperties();
                    return index < properties.length ? properties[index] : null;
                }

                @Override
                public FluidStack getContents() {
                    IFluidTankProperties property = currentProperty();
                    FluidStack fluid = property == null ? null : property.getContents();
                    return fluid == null ? null : fluid.copy();
                }

                @Override
                public int getCapacity() {
                    IFluidTankProperties property = currentProperty();
                    return property == null ? 0 : property.getCapacity();
                }

                @Override
                public boolean canFill() {
                    IFluidTankProperties property = currentProperty();
                    return property != null && property.canFill();
                }

                @Override
                public boolean canDrain() {
                    IFluidTankProperties property = currentProperty();
                    return property != null && property.canDrain();
                }

                @Override
                public boolean canFillFluidType(FluidStack stack) {
                    IFluidTankProperties property = currentProperty();
                    return property != null && property.canFillFluidType(stack);
                }

                @Override
                public boolean canDrainFluidType(FluidStack stack) {
                    IFluidTankProperties property = currentProperty();
                    return property != null && property.canDrainFluidType(stack);
                }
            }
        }
    }
}
