package gregtech.common.metatileentities.electric;

import gregtech.api.GTValues;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.heat.HeatBodySpec;
import gregtech.api.heat.IHeatTrendSource;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.api.heat.OverheatWarning;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.TieredMetaTileEntityWithControl;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerMath;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.widget.HeatTrendPanel;
import gregtech.api.mui.widget.HeatTrendWidget;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.pipelike.heat.BlockHeatConductor;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.value.DoubleValue;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ProgressWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static gregtech.api.GTValues.V;
import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.api.capability.GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;

public class MetaTileEntityElectricHeater extends TieredMetaTileEntityWithControl
        implements IControllable, IHeatTrendSource {

    protected final IHeatable heatable;

    public MetaTileEntityElectricHeater(ResourceLocation metaTileEntityId, int tier) {
        super(metaTileEntityId, tier);
        long capacity = V[tier] * 64L;
        int rating = (tier + 1) * 200 + 273;
        // A matched hatch can equalize in one ramp step. Plateau replenishment uses the continuous heater power.
        double conductance = HeatBodySpec.working(capacity, rating).sensibleCapacity * 0.5;
        HeatContainerHandler emitter = HeatContainerHandler.emitterContainer(this, capacity, rating, V[tier] * 20)
                .enableSensibleHeat(conductance, V[tier]);
        emitter.setSideOutputCondition(s -> s == getFrontFacing());
        this.heatable = emitter;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity iGregTechTileEntity) {
        return new MetaTileEntityElectricHeater(metaTileEntityId, getTier());
    }

    @Override
    public void update() {
        World world = getWorld();
        if (world == null) return;
        super.update();
        if (world.isRemote) return;

        long tierPower = V[getTier()];
        HeatContainerHandler emitter = (HeatContainerHandler) heatable;
        SensibleHeatLedger heat = emitter.getSensibleHeatLedger();
        boolean powered = energyContainer.getEnergyStored() >= tierPower;
        if (isWorkingEnabled() && powered) {
            long paid = energyContainer.extractEnergy(Math.min(tierPower, (long) heat.remainingHu()));
            if (paid > 0 && emitter.changeHeat(paid) != paid) {
                throw new IllegalStateException("Electric heater could not store paid heat");
            }
            setActive(paid > 0);
        } else {
            setActive(false);
            if (!powered && heat.storedHu() > 0 && getOffsetTimer() % 20 == 0) {
                emitter.changeHeatExact(-Math.min(heat.storedHu(), 5.0 * heat.spec().sensibleCapacity));
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(@NotNull NBTTagCompound data) {
        super.writeToNBT(data);
        data.setLong("WarmupHu", Math.min(32L * V[getTier()], heatable.getHeatStored()));
        return data;
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound data) {
        super.readFromNBT(data);
        HeatContainerHandler emitter = (HeatContainerHandler) heatable;
        if (data.getCompoundTag(emitter.getName()).getInteger("ThermalModelVersion") >= 2) return;
        if (!data.hasKey("WarmupHu")) {
            setWorkingEnabled(true);
            return;
        }
        // Old saves carried both an output buffer and a warmup credit. They now share a single account.
        long warmup = Math.min(32L * V[getTier()], data.getLong("WarmupHu"));
        if (warmup > emitter.getHeatStored()) emitter.setHeatStored(warmup);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        Textures.HEATER_OVERLAY.renderOrientedState(renderState, translation, pipeline, getFrontFacing(),
                isActive(), isWorkingEnabled());
    }

    @Override
    public boolean hasFixedDirectionalPipePort(@NotNull BlockPipe<?, ?, ?> pipeBlock) {
        return pipeBlock instanceof BlockHeatConductor;
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == CAPABILITY_HEAT_CONTAINER) {
            return side == null || side == getFrontFacing() ? CAPABILITY_HEAT_CONTAINER.cast(heatable) : null;
        }
        if (capability == CAPABILITY_CONTROLLABLE) return CAPABILITY_CONTROLLABLE.cast(this);
        return super.getCapability(capability, side);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        tooltip.add(I18n.format("gregtech.machine.electric_heater.tooltip"));
        tooltip.add(I18n.format("gregtech.universal.tooltip.heat_out_till", GTValues.V[getTier()] * 20));
        tooltip.add(I18n.format("gregtech.universal.tooltip.max_temperature", heatable.getMaxTemperature()));
        tooltip.add(I18n.format("gregtech.universal.tooltip.heat_storage_capacity", heatable.getHeatCapacity()));
        tooltip.add(I18n.format("gregtech.universal.enabled"));
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        BooleanSyncValue workingSync = new BooleanSyncValue(this::isWorkingEnabled, this::setWorkingEnabled);
        IntSyncValue tempSync = new IntSyncValue(heatable::getTemperature);
        IntSyncValue maxTempSync = new IntSyncValue(heatable::getMaxTemperature);
        LongSyncValue storedSync = new LongSyncValue(heatable::getHeatStored);
        LongSyncValue capSync = new LongSyncValue(heatable::getHeatCapacity);
        LongSyncValue inPerSecSync = new LongSyncValue(heatable::getInputPerSec);
        LongSyncValue outPerSecSync = new LongSyncValue(heatable::getOutputPerSec);
        LongSyncValue energySync = new LongSyncValue(energyContainer::getEnergyStored);
        LongSyncValue energyCapSync = new LongSyncValue(energyContainer::getEnergyCapacity);

        guiSyncManager.syncValue("heater_working", workingSync);
        guiSyncManager.syncValue("heater_temp", tempSync);
        guiSyncManager.syncValue("heater_max_temp", maxTempSync);
        guiSyncManager.syncValue("heater_stored", storedSync);
        guiSyncManager.syncValue("heater_cap", capSync);
        guiSyncManager.syncValue("heater_in_sec", inPerSecSync);
        guiSyncManager.syncValue("heater_out_sec", outPerSecSync);
        guiSyncManager.syncValue("heater_eu", energySync);
        guiSyncManager.syncValue("heater_eu_cap", energyCapSync);

        ProgressWidget heatBar = new ProgressWidget()
                .pos(7, 19)
                .size(162, 7)
                .direction(ProgressWidget.Direction.RIGHT)
                .texture(GTGuiTextures.PROGRESS_BAR_HEAT_TEMP, -1)
                .value(new DoubleValue.Dynamic(
                        () -> MultiblockControllerMath.heatProgress(storedSync.getLongValue(), capSync.getLongValue()),
                        d -> {}));

        ToggleButton workingButton = new ToggleButton()
                .pos(7, 79)
                .size(96, 16)
                .value(workingSync)
                .overlay(IKey.dynamic(() -> IKey.lang(workingSync.getBoolValue() ?
                        "gregtech.heat.ui.working_enabled" : "gregtech.heat.ui.working_disabled").get())
                        .color(Color.WHITE.main)
                        .shadow(false));

        return GTGuis.createPanel(this, 176, 186)
                .child(IKey.lang(getMetaFullName()).asWidget().pos(7, 6))
                .child(heatBar)
                .child(IKey.dynamic(() -> IKey.lang("gregtech.heat.ui.temperature",
                        tempSync.getIntValue(), maxTempSync.getIntValue()).get())
                        .asWidget().pos(7, 30))
                .child(IKey.dynamic(() -> IKey.lang("gregtech.heat.trend.header.stored",
                        TextFormattingUtil.formatNumbers(storedSync.getLongValue()),
                        TextFormattingUtil.formatNumbers(capSync.getLongValue())).get())
                        .asWidget().pos(7, 42))
                .child(IKey.dynamic(() -> {
                    long inHu = Math.round(inPerSecSync.getLongValue() / 20.0);
                    long outHu = Math.round(outPerSecSync.getLongValue() / 20.0);
                    return IKey.lang("gregtech.heat.trend.header.flux",
                            HeatTrendWidget.formatSignedLong(inHu - outHu),
                            TextFormattingUtil.formatNumbers(inHu),
                            TextFormattingUtil.formatNumbers(outHu)).get();
                }).asWidget().pos(7, 54))
                .child(IKey.dynamic(() -> IKey.lang("gregtech.heat.ui.energy",
                        TextFormattingUtil.formatNumbers(energySync.getLongValue()),
                        TextFormattingUtil.formatNumbers(energyCapSync.getLongValue())).get())
                        .asWidget().pos(7, 66))
                .child(workingButton)
                .child(createPlayerInventoryLogo(17))
                .child(SlotGroupWidget.playerInventory(false).left(7).bottom(7));
    }

    @Override
    protected void registerSidePanelButtons(@NotNull SidePanel sidePanel) {
        super.registerSidePanelButtons(sidePanel);
        sidePanel.add(HeatTrendPanel.createButton(sidePanel.getSyncManager(), getStackForm(), this));
    }

    @Override
    public long getTrendWorldTick() {
        return getWorld() == null ? 0L : getWorld().getTotalWorldTime();
    }

    @Override
    public int getTrendTemperatureK() {
        return heatable.getTemperature();
    }

    @Override
    public int getTrendMaxTemperatureK() {
        return heatable.getMaxTemperature();
    }

    @Override
    public int getTrendOverheatAttemptK() {
        if (heatable instanceof IThermalEndpoint endpoint) {
            OverheatWarning warning = endpoint.getOverheatWarning();
            if (warning != null && warning.isActive(getTrendWorldTick())) {
                return warning.getSourceTemperature();
            }
        }
        return 0;
    }

    @Override
    public long getTrendStoredHu() {
        return heatable.getHeatStored();
    }

    @Override
    public long getTrendCapacityHu() {
        return heatable.getHeatCapacity();
    }

    @Override
    public long getTrendInputHuPerTick() {
        return Math.round(heatable.getInputPerSec() / 20.0);
    }

    @Override
    public long getTrendOutputHuPerTick() {
        return Math.round(heatable.getOutputPerSec() / 20.0);
    }

}
