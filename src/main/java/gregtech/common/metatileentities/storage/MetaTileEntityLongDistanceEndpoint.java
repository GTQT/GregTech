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
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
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

    public MetaTileEntityLongDistanceEndpoint(ResourceLocation metaTileEntityId, LongDistancePipeType pipeType) {
        super(metaTileEntityId);
        this.pipeType = Objects.requireNonNull(pipeType);
    }

    public void updateNetwork() {
        updateNetwork(LongDistanceNetwork.get(getWorld(), getPos()), false);
    }

    private void updateNetwork(@Nullable LongDistanceNetwork current, boolean savedTopologyOnly) {
        if (current != null) {
            if (savedTopologyOnly) {
                current.detachEndpointFromSavedTopology(this);
            } else {
                current.onRemoveEndpoint(this);
            }
        }

        List<LongDistanceNetwork> networks = findNetworks();
        if (networks.isEmpty()) {
            setIoType(IOType.NONE);
            LongDistanceNetwork network = this.pipeType.createNetwork(getWorld());
            network.onPlaceEndpoint(this);
        } else if (networks.size() == 1) {
            networks.get(0).onPlaceEndpoint(this);
        } else {
            setIoType(IOType.NONE);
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
        super.setFrontFacing(frontFacing);
        if (getWorld() != null && !getWorld().isRemote) {
            updateNetwork();
        }
    }

    @Override
    public boolean isValidFrontFacing(EnumFacing facing) {
        return !this.hasFrontFacing() || getFrontFacing() != facing;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        this.placed = true;
        World world = getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        IOType savedIoType = ioType;
        reconcileSavedTopology(world);
        if (ioType != savedIoType) {
            markAsDirty();
        }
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
            if (current != target) {
                updateNetwork(current, true);
                return;
            }
            IOType expectedIo = frontNet != null ? IOType.OUTPUT : IOType.INPUT;
            BlockPos oppositeRolePos = expectedIo == IOType.INPUT ? current.getActiveOutputPos() :
                    current.getActiveInputPos();
            if (ioType != expectedIo || pos.equals(oppositeRolePos)) {
                setIoType(expectedIo);
                current.invalidateEndpoints();
            }
            current.onEndpointLoad(this);
        } else if (current != null && current.getTotalSize() > 1) {
            updateNetwork(current, true);
        } else {
            setIoType(IOType.NONE);
            if (current != null) {
                current.onEndpointLoad(this);
            }
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        clearLinkPair();
        World world = getWorld();
        if (world != null && !world.isRemote) {
            LongDistanceNetwork.WorldData data = LongDistanceNetwork.WorldData.getExisting(world);
            if (data != null) {
                data.onEndpointUnload(this);
            }
        }
    }

    @Override
    protected void onReplaced(@Nullable MetaTileEntity replacement) {
        if (replacement instanceof ILDEndpoint next && next.getPipeType() == pipeType) {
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
        clearLinkPair();
        setIoType(IOType.NONE);
        LongDistanceNetwork network = LongDistanceNetwork.get(getWorld(), getPos());
        if (network != null) {
            network.onRemoveEndpoint(this);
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
        if (!placed || getWorld() == null || getWorld().isRemote) return;

        List<LongDistanceNetwork> networks = findNetworks();
        LongDistanceNetwork network = LongDistanceNetwork.get(getWorld(), getPos());
        if (network == null) {
            if (networks.isEmpty()) {
                setIoType(IOType.NONE);
                network = this.pipeType.createNetwork(getWorld());
                network.onPlaceEndpoint(this);
            } else if (networks.size() == 1) {
                networks.get(0).onPlaceEndpoint(this);
            }
        } else if (networks.size() > 1) {
            onRemoval();
        } else if (networks.size() == 1 && network == networks.get(0)) {
            network.onEndpointLoad(this);
        }
        if (networks.size() != 1) {
            setIoType(IOType.NONE);
        }
    }

    private List<LongDistanceNetwork> findNetworks() {
        List<LongDistanceNetwork> networks = new ArrayList<>();
        LongDistanceNetwork network = getMatchingNetwork(getWorld(), getPos().offset(getFrontFacing()));
        if (network != null) {
            networks.add(network);
            setIoType(IOType.OUTPUT);
        }
        network = getMatchingNetwork(getWorld(), getPos().offset(getOutputFacing()));
        if (network != null) {
            networks.add(network);
            setIoType(IOType.INPUT);
        }
        return networks;
    }

    @Nullable
    private LongDistanceNetwork getMatchingNetwork(World world, BlockPos pos) {
        LongDistanceNetwork network = LongDistanceNetwork.get(world, pos);
        return network != null && pipeType == network.getPipeType() ? network : null;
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
        this.ioType = Objects.requireNonNull(ioType);
    }

    @Override
    public ILDEndpoint getLink() {
        World world = getWorld();
        if (world == null) {
            return null;
        }
        if (this.link != null) {
            if (!this.link.isValid()) {
                clearLinkPair();
                LongDistanceNetwork network = LongDistanceNetwork.get(world, getPos());
                if (network != null) {
                    network.invalidateEndpoints();
                }
            } else if (!isTargetBlockLoaded(this.link, this.link.pos())) {
                clearLinkPair();
                return null;
            }
        }
        if (this.link == null) {
            LongDistanceNetwork network = LongDistanceNetwork.get(world, getPos());
            if (network != null && network.isValid()) {
                this.link = network.getOtherEndpoint(this);
            }
        }
        return this.link;
    }

    public static boolean isTargetBlockLoaded(ILDEndpoint endpoint, @Nullable BlockPos pos) {
        World targetWorld = endpoint.getWorld();
        return targetWorld != null && pos != null && targetWorld.isBlockLoaded(pos, false);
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
    public void onNeighborChanged(@NotNull EnumFacing facing) {}

    @Override
    public void markAsDirty() {
        World world = getWorld();
        if (world != null && !world.isRemote && world.isBlockLoaded(getPos(), false)) {
            markDirty();
        }
    }
}
