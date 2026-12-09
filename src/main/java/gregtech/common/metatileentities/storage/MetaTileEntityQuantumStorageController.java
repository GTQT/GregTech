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
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.Textures;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.ForgeEventFactory;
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
import java.util.EnumSet;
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
    private static final EnumFacing[] NEIGHBOR_UPDATE_ORDER = {
            EnumFacing.WEST, EnumFacing.EAST, EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH
    };
    private final Map<BlockPos, Chunk> onlineMemberChunks = new HashMap<>();
    private final List<IEnergyContainer> energyContainers = new ArrayList<>();
    private final Map<IQuantumStorage.Type, Set<BlockPos>> typePosMap = new EnumMap<>(IQuantumStorage.Type.class);
    private final BlockPos[] bounds = new BlockPos[2];
    private final QuantumControllerHandler handler = new QuantumControllerHandler();
    private boolean needsRebuild = true;
    private EnergyContainerList energyHandler = new EnergyContainerList(Collections.emptyList());
    /** Somewhat lazily initialized, make sure to call {@code getStorage()} before trying to access anything in this */
    private Map<BlockPos, WeakReference<IQuantumStorage<?>>> storageInstances = new HashMap<>();
    /** The "definitive" set of positions of storage instances */
    private Set<BlockPos> storagePositions = new HashSet<>();
    private long energyConsumption = 0;
    private boolean isDead = false;
    private boolean unloaded;
    private boolean isPowered = false;

    public MetaTileEntityQuantumStorageController(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
        for (var type : VALUES) {
            typePosMap.put(type, new HashSet<>());
        }
    }

    private static boolean checkStorageNeighbor(MetaTileEntity mte, EnumFacing facing) {
        if (mte.getNeighbor(facing) instanceof IGregTechTileEntity gtte) {
            return gtte.getMetaTileEntity() instanceof IQuantumStorage<?>;
        }
        return false;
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
            if (this.needsRebuild) {
                rebuildNetwork();
                this.needsRebuild = false;
            }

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
        if (world instanceof WorldServer server) {
            Chunk chunk = getOnlineChunk(server, pos);
            return chunk != null && chunk.getTileEntity(pos, Chunk.EnumCreateEntityType.CHECK) == getHolder();
        }
        return world != null && world.isBlockLoaded(pos, false);
    }

    @Nullable
    private static Chunk getOnlineChunk(WorldServer world, BlockPos pos) {
        // ChunkProviderServer.getLoadedChunk cancels queued unloads.
        Chunk chunk = world.getChunkProvider().loadedChunks.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
        return chunk != null && chunk.isLoaded() ? chunk : null;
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
        if (world == null || world.isRemote || !isMemberChunkLoaded(world, pos) || storage == null ||
                !storage.isQuantumOnline() || !getPos().equals(storage.getControllerPos()) ||
                storage instanceof MetaTileEntity mte && !mte.isValid()) {
            return null;
        }
        return storage;
    }

    @Nullable
    private IQuantumStorage<?> findStorage(BlockPos pos) {
        World world = getWorld();
        if (world == null || world.isRemote || !isMemberChunkLoaded(world, pos)) return null;
        if (world instanceof WorldServer server) {
            Chunk chunk = getOnlineChunk(server, pos);
            if (chunk.getTileEntity(pos, Chunk.EnumCreateEntityType.CHECK) instanceof IGregTechTileEntity tile &&
                    tile.getMetaTileEntity() instanceof IQuantumStorage<?> storage) {
                return getValidStorage(pos, storage);
            }
            return null;
        }
        return GTUtility.getMetaTileEntity(world, pos) instanceof IQuantumStorage<?> storage ?
                getValidStorage(pos, storage) : null;
    }

    private static boolean isMemberChunkLoaded(World world, BlockPos pos) {
        return world instanceof WorldServer server ? getOnlineChunk(server, pos) != null :
                world.isBlockLoaded(pos, false);
    }

    @Nullable
    public final IQuantumStorage<?> getStorage(BlockPos pos) {
        World world = getWorld();
        if (!isQuantumOnline() || world == null || world.isRemote || !isMemberChunkLoaded(world, pos) ||
                !containsStorage(pos)) return null;
        WeakReference<IQuantumStorage<?>> reference = storageInstances.get(pos);
        IQuantumStorage<?> storage = getValidStorage(pos, reference == null ? null : reference.get());
        if (storage != null && (!(world instanceof WorldServer server) ||
                getOnlineChunk(server, pos).getTileEntity(pos, Chunk.EnumCreateEntityType.CHECK) instanceof IGregTechTileEntity tile &&
                        tile.getMetaTileEntity() == storage)) {
            return storage;
        }
        storage = findStorage(pos);
        if (storage == null) {
            storageInstances.remove(pos);
        } else {
            storageInstances.put(pos, new WeakReference<>(storage));
        }
        return storage;
    }

    @Override
    public boolean canConnect(IQuantumStorage<?> storage) {
        return isQuantumOnline() && isInRange(storage.getPos());
    }

    @Override
    public boolean containsStorage(BlockPos pos) {
        return storagePositions.contains(pos);
    }

    private boolean isInRange(BlockPos pos) {
        return Math.abs(getPos().getX() - pos.getX()) <= MAX_DISTANCE_RADIUS &&     // valid X
                Math.abs(getPos().getY() - pos.getY()) <= MAX_DISTANCE_RADIUS &&    // valid Y
                Math.abs(getPos().getZ() - pos.getZ()) <= MAX_DISTANCE_RADIUS;      // valid Z
    }

    @Override
    public void onRemoval() {
        disconnectStorages();
    }

    @Override
    protected void onReplaced(@Nullable MetaTileEntity replacement) {
        disconnectStorages();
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
        rebuildNetwork();
    }

    @Override
    public void onLoad() {
        unloaded = false;
        super.onLoad();
        rebuildNetwork();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        unloaded = true;
        clearOnlineMembers();
    }

    private void clearOnlineMembers() {
        storageInstances.clear();
        onlineMemberChunks.clear();
        handler.markDirty();
        energyContainers.clear();
        energyHandler = new EnergyContainerList(Collections.emptyList());
        typePosMap.values().forEach(Set::clear);
    }

    @Override
    public void onMemberUnloaded(BlockPos pos, IQuantumStorage<?> member) {
        World world = getWorld();
        if (world == null || world.isRemote || !isQuantumOnline() || !containsStorage(pos)) return;
        WeakReference<IQuantumStorage<?>> reference = storageInstances.get(pos);
        IQuantumStorage<?> current = reference == null ? null : reference.get();
        if (current != member && getValidStorage(pos, current) != null) return;
        storageInstances.remove(pos);
        refreshMembers();
    }

    @Override
    public void onMemberLoaded(BlockPos pos, IQuantumStorage<?> member) {
        if (!isQuantumOnline() || !containsStorage(pos) || findStorage(pos) != member) return;
        storageInstances.put(pos, new WeakReference<>(member));
        refreshMembers();
    }

    private void refreshMembers() {
        handler.markDirty();
        calculateEnergyUsage();
        onHandlerUpdate();
    }

    // Used when this controller is initially placed. Try to find all possible
    // storage instances that are connected and within our distance radius
    @Override
    public void rebuildNetwork() {
        World world = getWorld();
        if (world == null || world.isRemote || !isQuantumOnline()) return;
        var oldPositions = storagePositions;

        handler.markDirty();
        storageInstances = new HashMap<>();
        storagePositions = new HashSet<>();

        typePosMap.values().forEach(Set::clear);

        Queue<BlockPos> searchQueue = new ArrayDeque<>();
        Set<BlockPos> checked = new HashSet<>();

        // check the posses around the controller
        for (EnumFacing facing : EnumFacing.VALUES) {
            BlockPos neighborPos = getPos().offset(facing);
            if (getWorld().isBlockLoaded(neighborPos, false) && checkStorageNeighbor(this, facing)) {
                searchQueue.add(neighborPos);
            }
        }

        int minx = getPos().getX();
        int miny = getPos().getY();
        int minz = getPos().getZ();
        int maxx = minx;
        int maxy = miny;
        int maxz = minz;

        // while there are blocks to search
        while (!searchQueue.isEmpty()) {
            BlockPos pos = searchQueue.remove();

            if (!checked.add(pos))
                continue;

            if (!isInRange(pos) || !getWorld().isBlockLoaded(pos, false)) continue;

            var state = getWorld().getBlockState(pos);
            if (state.getBlock().isAir(state, getWorld(), pos)) continue;

            MetaTileEntity mte = GTUtility.getMetaTileEntity(getWorld(), pos);
            if (!(mte instanceof IQuantumStorage<?> storage) || !mte.isValid() || !storage.isQuantumOnline()) {
                continue;
            }
            if (storage.isConnected() && !getPos().equals(storage.getControllerPos())) continue;

            storage.setConnected(this);
            if (getValidStorage(pos, storage) == null) continue;
            storageInstances.put(pos, new WeakReference<>(storage));
            storagePositions.add(pos);
            oldPositions.remove(pos);

            // calculate bounds
            minx = Math.min(minx, pos.getX());
            miny = Math.min(miny, pos.getY());
            minz = Math.min(minz, pos.getZ());

            maxx = Math.max(maxx, pos.getX());
            maxy = Math.max(maxy, pos.getY());
            maxz = Math.max(maxz, pos.getZ());

            // check against already check posses so we don't recheck a checked pos
            for (EnumFacing facing : EnumFacing.VALUES) {
                BlockPos offsetPos = pos.offset(facing);
                if (checked.contains(offsetPos) || getPos().equals(offsetPos) ||
                        !getWorld().isBlockLoaded(offsetPos, false)) {
                    continue;
                }
                state = getWorld().getBlockState(offsetPos);
                if (state.getBlock().isAir(state, getWorld(), offsetPos)) continue;

                // add a new pos to search
                if (checkStorageNeighbor(mte, facing))
                    searchQueue.add(offsetPos);
            }
        }

        // update bounds
        this.bounds[0] = new BlockPos(minx, miny, minz);
        this.bounds[1] = new BlockPos(maxx, maxy, maxz);

        // check old posses to disconnect the storages
        for (BlockPos pos : oldPositions) {

            // if we already checked this pos before or its chunk is unloaded, don't force-load it
            if (checked.contains(pos) || !getWorld().isBlockLoaded(pos, false)) continue;

            // if the pos is air, there's nothing to check
            var state = getWorld().getBlockState(pos);
            if (state.getBlock().isAir(state, getWorld(), pos)) continue;

            IQuantumStorage<?> storage = findStorage(pos);
            if (storage != null) storage.setDisconnected();
        }
        refreshMembers();
        markDirty();
    }

    @Override
    public void onHandlerUpdate() {
        if (getWorld().isRemote || !isQuantumOnline()) return;
        notifyBlockUpdate();
        for (var pos : typePosMap.get(PROXY)) {
            var storage = getStorage(pos);
            if (storage == null) continue;
            storage.notifyBlockUpdate();
        }
    }

    @Override
    public void notifyBlockUpdate() {
        notifyLoadedNeighbors(getWorld(), getPos());
    }

    static void notifyLoadedNeighbors(@Nullable World world, BlockPos pos) {
        if (world == null || !world.isBlockLoaded(pos, false)) return;
        EnumSet<EnumFacing> sides = EnumSet.noneOf(EnumFacing.class);
        for (EnumFacing side : NEIGHBOR_UPDATE_ORDER) {
            if (isNeighborhoodLoaded(world, pos.offset(side))) sides.add(side);
        }
        IBlockState state = world.getBlockState(pos);
        if (ForgeEventFactory.onNeighborNotify(world, pos, state, sides, false).isCanceled()) return;
        for (EnumFacing side : NEIGHBOR_UPDATE_ORDER) {
            BlockPos neighbor = pos.offset(side);
            if (sides.contains(side) && isNeighborhoodLoaded(world, neighbor)) {
                world.neighborChanged(neighbor, state.getBlock(), pos);
            }
        }
    }

    private static boolean isNeighborhoodLoaded(World world, BlockPos target) {
        if (!world.isBlockLoaded(target, false)) return false;
        for (EnumFacing side : EnumFacing.VALUES) {
            if (!world.isBlockLoaded(target.offset(side), false)) return false;
        }
        return true;
    }

    private void refreshUnloadedChunks() {
        World world = getWorld();
        for (var memberChunk : onlineMemberChunks.entrySet()) {
            BlockPos pos = memberChunk.getKey();
            boolean current = world instanceof WorldServer server ?
                    getOnlineChunk(server, pos) == memberChunk.getValue() :
                    world.isBlockLoaded(pos, false);
            if (!current) {
                storageInstances.clear();
                refreshMembers();
                return;
            }
        }
    }

    private void calculateEnergyUsage() {
        World world = getWorld();
        onlineMemberChunks.clear();
        typePosMap.values().forEach(Set::clear);
        energyContainers.clear();
        energyConsumption = 0;
        for (var pos : storagePositions) {
            var storage = getStorage(pos);
            if (storage != null) {
                var chunkOrigin = new BlockPos(pos.getX() & ~15, 0, pos.getZ() & ~15);
                if (!onlineMemberChunks.containsKey(chunkOrigin)) {
                    onlineMemberChunks.put(chunkOrigin, world instanceof WorldServer server ?
                            getOnlineChunk(server, pos) : null);
                }
                typePosMap.get(storage.getType()).add(pos);
                energyConsumption += getTypeEnergy(storage);
                if (storage.getType() == ENERGY) {
                    energyContainers.add((IEnergyContainer) storage.getTypeValue());
                }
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
            if (!isPowered()) return false;
            refreshUnloadedChunks();
            if (!isPowered()) return false;
            if (dirty) rebuildCache();
            return true;
        }

        private void rebuildCache() {
            List<IItemHandler> items = new ArrayList<>();
            List<IFluidTank> fluids = new ArrayList<>();
            for (BlockPos pos : storagePositions) {
                IQuantumStorage<?> storage = getStorage(pos);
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

        private final class LiveItemHandler implements IItemHandlerModifiable {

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
