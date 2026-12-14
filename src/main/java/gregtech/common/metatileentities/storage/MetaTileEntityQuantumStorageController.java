package gregtech.common.metatileentities.storage;

import gregtech.api.GTValues;
import gregtech.api.capability.DualHandler;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.IQuantumStorage;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.EnergyContainerList;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.ITieredMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.ConfigHolder;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRedstoneDiode;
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
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static gregtech.api.capability.IQuantumStorage.Type.ENERGY;
import static gregtech.api.capability.IQuantumStorage.Type.PROXY;
import static gregtech.api.capability.IQuantumStorage.Type.VALUES;

public class MetaTileEntityQuantumStorageController extends MetaTileEntity implements IQuantumController {

    private static final int MAX_DISTANCE_RADIUS = 16;
    private static final int MAX_PENDING_NEIGHBOR_NOTIFICATIONS = 256;
    static final IItemHandlerModifiable EMPTY_ITEM = new ItemStackHandler(0);
    static final IMultipleTankHandler EMPTY_TANK = new FluidTankList(false);
    private static final EnergyContainerList EMPTY_ENERGY_HANDLER = new EnergyContainerList(Collections.emptyList());

    private final List<IEnergyContainer> energyContainers = new ArrayList<>();
    private final Map<IQuantumStorage.Type, Set<BlockPos>> typePosMap = new EnumMap<>(IQuantumStorage.Type.class);
    private final BlockPos[] bounds = new BlockPos[2];
    private final LongSet registeredChunks = new LongOpenHashSet();
    private final LongSet activeMemberChunks = new LongOpenHashSet();
    private final LongSet activeEnergyChunks = new LongOpenHashSet();
    private final LongSet pendingUnloadChunks = new LongOpenHashSet();
    private final Set<PendingNeighborNotification> pendingNeighborNotifications = new HashSet<>();
    private IItemHandlerModifiable backingItemDelegate = EMPTY_ITEM;
    private IMultipleTankHandler backingFluidDelegate = EMPTY_TANK;
    private int handlerGeneration = 0;
    private boolean handlerDirty = true;
    private final GuardedItemHandler itemCapabilityHandler = new GuardedItemHandler(this::isServingCapabilities,
            this::getBackingItemHandler);
    private final QuantumControllerHandler handler = new QuantumControllerHandler();
    private boolean needsRebuild = true;
    private boolean topologySuspended = false;
    private boolean unloaded = false;
    private EnergyContainerList energyHandler = EMPTY_ENERGY_HANDLER;
    private Map<BlockPos, WeakReference<IQuantumStorage<?>>> storageInstances = new HashMap<>();
    private Set<BlockPos> storagePositions = new HashSet<>();
    private long energyConsumption = 0;
    private boolean isDead = false;
    private boolean isPowered = false;

    public MetaTileEntityQuantumStorageController(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
        for (var type : VALUES) {
            typePosMap.put(type, new HashSet<>());
        }
    }

    public static void notifyCapabilityNeighbors(@Nullable World world, @Nullable BlockPos pos) {
        notifyCapabilityNeighbors(world, pos, null);
    }

