package gregtech.common.metatileentities.storage;

import gregtech.api.metatileentity.IDataInfoProvider;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.pipenet.longdist.ILDEndpoint;
import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.pipenet.longdist.LongDistancePipeType;
import gregtech.api.util.GTLog;

import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Supplier;

public abstract class MetaTileEntityLongDistanceEndpoint extends MetaTileEntity
        implements ILDEndpoint, IDataInfoProvider {

    private final LongDistancePipeType pipeType;
    private IOType ioType = IOType.NONE;
    private ILDEndpoint link;
    private boolean placed = false;
    private boolean unloaded;
    private boolean accessingLinkedHandler;

    public MetaTileEntityLongDistanceEndpoint(ResourceLocation metaTileEntityId, LongDistancePipeType pipeType) {
        super(metaTileEntityId);
        this.pipeType = Objects.requireNonNull(pipeType);
    }

    public void updateNetwork() {
        World world = getWorld();
        if (world != null && !world.isRemote && !this.unloaded) {
            IOType previous = this.ioType;
            reconcileSavedTopology(world);
            if (this.ioType != previous) {
                markAsDirty();
            }
        }
    }

    @Override
    public boolean onWrenchClick(EntityPlayer playerIn, EnumHand hand, EnumFacing wrenchSide,
                                 CuboidRayTraceResult hitResult) {
        return super.onWrenchClick(playerIn, hand, wrenchSide.getOpposite(), hitResult);
    }

    @Override
    public void setFrontFacing(EnumFacing frontFacing) {
        this.placed = true;
        clearLinkPair();
        super.setFrontFacing(frontFacing);
        updateNetwork();
    }

    @Override
    public boolean isValidFrontFacing(EnumFacing facing) {
        return !this.hasFrontFacing() || getFrontFacing() != facing;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        this.unloaded = false;
        this.placed = true;
        updateNetwork();
    }

    private void reconcileSavedTopology(World world) {
        BlockPos pos = getPos();
        LongDistanceNetwork current = LongDistanceNetwork.get(world, pos);
        LongDistanceNetwork frontNet = getMatchingNetwork(world, pos.offset(getFrontFacing()));
        LongDistanceNetwork backNet = getMatchingNetwork(world, pos.offset(getOutputFacing()));
        if (frontNet != null && backNet != null) {
            clearLinkPair();
            setIoType(IOType.NONE);
            if (current != null) {
                current.detachEndpointFromSavedTopology(this);
            }
        } else if (frontNet != null || backNet != null) {
            LongDistanceNetwork target = frontNet != null ? frontNet : backNet;
            IOType expectedIo = frontNet != null ? IOType.OUTPUT : IOType.INPUT;
            if (current != target) {
                clearLinkPair();
                if (current != null) {
                    current.detachEndpointFromSavedTopology(this);
                }
                setIoType(expectedIo);
                target.onPlaceEndpoint(this);
                return;
            }
            BlockPos oppositeRolePos = expectedIo == IOType.INPUT ? current.getActiveOutputPos() :
                    current.getActiveInputPos();
            if (this.ioType != expectedIo || pos.equals(oppositeRolePos)) {
                clearLinkPair();
                setIoType(expectedIo);
                current.invalidateEndpoints();
            }
            current.onEndpointLoad(this);
        } else {
            clearLinkPair();
            setIoType(IOType.NONE);
            if (current == null || current.getTotalSize() > 1) {
                if (current != null) {
                    current.detachEndpointFromSavedTopology(this);
                }
                this.pipeType.createNetwork(world).onPlaceEndpoint(this);
            } else {
                current.onEndpointLoad(this);
            }
        }
    }

    public void onChunkUnloading() {
        this.unloaded = true;
        clearLinkPair();
        World world = getWorld();
        if (world != null && !world.isRemote && getPos() != null) {
            LongDistanceNetwork.WorldData data = LongDistanceNetwork.WorldData.getExisting(world);
            if (data != null) {
                data.onEndpointUnload(this);
            }
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        onChunkUnloading();
    }

    @Override
    protected void onReplaced(@Nullable MetaTileEntity replacement) {
        if (replacement instanceof ILDEndpoint next && next.getPipeType() == this.pipeType) {
            onUnload();
        } else {
            World world = getWorld();
            if (world != null && !world.isRemote) {
                onRemoval();
            }
        }
    }

    @Override
    public void onRemoval() {
        this.unloaded = true;
        clearLinkPair();
        setIoType(IOType.NONE);
        World world = getWorld();
        if (world != null && !world.isRemote) {
            LongDistanceNetwork network = LongDistanceNetwork.get(world, getPos());
            if (network != null) {
                network.onRemoveEndpoint(this);
            }
        }
    }

    private void clearLinkPair() {
        if (this.link != null) {
            ILDEndpoint paired = this.link;
            this.link = null;
            paired.invalidateLink();
        }
    }

    @Override
    public void onNeighborChanged() {
        if (this.placed) {
            updateNetwork();
        }
    }

    @Nullable
    private LongDistanceNetwork getMatchingNetwork(World world, BlockPos pos) {
        LongDistanceNetwork network = LongDistanceNetwork.get(world, pos);
        return network != null && this.pipeType == network.getPipeType() && network.isPipeAt(pos) ? network : null;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        NBTTagCompound nbt = super.writeToNBT(data);
        data.setByte("Type", (byte) ioType.ordinal());
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        clearLinkPair();
        this.ioType = decodeIoType(data.getByte("Type"), getPos());
        this.placed = true;
    }

    @NotNull
    public static IOType decodeIoType(byte ordinal, @Nullable BlockPos pos) {
        IOType[] values = IOType.values();
        if (ordinal >= 0 && ordinal < values.length) {
            return values[ordinal];
        }
        GTLog.logger.error("Invalid long distance endpoint IOType ordinal {} at {}", ordinal, pos);
        return IOType.NONE;
    }

    @Override
    public @NotNull IOType getIoType() {
        return ioType;
    }

    @Override
    public void setIoType(IOType ioType) {
        IOType next = Objects.requireNonNull(ioType);
        if (this.ioType != next) {
            this.ioType = next;
            clearLinkPair();
        }
    }

    public boolean isEndpointOnline() {
        World world = getWorld();
        BlockPos pos = getPos();
        return !this.unloaded && isValid() && world != null && !world.isRemote &&
                pos != null && isTargetBlockLoaded(this, pos) &&
                world.getTileEntity(pos) == getHolder();
    }

    @Override
    public ILDEndpoint getLink() {
        if (!isEndpointOnline() || (!isInput() && !isOutput())) {
            clearLinkPair();
            return null;
        }
        if (this.link != null) {
            if (isTargetEndpointOnline(this.link) &&
                    ((isInput() && this.link.isOutput()) || (isOutput() && this.link.isInput()))) {
                return this.link;
            }
            clearLinkPair();
        }
        World world = getWorld();
        LongDistanceNetwork network = LongDistanceNetwork.get(world, getPos());
        ILDEndpoint other = network != null && hasPipeConnection(this, network) ? network.getOtherEndpoint(this) : null;
        if (other == null || !isTargetEndpointOnline(other) || !hasPipeConnection(other, network)) {
            clearLinkPair();
            return null;
        }
        this.link = other;
        return other;
    }

    private static boolean isTargetEndpointOnline(ILDEndpoint other) {
        if (other instanceof MetaTileEntityLongDistanceEndpoint endpoint) {
            return endpoint.isEndpointOnline();
        }
        return other.isValid() && isTargetBlockLoaded(other, other.pos());
    }

    private boolean hasPipeConnection(ILDEndpoint endpoint, LongDistanceNetwork network) {
        EnumFacing pipeSide = endpoint.isInput() ? endpoint.getOutputFacing() : endpoint.getFrontFacing();
        return network.isPipeAt(endpoint.pos().offset(pipeSide)) &&
                getMatchingNetwork(endpoint.getWorld(), endpoint.pos().offset(pipeSide.getOpposite())) == null;
    }

    protected <H, R> R withLinkedHandler(@Nullable EnumFacing side, Capability<H> capability, H fallback,
                                         Function<H, R> operation) {
        if (this.accessingLinkedHandler || !isEndpointOnline()) {
            return operation.apply(fallback);
        }
        this.accessingLinkedHandler = true;
        try {
            H handler = resolveLinkedCapability(
                    true, side, getFrontFacing(), isInput(),
                    capability, this::getLink, MetaTileEntityLongDistanceEndpoint::isTargetBlockLoaded,
                    MetaTileEntityLongDistanceEndpoint::getLoadedNeighborTile, Function.identity(), fallback);
            return operation.apply(handler);
        } finally {
            this.accessingLinkedHandler = false;
        }
    }

    @Nullable
    private static TileEntity getLoadedNeighborTile(ILDEndpoint endpoint, EnumFacing facing) {
        World targetWorld = endpoint.getWorld();
        BlockPos pos = endpoint.pos();
        if (targetWorld == null || pos == null) {
            return null;
        }
        BlockPos targetPos = pos.offset(facing);
        if (!isTargetBlockLoaded(endpoint, targetPos)) {
            return null;
        }
        TileEntity neighbor = targetWorld.getTileEntity(targetPos);
        return neighbor == null || neighbor.isInvalid() ? null : neighbor;
    }

    public static boolean isTargetBlockLoaded(ILDEndpoint endpoint, @Nullable BlockPos pos) {
        World targetWorld = endpoint.getWorld();
        if (targetWorld == null || pos == null || !targetWorld.isBlockLoaded(pos, false)) {
            return false;
        }
        IChunkProvider chunkProvider = targetWorld.getChunkProvider();
        if (chunkProvider == null) {
            return false;
        }
        Chunk chunk = chunkProvider.getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.isLoaded();
    }

    @NotNull
    public static <H, W> W resolveLinkedCapability(
            boolean hasServerWorld,
            @Nullable EnumFacing queriedSide,
            @NotNull EnumFacing frontFacing,
            boolean isInputEndpoint,
            @NotNull Capability<H> capability,
            @NotNull Supplier<ILDEndpoint> linkSupplier,
            @NotNull BiPredicate<ILDEndpoint, BlockPos> isChunkLoaded,
            @NotNull BiFunction<ILDEndpoint, EnumFacing, ICapabilityProvider> neighborLookup,
            @NotNull Function<H, W> wrapperFactory,
            @NotNull W fallback) {
        if (!hasServerWorld || queriedSide != frontFacing || !isInputEndpoint) {
            return fallback;
        }
        ILDEndpoint linkedEndpoint = linkSupplier.get();
        if (linkedEndpoint == null || !linkedEndpoint.isValid()) {
            return fallback;
        }
        BlockPos endpointPos = linkedEndpoint.pos();
        if (endpointPos == null || !isChunkLoaded.test(linkedEndpoint, endpointPos)) {
            return fallback;
        }
        EnumFacing outputFacing = linkedEndpoint.getOutputFacing();
        BlockPos neighborPos = endpointPos.offset(outputFacing);
        if (!isChunkLoaded.test(linkedEndpoint, neighborPos)) {
            return fallback;
        }
        ICapabilityProvider neighbor = neighborLookup.apply(linkedEndpoint, outputFacing);
        if (neighbor == null) {
            return fallback;
        }
        H handler = neighbor.getCapability(capability, outputFacing.getOpposite());
        return handler != null ? wrapperFactory.apply(handler) : fallback;
    }

    @Override
    public void invalidateLink() {
        this.link = null;
    }

    @Override
    public @NotNull EnumFacing getOutputFacing() {
        return getFrontFacing().getOpposite();
    }

    @Override
    public @NotNull LongDistancePipeType getPipeType() {
        return pipeType;
    }

    @Override
    public boolean getIsWeatherOrTerrainResistant() {
        return true;
    }

    @Override
    protected boolean openGUIOnRightClick() {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World player, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, player, tooltip, advanced);
        tooltip.add(I18n.format("gregtech.machine.endpoint.tooltip.1"));
        tooltip.add(I18n.format("gregtech.machine.endpoint.tooltip.2"));
        tooltip.add(I18n.format("gregtech.machine.endpoint.tooltip.3"));
        if (pipeType.getMinLength() > 0) {
            tooltip.add(I18n.format("gregtech.machine.endpoint.tooltip.min_length", pipeType.getMinLength()));
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addToolUsages(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.tool_action.screwdriver.access_covers"));
        tooltip.add(I18n.format("gregtech.tool_action.wrench.set_facing"));
        super.addToolUsages(stack, world, tooltip, advanced);
    }

    @NotNull
    @Override
    public List<ITextComponent> getDataInfo() {
        List<ITextComponent> textComponents = new ArrayList<>();
        LongDistanceNetwork network = LongDistanceNetwork.get(getWorld(), getPos());
        if (network == null) {
            textComponents.add(new TextComponentString("No network found"));
        } else {
            textComponents.add(new TextComponentString("Network:"));
            textComponents.add(new TextComponentString(" - " + network.getTotalSize() + " pipes"));
            ILDEndpoint in = network.getActiveInputIndex(), out = network.getActiveOutputIndex();
            BlockPos inPos = in != null ? in.pos() : network.getActiveInputPos();
            BlockPos outPos = out != null ? out.pos() : network.getActiveOutputPos();
            textComponents.add(new TextComponentString(" - input: " + (inPos == null ? "none" : inPos)));
            textComponents.add(new TextComponentString(" - output: " + (outPos == null ? "none" : outPos)));
        }
        if (isInput()) {
            textComponents.add(new TextComponentString("Input endpoint"));
        }
        if (isOutput()) {
            textComponents.add(new TextComponentString("Output endpoint"));
        }
        return textComponents;
    }

    @Override
    public World world() {
        return getWorld();
    }

    @Override
    public BlockPos pos() {
        return getPos();
    }

    @Override
    public void onNeighborChanged(@NotNull EnumFacing facing) {
        if (facing.getAxis() == getFrontFacing().getAxis()) {
            onNeighborChanged();
        }
    }

    @Override
    public void markAsDirty() {
        World world = getWorld();
        BlockPos pos = getPos();
        if (world != null && !world.isRemote && pos != null && world.isBlockLoaded(pos, false)) {
            markDirty();
        }
    }
}
