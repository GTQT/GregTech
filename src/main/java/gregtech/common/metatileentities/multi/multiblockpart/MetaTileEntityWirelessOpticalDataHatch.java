package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.IDataAccessHatch;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.recipes.Recipe;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.api.wireless.IWirelessComputationService;
import gregtech.common.mui.WirelessChannelPanel;
import gregtech.common.wireless.WirelessComputationServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Wireless counterpart of the optical data transmitter/receiver hatch. The
 * source hatch registers itself into a wireless channel and the target hatch
 * queries that channel for available research recipes, so no optical pipes are
 * required. The channel list and persistence are shared with the wireless
 * computation network.
 */
public class MetaTileEntityWirelessOpticalDataHatch extends MetaTileEntityOpticalDataHatch {

    private static final int HEARTBEAT_INTERVAL = 20;

    private int channelId;
    @Nullable
    private UUID registeredOwner;
    @Nullable
    private UUID registeredNetworkId;
    private int registeredChannelId = -1;
    @Nullable
    private String registeredKey;
    private boolean traversingRecipe;

    public MetaTileEntityWirelessOpticalDataHatch(ResourceLocation metaTileEntityId, int tier, boolean isTransmitter) {
        super(metaTileEntityId, tier, isTransmitter);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityWirelessOpticalDataHatch(metaTileEntityId, getTier(), isTransmitter());
    }

    @Override
    protected boolean isWireless() {
        return true;
    }

    @Override
    protected boolean openGUIOnRightClick() {
        return true;
    }

    @Override
    public boolean isRecipeAvailable(@NotNull Recipe recipe, @NotNull Collection<IDataAccessHatch> seen) {
        seen.add(this);
        if (!isAttachedToMultiBlock()) return false;
        if (isTransmitter()) {
            MultiblockControllerBase controller = getController();
            if (controller == null || !controller.isActive()) return false;
            return IDataAccessHatch.anyRecipeAvailable(
                    controller.getAbilities(MultiblockAbility.DATA_ACCESS_HATCH), seen, recipe) ||
                    IDataAccessHatch.anyRecipeAvailable(
                            controller.getAbilities(MultiblockAbility.OPTICAL_DATA_RECEPTION), seen, recipe);
        }
        if (traversingRecipe) return false;
        IWirelessComputationService service = WirelessComputationServiceImpl.getService();
        if (service == null) return false;
        UUID ownerId = getOwnerGT();
        if (ownerId == null) return false;
        traversingRecipe = true;
        try {
            return service.isRecipeAvailable(ownerId, channelId, recipe, seen);
        } finally {
            traversingRecipe = false;
        }
    }

    // ==================== Wireless Network ====================

    private static String sourceKey(int dimension, long posLong) {
        return "optical:" + dimension + ":" + posLong;
    }

    @Override
    public void update() {
        super.update();
        if (getWorld() == null || getWorld().isRemote || !isTransmitter()) return;
        if (getWorld().getTotalWorldTime() % HEARTBEAT_INTERVAL != 0) return;
        syncSourceRegistration();
    }