    private static void notifyCapabilityNeighbors(@Nullable World world, @Nullable BlockPos pos,
                                                  @Nullable MetaTileEntityQuantumStorageController pendingTarget) {
        if (world == null || world.isRemote || pos == null) {
            return;
        }
        if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos)) {
            if (pendingTarget != null && isLoadedPendingUnloadChunk(world, pos)) {
                for (EnumFacing side : EnumFacing.VALUES) {
                    BlockPos neighbor = pos.offset(side);
                    if (ChunkUnloadChecks.getLoadedChunkWithoutUnqueue(
                            world, QuantumControllerRegistry.chunkKey(neighbor)) != null) {
                        pendingTarget.recordPendingNeighborNotification(pos, neighbor);
                    }
                }
            }
            return;
        }
        Block selfBlock = world.getBlockState(pos).getBlock();
        for (EnumFacing side : EnumFacing.VALUES) {
            BlockPos neighbor = pos.offset(side);
            if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, neighbor)) {
                if (pendingTarget != null && isLoadedPendingUnloadChunk(world, neighbor)) {
                    pendingTarget.recordPendingNeighborNotification(pos, neighbor);
                }
                continue;
            }
            notifyNeighborBlock(world, pos, selfBlock, neighbor);
        }
    }

    private static void notifyNeighborBlock(@NotNull World world, @NotNull BlockPos pos,
                                            @NotNull Block selfBlock, @NotNull BlockPos neighbor) {
        IBlockState neighborState = world.getBlockState(neighbor);
        Block neighborBlock = neighborState.getBlock();
        if (!(neighborBlock instanceof BlockRedstoneDiode)) {
            neighborBlock.onNeighborChange(world, neighbor, pos);
        }
        if (neighborBlock instanceof BlockPipe<?, ?, ?>) {
            neighborBlock.observedNeighborChange(neighborState, world, neighbor, selfBlock, pos);
            if (!ConfigHolder.machines.gt6StylePipesCables) {
                neighborState.neighborChanged(world, neighbor, selfBlock, pos);
            }
        }
    }

    private static boolean isLoadedPendingUnloadChunk(@NotNull World world, @NotNull BlockPos pos) {
        if (!(world.getChunkProvider() instanceof ChunkProviderServer)) {
            return false;
        }
        Chunk chunk = ChunkUnloadChecks.getLoadedChunkWithoutUnqueue(world, QuantumControllerRegistry.chunkKey(pos));
        return chunk != null && chunk.isLoaded() &&
                ChunkUnloadChecks.isChunkPendingUnload(world, world.getChunkProvider(), chunk);
    }

    private static LongSet computeBaseRegisteredChunks(@NotNull BlockPos pos) {
        int baseChunkX = pos.getX() >> 4;
        int baseChunkZ = pos.getZ() >> 4;
        LongSet chunks = new LongOpenHashSet(9);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                chunks.add(ChunkPos.asLong(baseChunkX + dx, baseChunkZ + dz));
            }
        }
        return chunks;
    }

    private static boolean sameActiveMembers(Map<BlockPos, WeakReference<IQuantumStorage<?>>> previous,
                                             Map<BlockPos, WeakReference<IQuantumStorage<?>>> current) {
        if (previous.size() != current.size()) {
            return false;
        }
        for (Map.Entry<BlockPos, WeakReference<IQuantumStorage<?>>> entry : current.entrySet()) {
            WeakReference<IQuantumStorage<?>> prevRef = previous.get(entry.getKey());
            if (prevRef == null || prevRef.get() != entry.getValue().get()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityQuantumStorageController(metaTileEntityId);
    }

    @Override
    public void update() {
        super.update();
        World world = getWorld();
        if (world == null || world.isRemote || !isQuantumOnline()) return;

        if (!this.needsRebuild && !this.pendingUnloadChunks.isEmpty() && getOffsetTimer() % 10 == 0) {
            pollPendingUnloadChunks(world);
        }

        if (this.needsRebuild || this.topologySuspended) {
            rebuildNetwork();
        }
        if (!this.pendingNeighborNotifications.isEmpty()) {
            flushPendingNeighborNotifications(world);
        }

        if (getOffsetTimer() % 10 == 0) {
            boolean powered = energyHandler.getEnergyStored() > energyConsumption && energyConsumption > 0;
            if (powered) energyHandler.removeEnergy(energyConsumption);

            if (powered != this.isPowered) {
                this.isPowered = powered;
                this.handlerGeneration++;
                syncPowerState();
                onHandlerUpdate();
            }
        }
    }

    private void syncPowerState() {
        writeCustomData(GregtechDataCodes.UPDATE_ENERGY, buf -> {
            buf.writeBoolean(this.isPowered);
            buf.writeBlockPos(this.bounds[0] != null ? this.bounds[0] : getPos());
            buf.writeBlockPos(this.bounds[1] != null ? this.bounds[1] : getPos());
        });
    }

    @Override
    public boolean isPowered() {
        return isPowered;
    }

    private boolean isControllerLoaded() {
        return !unloaded && !isDead && isValid();
    }

    @Override
    public boolean isQuantumOnline() {
        return isControllerLoaded() && !ChunkUnloadChecks.isUnloadQueued(getWorld(), getPos());
    }

    boolean isServingCapabilities() {
        return isQuantumOnline() && isPowered && !topologySuspended;
    }

    @Override
    public boolean isActiveMember(@NotNull BlockPos pos) {
        return isQuantumOnline() && !topologySuspended && storageInstances.containsKey(pos);
    }

    @Override
    public void markTopologyDirty() {
        if (isControllerLoaded()) {
            this.needsRebuild = true;
        }
    }

    IItemHandlerModifiable getBackingItemHandler() {
        return backingItemDelegate;
    }

    IMultipleTankHandler getBackingFluidHandler() {
        return backingFluidDelegate;
    }

    int getHandlerGeneration() {
        return handlerGeneration;
    }

    boolean isRebuildPending() {
        return needsRebuild || topologySuspended;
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
    public final IQuantumStorage<?> getStorage(BlockPos pos) {
        World world = getWorld();
        if (world == null || world.isRemote || pos == null || !isQuantumOnline()) return null;
        WeakReference<IQuantumStorage<?>> storageRef = storageInstances.get(pos);
        if (storageRef != null) {
            IQuantumStorage<?> storage = storageRef.get();
            if (storage != null && storage.isQuantumOnline()) {
                return storage;
            }
        }
        if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos)) {
            return null;
        }
        MetaTileEntity mte = GTUtility.getMetaTileEntity(world, pos);
        if (mte instanceof IQuantumStorage<?> storage && storage.isQuantumOnline()) {
            return storage;
        }
        return null;
    }

    @Override
    public boolean canConnect(IQuantumStorage<?> storage) {
        return isQuantumOnline() && storage.canConnectToQuantumNetwork() && isInRange(storage.getPos());
    }

    boolean isInRange(@Nullable BlockPos pos) {
        BlockPos selfPos = getPos();
        if (selfPos == null || pos == null) return false;
        return Math.abs(selfPos.getX() - pos.getX()) <= MAX_DISTANCE_RADIUS &&
                Math.abs(selfPos.getY() - pos.getY()) <= MAX_DISTANCE_RADIUS &&
                Math.abs(selfPos.getZ() - pos.getZ()) <= MAX_DISTANCE_RADIUS;
    }

    void onChunkUnloading() {
        onUnloading(true);
    }

    void onWorldUnloading() {
        onUnloading(false);
    }

    private void onUnloading(boolean scheduleProxyNotification) {
        this.unloaded = true;
        this.topologySuspended = true;
        this.needsRebuild = true;
        List<BlockPos> proxiesToNotify = scheduleProxyNotification && !typePosMap.get(PROXY).isEmpty() ?
                new ArrayList<>(typePosMap.get(PROXY)) : Collections.emptyList();
        World world = getWorld();
        clearRuntimeState();
        if (world != null && !world.isRemote && !proxiesToNotify.isEmpty()) {
            TaskScheduler.scheduleTask(world, () -> {
                for (BlockPos proxyPos : proxiesToNotify) {
                    if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, proxyPos)) {
                        continue;
                    }
                    MetaTileEntity mte = GTUtility.getMetaTileEntity(world, proxyPos);
                    if (mte instanceof IQuantumStorage<?> storage && storage.getType() == PROXY &&
                            storage.isQuantumOnline() && !isProxyServed(storage)) {
                        notifyCapabilityNeighbors(world, proxyPos);
                    }
                }
                return false;
            });
        }
    }

    private static boolean isProxyServed(@NotNull IQuantumStorage<?> storage) {
        if (!storage.isQuantumOnline() || !storage.isConnected()) {
            return false;
        }
        IQuantumController controller = storage.getQuantumController();
        BlockPos pos = storage.getPos();
        return controller != null && controller.isQuantumOnline() && controller.isPowered() &&
                pos != null && controller.isActiveMember(pos);
    }

    private void clearRuntimeState() {
        this.handler.invalidateCache();
        this.storageInstances.clear();
        this.typePosMap.values().forEach(Set::clear);
        this.activeMemberChunks.clear();
        this.activeEnergyChunks.clear();
        this.pendingUnloadChunks.clear();
        this.pendingNeighborNotifications.clear();
        this.energyContainers.clear();
        this.energyHandler = EMPTY_ENERGY_HANDLER;
        QuantumControllerRegistry.unregister(getWorld(), this, registeredChunks);
    }

    private void suspendTopology(boolean clearEnergy) {
        this.topologySuspended = true;
        this.needsRebuild = true;
        this.handler.invalidateCache();
        if (clearEnergy) {
            this.energyContainers.clear();
            this.energyHandler = EMPTY_ENERGY_HANDLER;
        }
    }

    void onTrackedChunkUnloading(long chunkKey) {
        if (!isControllerLoaded()) return;
        pendingUnloadChunks.remove(chunkKey);
        boolean hadMember = activeMemberChunks.contains(chunkKey);
        boolean hadEnergy = activeEnergyChunks.contains(chunkKey);
        if (hadMember) {
            suspendTopology(hadEnergy);
        } else if (hadEnergy) {
            this.energyContainers.clear();
            this.energyHandler = EMPTY_ENERGY_HANDLER;
            this.needsRebuild = true;
        }
    }

    @Override
    public void onMemberChunkUnloading(@NotNull BlockPos pos, @NotNull IQuantumStorage<?> member) {
        if (isControllerLoaded() && storageInstances.remove(pos) != null) {
            typePosMap.get(member.getType()).remove(pos);
            suspendTopology(member.getType() == ENERGY);
        }
    }

    @Override
    public void onMemberRemoved(@NotNull BlockPos pos, @NotNull IQuantumStorage<?> member) {
        if (!isControllerLoaded()) return;
        storagePositions.remove(pos);
        if (storageInstances.remove(pos) != null) {
            typePosMap.get(member.getType()).remove(pos);
            suspendTopology(member.getType() == ENERGY);
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        onChunkUnloading();
    }

    @Override
    public void onRemoval() {
        super.onRemoval();
        detachAndDispose();
    }

    @Override
    protected void onReplaced(@Nullable MetaTileEntity replacement) {
        super.onReplaced(replacement);
        detachAndDispose();
    }

    @Override
    public void invalidate() {
        onChunkUnloading();
        super.invalidate();
    }

    @Override
    public void validate() {
        super.validate();
        if (this.isDead) {
            return;
        }
        this.unloaded = false;
        World world = getWorld();
        BlockPos pos = getPos();
        if (world != null && !world.isRemote && pos != null && ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos)) {
            this.needsRebuild = true;
            QuantumControllerRegistry.updateRegistration(world, this, registeredChunks, computeBaseRegisteredChunks(pos));
        }
    }

    private void detachAndDispose() {
        World world = getWorld();
        if (world == null || world.isRemote || isDead) return;
        BlockPos selfPos = getPos();
        isDead = true;
        unloaded = true;
        topologySuspended = true;
        isPowered = false;

        Set<BlockPos> proxiesToNotify = new HashSet<>(typePosMap.get(PROXY));
        Set<BlockPos> positionsToDisconnect = new HashSet<>(storagePositions);
        storagePositions.clear();
        clearRuntimeState();

        for (BlockPos pos : positionsToDisconnect) {
            if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos)) continue;
            MetaTileEntity mte = GTUtility.getMetaTileEntity(world, pos);
            if (mte instanceof IQuantumStorage<?> storage && storage.isQuantumOnline() &&
                    (selfPos == null || selfPos.equals(storage.getControllerPos()))) {
                storage.setDisconnected();
            }
        }
        for (BlockPos proxyPos : proxiesToNotify) {
            notifyCapabilityNeighbors(world, proxyPos);
        }
    }

    @Override
    public void onPlacement(@Nullable EntityLivingBase placer) {
        super.onPlacement(placer);
        this.unloaded = false;
        World world = getWorld();
        BlockPos pos = getPos();
        if (world != null && !world.isRemote && pos != null && !isDead) {
            QuantumControllerRegistry.updateRegistration(world, this, registeredChunks, computeBaseRegisteredChunks(pos));
            rebuildNetwork();
        }
    }

    @Override
    public void onLoad() {
        this.unloaded = false;
        super.onLoad();
        World world = getWorld();
        BlockPos pos = getPos();
        if (world != null && !world.isRemote && pos != null && !isDead) {
            this.needsRebuild = true;
            QuantumControllerRegistry.updateRegistration(world, this, registeredChunks, computeBaseRegisteredChunks(pos));
        }
    }

    @Override
    public void rebuildNetwork() {
        World world = getWorld();
        BlockPos selfPos = getPos();
        if (world == null || world.isRemote || selfPos == null || !isQuantumOnline()) return;

        var oldInstances = storageInstances;
        var oldPositions = storagePositions;
        Set<BlockPos> oldActiveProxies = new HashSet<>(typePosMap.get(PROXY));
        boolean wasSuspended = this.topologySuspended;
        boolean hadItemHandlers = handler.hasItemHandlers();
        boolean hadFluidTanks = handler.hasFluidTanks();

        storageInstances = new HashMap<>();
        storagePositions = new HashSet<>();
        typePosMap.values().forEach(Set::clear);
        activeMemberChunks.clear();
        activeEnergyChunks.clear();
        pendingUnloadChunks.clear();
        LongSet nextRegisteredChunks = computeBaseRegisteredChunks(selfPos);

        Queue<BlockPos> searchQueue = new ArrayDeque<>();
        Set<BlockPos> checked = new HashSet<>();

        for (EnumFacing facing : EnumFacing.VALUES) {
            BlockPos neighborPos = selfPos.offset(facing);
            if (ChunkUnloadChecks.isBlockActiveAndLoaded(world, neighborPos)) {
                searchQueue.add(neighborPos);
            } else if (isInRange(neighborPos)) {
                recordIfPendingUnload(world, neighborPos);
            }
        }

        int minx = selfPos.getX();
        int miny = selfPos.getY();
        int minz = selfPos.getZ();
        int maxx = minx;
        int maxy = miny;
        int maxz = minz;

        while (!searchQueue.isEmpty()) {
            BlockPos pos = searchQueue.remove().toImmutable();
            if (!checked.add(pos)) continue;
            if (!isInRange(pos)) continue;
            if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos)) {
                recordIfPendingUnload(world, pos);
                continue;
            }

            IBlockState state = world.getBlockState(pos);
            if (state.getBlock().isAir(state, world, pos)) continue;

            MetaTileEntity mte = GTUtility.getMetaTileEntity(world, pos);
            if (!(mte instanceof IQuantumStorage<?> storage) || !storage.isQuantumOnline() ||
                    !storage.canConnectToQuantumNetwork()) {
                continue;
            }

            BlockPos existingOwner = storage.getControllerPos();
            if (existingOwner != null && !existingOwner.equals(selfPos)) {
                if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, existingOwner)) {
                    nextRegisteredChunks.add(QuantumControllerRegistry.chunkKey(existingOwner));
                    recordIfPendingUnload(world, existingOwner);
                    continue;
                }
                if (GTUtility.getMetaTileEntity(world, existingOwner) instanceof IQuantumController owner &&
                        owner.isQuantumOnline()) {
                    continue;
                }
            }

            storageInstances.put(pos, new WeakReference<>(storage));
            storagePositions.add(pos);
            typePosMap.get(storage.getType()).add(pos);
            long memberChunk = QuantumControllerRegistry.chunkKey(pos);
            activeMemberChunks.add(memberChunk);
            if (storage.getType() == ENERGY) {
                activeEnergyChunks.add(memberChunk);
            }
            storage.setConnected(this);
            oldPositions.remove(pos);

            minx = Math.min(minx, pos.getX());
            miny = Math.min(miny, pos.getY());
            minz = Math.min(minz, pos.getZ());
            maxx = Math.max(maxx, pos.getX());
            maxy = Math.max(maxy, pos.getY());
            maxz = Math.max(maxz, pos.getZ());

            for (EnumFacing facing : EnumFacing.VALUES) {
                BlockPos offsetPos = pos.offset(facing);
                if (!checked.contains(offsetPos) && !selfPos.equals(offsetPos) && isInRange(offsetPos)) {
                    if (ChunkUnloadChecks.isBlockActiveAndLoaded(world, offsetPos)) {
                        searchQueue.add(offsetPos);
                    } else {
                        recordIfPendingUnload(world, offsetPos);
                    }
                }
            }
        }

        this.bounds[0] = new BlockPos(minx, miny, minz);
        this.bounds[1] = new BlockPos(maxx, maxy, maxz);

        Set<BlockPos> deferredProxies = oldPositions.isEmpty() ? Collections.emptySet() : new HashSet<>();
        Set<BlockPos> retainedDeferred = collectDeferredMembers(world, selfPos, oldPositions, deferredProxies);
        for (BlockPos deferredPos : retainedDeferred) {
            recordIfPendingUnload(world, deferredPos);
        }
        storagePositions.addAll(retainedDeferred);

        for (BlockPos pos : oldPositions) {
            if (retainedDeferred.contains(pos) || !ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos)) continue;
            MetaTileEntity mte = GTUtility.getMetaTileEntity(world, pos);
            if (mte instanceof IQuantumStorage<?> storage && storage.isQuantumOnline() &&
                    selfPos.equals(storage.getControllerPos())) {
                storage.setDisconnected();
            }
        }

        QuantumControllerRegistry.updateRegistration(world, this, registeredChunks, nextRegisteredChunks);

        boolean sameMembers = !handlerDirty && sameActiveMembers(oldInstances, storageInstances);
        if (!sameMembers) {
            calculateEnergyUsage();
            handler.rebuildCache();
        }
        this.topologySuspended = false;
        this.needsRebuild = false;

        boolean powerDropped = false;
        if (this.isPowered && (energyContainers.isEmpty() || energyConsumption <= 0)) {
            this.isPowered = false;
            powerDropped = true;
            syncPowerState();
            handler.invalidateCache();
        }

        boolean capabilityChanged = wasSuspended || powerDropped || !sameMembers ||
                hadItemHandlers != handler.hasItemHandlers() || hadFluidTanks != handler.hasFluidTanks();
        if (capabilityChanged) {
            notifyCapabilityNeighbors(world, selfPos, this);
            for (BlockPos proxyPos : typePosMap.get(PROXY)) {
                notifyCapabilityNeighbors(world, proxyPos, this);
            }
            for (BlockPos oldProxyPos : oldActiveProxies) {
                if (!typePosMap.get(PROXY).contains(oldProxyPos)) {
                    notifyCapabilityNeighbors(world, oldProxyPos, this);
                }
            }
            for (BlockPos deferredProxyPos : deferredProxies) {
                if (!typePosMap.get(PROXY).contains(deferredProxyPos) && !oldActiveProxies.contains(deferredProxyPos)) {
                    notifyCapabilityNeighbors(world, deferredProxyPos, this);
                }
            }
        }
        if (!sameMembers || !oldPositions.equals(retainedDeferred)) {
            markDirty();
        }
    }

    private Set<BlockPos> collectDeferredMembers(World world, BlockPos selfPos, Set<BlockPos> remainingOld,
                                                 Set<BlockPos> deferredProxies) {
        if (remainingOld.isEmpty()) {
            return Collections.emptySet();
        }
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> retained = new HashSet<>();
        for (BlockPos pos : remainingOld) {
            if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos) && retained.add(pos)) {
                queue.add(pos);
            }
        }
        while (!queue.isEmpty()) {
            BlockPos current = queue.remove();
            for (EnumFacing facing : EnumFacing.VALUES) {
                BlockPos neighbor = current.offset(facing);
                if (!remainingOld.contains(neighbor) || retained.contains(neighbor)) {
                    continue;
                }
                if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, neighbor)) {
                    retained.add(neighbor);
                    queue.add(neighbor);
                    continue;
                }
                MetaTileEntity mte = GTUtility.getMetaTileEntity(world, neighbor);
                if (mte instanceof IQuantumStorage<?> storage && storage.isQuantumOnline() &&
                        selfPos.equals(storage.getControllerPos())) {
                    retained.add(neighbor);
                    queue.add(neighbor);
                    if (storage.getType() == PROXY) {
                        deferredProxies.add(neighbor);
                    }
                }
            }
        }
        return retained;
    }

    private void recordIfPendingUnload(World world, BlockPos pos) {
        long key = QuantumControllerRegistry.chunkKey(pos);
        Chunk chunk = ChunkUnloadChecks.getLoadedChunkWithoutUnqueue(world, key);
        if (chunk != null && ChunkUnloadChecks.isChunkPendingUnload(world, world.getChunkProvider(), chunk)) {
            pendingUnloadChunks.add(key);
        }
    }

    private void pollPendingUnloadChunks(World world) {
        IChunkProvider provider = world.getChunkProvider();
        LongIterator it = pendingUnloadChunks.iterator();
        while (it.hasNext()) {
            Chunk chunk = ChunkUnloadChecks.getLoadedChunkWithoutUnqueue(world, it.nextLong());
            if (chunk == null) {
                it.remove();
            } else if (!ChunkUnloadChecks.isChunkPendingUnload(world, provider, chunk)) {
                this.needsRebuild = true;
                return;
            }
        }
    }

    @Override
    public void onHandlerUpdate() {
        World world = getWorld();
        if (world == null || world.isRemote || !isQuantumOnline()) return;
        notifyCapabilityNeighbors(world, getPos(), this);
        for (BlockPos pos : typePosMap.get(PROXY)) {
            notifyCapabilityNeighbors(world, pos, this);
        }
    }

    private void recordPendingNeighborNotification(@NotNull BlockPos sourcePos, @NotNull BlockPos neighborPos) {
        if (pendingNeighborNotifications.size() < MAX_PENDING_NEIGHBOR_NOTIFICATIONS) {
            pendingNeighborNotifications.add(new PendingNeighborNotification(sourcePos, neighborPos));
        }
    }

    private void flushPendingNeighborNotifications(@NotNull World world) {
        IChunkProvider provider = world.getChunkProvider();
        Iterator<PendingNeighborNotification> it = pendingNeighborNotifications.iterator();
        while (it.hasNext()) {
            PendingNeighborNotification pending = it.next();
            Chunk sourceChunk = ChunkUnloadChecks.getLoadedChunkWithoutUnqueue(
                    world, QuantumControllerRegistry.chunkKey(pending.sourcePos));
            Chunk neighborChunk = ChunkUnloadChecks.getLoadedChunkWithoutUnqueue(
                    world, QuantumControllerRegistry.chunkKey(pending.neighborPos));
            if (sourceChunk == null || !sourceChunk.isLoaded() ||
                    neighborChunk == null || !neighborChunk.isLoaded()) {
                it.remove();
                continue;
            }
            if (!ChunkUnloadChecks.isChunkPendingUnload(world, provider, sourceChunk) &&
                    !ChunkUnloadChecks.isChunkPendingUnload(world, provider, neighborChunk)) {
                it.remove();
                notifyNeighborBlock(world, pending.sourcePos,
                        world.getBlockState(pending.sourcePos).getBlock(), pending.neighborPos);
            }
        }
    }

    private void calculateEnergyUsage() {
        energyContainers.clear();
        energyConsumption = 0;
        for (WeakReference<IQuantumStorage<?>> ref : storageInstances.values()) {
            IQuantumStorage<?> storage = ref.get();
            if (storage != null && storage.isQuantumOnline()) {
                energyConsumption += getTypeEnergy(storage);
                if (storage.getType() == ENERGY && storage.getTypeValue() instanceof IEnergyContainer container) {
                    energyContainers.add(container);
                }
            }
        }
        energyHandler = energyContainers.isEmpty() ? EMPTY_ENERGY_HANDLER : new EnergyContainerList(energyContainers);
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

    @Override
    protected void onCoverPlacementUpdate() {
        itemCapabilityHandler.invalidateWorkbenchRoutes();
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getCapability(@NotNull Capability<T> capability, EnumFacing side) {
        if (isServingCapabilities()) {
            if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && handler.hasItemHandlers()) {
                return (T) itemCapabilityHandler;
            } else if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && handler.hasFluidTanks()) {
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

    private static final class DualItemHandlerAdapter implements IItemHandlerModifiable, ISlotModifiableHandler {

        private final GuardedItemHandler delegate;
        private final BooleanSupplier active;
        private final Supplier<IItemHandlerModifiable> modifiableSupplier;

        private DualItemHandlerAdapter(@NotNull GuardedItemHandler delegate,
                                       @NotNull BooleanSupplier active,
                                       @NotNull Supplier<IItemHandlerModifiable> modifiableSupplier) {
            this.delegate = delegate;
            this.active = active;
            this.modifiableSupplier = modifiableSupplier;
        }

        @Override
        public int getSlots() {
            return delegate.getSlots();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return delegate.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return delegate.insertItem(slot, stack, simulate);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return delegate.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return delegate.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return delegate.isItemValid(slot, stack);
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (!active.getAsBoolean()) return;
            IItemHandlerModifiable modifiable = modifiableSupplier.get();
            if (slot >= 0 && slot < modifiable.getSlots()) {
                modifiable.setStackInSlot(slot, stack);
            }
        }

        @Override
        public boolean isSlotModifiable(int slot) {
            if (!active.getAsBoolean()) return false;
            IItemHandlerModifiable backing = modifiableSupplier.get();
            return backing != null && ItemHandlerList.isSlotModifiable(backing, slot);
        }

        @Override
        public boolean isSlotInsertReversible(int slot) {
            if (!active.getAsBoolean()) return false;
            IItemHandlerModifiable backing = modifiableSupplier.get();
            return backing != null && ItemHandlerList.isSlotInsertReversible(backing, slot);
        }

        @Override
        public boolean hasReadOnlyItemValidity(int slot) {
            if (!active.getAsBoolean()) return false;
            IItemHandlerModifiable backing = modifiableSupplier.get();
            return backing != null && ItemHandlerList.hasReadOnlyItemValidity(backing, slot);
        }

        @Override
        public int checkEmptiedSlotValidity(int slot, @NotNull ItemStack stack) {
            if (!active.getAsBoolean()) return 0;
            IItemHandlerModifiable backing = modifiableSupplier.get();
            return backing != null ? ItemHandlerList.checkEmptiedSlotValidity(backing, slot, stack) : 0;
        }
    }

    private class QuantumControllerHandler extends DualHandler {

        public QuantumControllerHandler() {
            super(new DualItemHandlerAdapter(itemCapabilityHandler,
                            MetaTileEntityQuantumStorageController.this::isServingCapabilities,
                            MetaTileEntityQuantumStorageController.this::getBackingItemHandler),
                    new GuardedMultipleTankHandler(MetaTileEntityQuantumStorageController.this::isServingCapabilities,
                            MetaTileEntityQuantumStorageController.this::getHandlerGeneration,
                            MetaTileEntityQuantumStorageController.this::getBackingFluidHandler),
                    true);
        }

        private void invalidateCache() {
            backingFluidDelegate = EMPTY_TANK;
            backingItemDelegate = EMPTY_ITEM;
            handlerGeneration++;
            handlerDirty = true;
        }

        private void rebuildCache() {
            List<IItemHandler> itemHandlerList = new ArrayList<>();
            List<IFluidTank> fluidTankList = new ArrayList<>();
            for (WeakReference<IQuantumStorage<?>> ref : storageInstances.values()) {
                IQuantumStorage<?> storage = ref.get();
                if (storage == null || !storage.isQuantumOnline()) continue;
                switch (storage.getType()) {
                    case ITEM -> {
                        if (storage.getTypeValue() instanceof IItemHandler itemHandler) {
                            itemHandlerList.add(itemHandler);
                        }
                    }
                    case FLUID -> {
                        Object value = storage.getTypeValue();
                        if (value instanceof IFluidTank tank) {
                            fluidTankList.add(tank);
                        } else if (value instanceof IMultipleTankHandler multi) {
                            fluidTankList.addAll(multi.getFluidTanks());
                        }
                    }
                }
            }

            backingFluidDelegate = fluidTankList.isEmpty() ? EMPTY_TANK : new FluidTankList(false, fluidTankList);
            backingItemDelegate = itemHandlerList.isEmpty() ? EMPTY_ITEM :
                    new QuantumWorkbenchInventory.Network(itemHandlerList);
            handlerGeneration++;
            handlerDirty = false;
        }

        @Override
        public @NotNull List<ITankEntry> getFluidTanks() {
            return fluidDelegate.getFluidTanks();
        }

        @Override
        public @NotNull ITankEntry getTankAt(int index) {
            return fluidDelegate.getTankAt(index);
        }

        public boolean hasItemHandlers() {
            return backingItemDelegate.getSlots() > 0;
        }

        public boolean hasFluidTanks() {
            return backingFluidDelegate.getTanks() > 0;
        }
    }

    private static final class PendingNeighborNotification {

        private final BlockPos sourcePos;
        private final BlockPos neighborPos;

        private PendingNeighborNotification(@NotNull BlockPos sourcePos, @NotNull BlockPos neighborPos) {
            this.sourcePos = sourcePos.toImmutable();
            this.neighborPos = neighborPos.toImmutable();
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof PendingNeighborNotification other)) return false;
            return Objects.equals(sourcePos, other.sourcePos) && Objects.equals(neighborPos, other.neighborPos);
        }

        @Override
        public int hashCode() {
            return Objects.hash(sourcePos, neighborPos);
        }
    }
}
