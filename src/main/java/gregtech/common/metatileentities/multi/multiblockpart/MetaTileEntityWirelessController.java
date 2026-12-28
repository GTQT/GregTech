package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.IWirelessController;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.api.wireless.WirelessEnergyService;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityPowerSubstation;
import gregtech.common.mui.WirelessChannelPanel;
import gregtech.common.wireless.WirelessEnergyServiceImpl;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.List;
import java.util.UUID;

public class MetaTileEntityWirelessController extends MetaTileEntityMultiblockPart
        implements IMultiblockAbilityPart<IWirelessController>, IWirelessController {

    // Rebalance every 60 seconds (PSS rebalance is infrequent by design)
    private static final int REBALANCE_INTERVAL = WirelessControllerMath.REBALANCE_INTERVAL;

    private int priority;
    private int channelId;
    private int rebalanceTimer = 0;
    private long lastLocalStored;

    public MetaTileEntityWirelessController(ResourceLocation metaTileEntityId, int tier) {
        super(metaTileEntityId, tier);
        this.priority = tier;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityWirelessController(metaTileEntityId, getTier());
    }

    @Override
    public MultiblockAbility<IWirelessController> getAbility() {
        return MultiblockAbility.WIRELESS_CONTROLLER;
    }

    @Override
    public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
        abilityInstances.add(this);
    }

    // ==================== Wireless Network Binding ====================

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.1"));
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.2"));
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.3"));
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.4"));
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.5"));
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.6"));
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.7"));
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.8"));
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.9"));
        double ratio = WirelessControllerMath.retentionRatio(getTier());
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.retention", (int) (ratio * 100)));
        tooltip.add(I18n.format("gregtech.machine.wireless_controller.tooltip.team"));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (shouldRenderOverlay()) {
            getFrontOverlay().renderSided(getFrontFacing(), renderState, translation, pipeline);
        }
    }

    @SideOnly(Side.CLIENT)
    @NotNull
    protected ICubeRenderer getFrontOverlay() {
        return Textures.FUSION_REACTOR_OVERLAY;
    }

    @Override
    public void update() {
        super.update();
        if (getWorld() == null || getWorld().isRemote) return;

        MetaTileEntityPowerSubstation pss = getPSS();
        if (pss == null) {
            lastLocalStored = 0;
            return;
        }

        rebalanceTimer++;
        if (rebalanceTimer >= REBALANCE_INTERVAL) {
            rebalanceTimer = 0;
            tryRebalance(pss);
        }
    }

    /**
     * Bidirectional rebalance between PSS local energyBank and the wireless pool.
     * <p>
     * Threshold = PSS capacity × retentionRatio[tier] - PSS stored > threshold → push excess to wireless pool - PSS
     * stored < threshold → pull deficit from wireless pool
     */
    private void tryRebalance(MetaTileEntityPowerSubstation pss) {
        UUID ownerId = this.getOwnerGT();
        if (ownerId == null) return;

        WirelessEnergyService service = WirelessEnergyServiceImpl.getService();
        if (service == null) return;
        int effectiveChannel = getEffectiveChannelId(service, ownerId);
        int dimension = getWorld().provider.getDimension();
        long position = getPos().toLong();
        service.updateEndpoint(ownerId, effectiveChannel, "pss:" + dimension + ':' + position, "pss_controller",
                dimension, position, true, false, getWorld().getTotalWorldTime());

        BigInteger capacity = pss.getCapacityByBigInteger();
        if (capacity == null || capacity.signum() <= 0) return;

        BigInteger localStored = pss.getStoredByBigInteger();
        lastLocalStored = pss.getStoredLong();

        long transferPerTick = getMaxTransferPerTick();
        long delta = WirelessControllerMath.computeRebalanceDelta(capacity, localStored, getTier(),
                transferPerTick, REBALANCE_INTERVAL);
        if (delta > 0) {
            // PSS has excess → push to wireless pool
            TransferResult result = service.insert(ownerId, effectiveChannel, delta, TransferContext.PSS_REBALANCE);
            if (result.isSuccess()) {
                pss.externalDrain(result.getAmountLong());
                lastLocalStored = pss.getStoredLong();
            }
        } else if (delta < 0) {
            // PSS deficit → pull from wireless pool
            TransferResult result = service.extractUpTo(ownerId, effectiveChannel, -delta,
                    TransferContext.PSS_REBALANCE);
            if (result.isSuccess() && result.getAmountLong() > 0) {
                pss.externalFill(result.getAmountLong());
                lastLocalStored = pss.getStoredLong();
            }
        }
    }

    /**
     * Calculates max transfer per tick using the formula: 7 * Σ(count_i * V[capacitor_tier_i] * 2^(capacitor_tier_i -
     * UHV) * 5^(controller_tier - UHV)) Only capacitors at UHV tier and above contribute to the transfer rate. Each
     * voltage tier's capacitors are counted separately.
     */
    private long getMaxTransferPerTick() {
        MetaTileEntityPowerSubstation pss = getPSS();
        if (pss == null) return 0;
        return WirelessControllerMath.maxTransferPerTick(getTier(), pss.getBatteryTierCounts());
    }

    // ==================== IWirelessController ====================

    @Override
    public void sentMTE() {
        // Wireless pool is now stateless with respect to nodes — no registration needed.
        // Initialize the persisted local energy snapshot.
        MetaTileEntityPowerSubstation pss = getPSS();
        if (pss != null) {
            lastLocalStored = pss.getStoredLong();
        }
    }

    @Override
    public void removeMTE() {
        // No-op: wireless pool does not track individual nodes.
        // Energy in the wireless pool from this PSS remains available to the network.
        lastLocalStored = 0;
    }

    public MetaTileEntityPowerSubstation getPSS() {
        if (this.getController() instanceof MetaTileEntityPowerSubstation powerStation
                && powerStation.isStructureFormed()) {
            return powerStation;
        }
        return null;
    }

    // ==================== Priority ====================

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public int getChannelId() {
        return channelId;
    }

    public void setChannelId(int channelId) {
        this.channelId = WirelessControllerMath.clampChannelId(channelId);
        markDirty();
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    @Override
    public @NotNull ModularPanel buildUI(PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        return WirelessChannelPanel.controller(this, guiData, syncManager, this::getMaxTransferPerTick);
    }

    private int getEffectiveChannelId(WirelessEnergyService service, UUID ownerId) {
        return service.getView(ownerId, channelId).isEmpty() ? 0 : channelId;
    }

    // ==================== Persistence ====================

    @Override
    public NBTTagCompound writeToNBT(@NotNull NBTTagCompound data) {
        data.setInteger("priority", this.priority);
        data.setInteger("wirelessChannel", this.channelId);
        data.setLong("lastLocalStored", this.lastLocalStored);
        return super.writeToNBT(data);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        this.priority = data.getInteger("priority");
        this.channelId = WirelessControllerMath.clampChannelId(data.getInteger("wirelessChannel"));
        this.lastLocalStored = data.getLong("lastLocalStored");
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeInt(this.priority);
        buf.writeVarInt(this.channelId);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.priority = buf.readInt();
        this.channelId = WirelessControllerMath.clampChannelId(buf.readVarInt());
    }
}