    private boolean isHatchActiveInWorld(World world, BlockPos pos) {
        return isValid() && ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos) &&
                ChunkUnloadChecks.getActiveLoadedChunk(world, pos) != null &&
                world.getTileEntity(pos) == getHolder();
    }

    private void syncSourceRegistration() {
        World world = getWorld();
        if (!isTransmitter() || world == null || world.isRemote) return;
        IWirelessComputationService service = WirelessComputationServiceImpl.getService();
        if (service == null) return;

        BlockPos pos = getPos();
        if (pos == null || !isHatchActiveInWorld(world, pos)) {
            unregisterCurrentSource();
            return;
        }

        UUID ownerId = getOwnerGT();
        MultiblockControllerBase controller = getController();
        boolean formed = controller != null && controller.isStructureFormed();
        if (!formed || ownerId == null) {
            unregisterCurrentSource();
            return;
        }

        int dim = world.provider.getDimension();
        long posLong = pos.toLong();
        String key = sourceKey(dim, posLong);
        UUID networkId = WirelessTeamResolver.resolveNetworkId(ownerId);

        if (registeredKey != null && (!key.equals(registeredKey) ||
                registeredChannelId != channelId ||
                !ownerId.equals(registeredOwner) ||
                !Objects.equals(networkId, registeredNetworkId))) {
            unregisterCurrentSource();
        }

        service.registerDataProvider(ownerId, channelId, key, dim, posLong, this);
        registeredOwner = ownerId;
        registeredNetworkId = networkId;
        registeredChannelId = channelId;
        registeredKey = key;
    }

    private void unregisterCurrentSource() {
        if (registeredKey == null) return;
        UUID owner = registeredOwner;
        UUID networkId = registeredNetworkId;
        int oldChannel = registeredChannelId;
        String oldKey = registeredKey;
        registeredOwner = null;
        registeredNetworkId = null;
        registeredChannelId = -1;
        registeredKey = null;

        IWirelessComputationService service = WirelessComputationServiceImpl.getService();
        if (service instanceof WirelessComputationServiceImpl impl) {
            if (networkId != null) {
                impl.unregisterDataProviderFromNetwork(networkId, oldChannel, oldKey, this);
            } else if (owner != null) {
                impl.unregisterDataProvider(owner, oldChannel, oldKey, this);
            }
        } else if (service != null && owner != null) {
            service.unregisterDataProvider(owner, oldChannel, oldKey);
        }
    }

    @Override
    public void removeFromMultiBlock(MultiblockControllerBase controllerBase) {
        super.removeFromMultiBlock(controllerBase);
        if (isTransmitter() && (getWorld() == null || !getWorld().isRemote)) {
            unregisterCurrentSource();
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (isTransmitter() && (getWorld() == null || !getWorld().isRemote)) {
            unregisterCurrentSource();
        }
    }

    @Override
    public void onRemoval() {
        super.onRemoval();
        if (isTransmitter() && (getWorld() == null || !getWorld().isRemote)) {
            unregisterCurrentSource();
        }
    }

    // ==================== Tooltip ====================

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        tooltip.add(I18n.format(isTransmitter() ?
                "gregtech.machine.data_access_hatch.optical.wireless.transmitter.tooltip" :
                "gregtech.machine.data_access_hatch.optical.wireless.receiver.tooltip"));
        tooltip.add(I18n.format("gregtech.machine.data_access_hatch.optical.wireless.channel_hint"));
    }

    // ==================== GUI ====================

    @Override
    public boolean usesMui2() {
        return true;
    }

    @Override
    public @NotNull ModularPanel buildUI(PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        return WirelessChannelPanel.opticalData(this, guiData, syncManager);
    }

    // ==================== Channel Persistence ====================

    public int getChannelId() {
        return channelId;
    }

    public void setChannelId(int channelId) {
        int next = WirelessControllerMath.clampChannelId(channelId);
        World world = getWorld();
        if (world != null && !world.isRemote) {
            BlockPos pos = getPos();
            if (pos == null || !isHatchActiveInWorld(world, pos)) {
                if (isTransmitter()) unregisterCurrentSource();
                return;
            }
        }
        if (this.channelId == next) return;
        if (isTransmitter() && (world == null || !world.isRemote)) {
            unregisterCurrentSource();
        }
        this.channelId = next;
        markDirty();
        if (isTransmitter() && world != null && !world.isRemote) {
            syncSourceRegistration();
        }
    }

    @Override
    public NBTTagCompound writeToNBT(@NotNull NBTTagCompound data) {
        data.setInteger("wirelessChannel", channelId);
        return super.writeToNBT(data);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        int next = WirelessControllerMath.clampChannelId(data.getInteger("wirelessChannel"));
        if (isTransmitter() && registeredKey != null && registeredChannelId != next &&
                (getWorld() == null || !getWorld().isRemote)) {
            unregisterCurrentSource();
        }
        channelId = next;
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeVarInt(channelId);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        channelId = WirelessControllerMath.clampChannelId(buf.readVarInt());
    }
}
