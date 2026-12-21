package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;
import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.heat.IHeatPriorityProvider;
import gregtech.api.heat.IHeatTrendSource;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.api.heat.OverheatWarning;
import gregtech.api.heat.ThermalPriority;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerMath;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.widget.HeatTrendPanel;
import gregtech.api.mui.widget.HeatTrendWidget;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleOverlayRenderer;
import gregtech.common.pipelike.heat.BlockHeatConductor;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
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
import com.cleanroommc.modularui.value.DoubleValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ProgressWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;

public class MetaTileEntityHeatHatch extends MetaTileEntityMultiblockPart
        implements IMultiblockAbilityPart<IHeatable>, IHeatPriorityProvider, IHeatTrendSource {

    protected final IHeatable heatable;
    boolean isExportHatch;

    public MetaTileEntityHeatHatch(ResourceLocation metaTileEntityId, int tier, boolean isExportHatch) {
        super(metaTileEntityId, tier);
        this.isExportHatch = isExportHatch;

        if (isExportHatch) {
            this.heatable = HeatContainerHandler.emitterContainer(this, GTValues.V[tier] * 64L, (tier + 1) * 200 + 273,
                    GTValues.V[tier] * 20);
            ((HeatContainerHandler) this.heatable).setSideOutputCondition(s -> s == getFrontFacing());
        } else {
            this.heatable = HeatContainerHandler.receiverContainer(this, GTValues.V[tier] * 64L, (tier + 1) * 200 + 273,
                    GTValues.V[tier] * 20);
            ((HeatContainerHandler) this.heatable).enableSensibleHeat(0);
            ((HeatContainerHandler) this.heatable).setSideInputCondition(s -> s == getFrontFacing());
        }
    }

    @Override
    public ThermalPriority getThermalPriority() {
        return getController() instanceof IHeatPriorityProvider provider ?
                provider.getThermalPriority() : ThermalPriority.PREHEAT_READY;
    }

    @Override
    public int getHeatWeight() {
        return getController() instanceof IHeatPriorityProvider provider ? provider.getHeatWeight() : 1;
    }

    @Override
    public double getHeatDemandHu() {
        return getController() instanceof IHeatPriorityProvider provider ?
                provider.getHeatDemandHu() : Double.POSITIVE_INFINITY;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (shouldRenderOverlay()) {
            getOverlay().renderSided(getFrontFacing(), renderState, translation, pipeline);
        }
    }

    @SideOnly(Side.CLIENT)
    @NotNull
    private SimpleOverlayRenderer getOverlay() {
        if (isExportHatch) {
            return Textures.HEAT_OUT;
        } else {
            return Textures.HEAT_IN;
        }
    }

    @Override
    public MultiblockAbility<IHeatable> getAbility() {
        return isExportHatch ? MultiblockAbility.OUTPUT_HEAT : MultiblockAbility.INPUT_HEAT;
    }

    @Override
    public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
        abilityInstances.add(heatable);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityHeatHatch(metaTileEntityId, getTier(), isExportHatch);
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
        return super.getCapability(capability, side);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        if (isExportHatch) {
            tooltip.add(I18n.format("gregtech.machine.heat_hatch.output.tooltip"));
            tooltip.add(I18n.format("gregtech.universal.tooltip.heat_out_till", GTValues.V[getTier()] * 20));
        } else {
            tooltip.add(I18n.format("gregtech.machine.heat_hatch.input.tooltip"));
            tooltip.add(I18n.format("gregtech.universal.tooltip.heat_in_till", GTValues.V[getTier()] * 20));
        }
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
        IntSyncValue tempSync = new IntSyncValue(heatable::getTemperature);
        IntSyncValue maxTempSync = new IntSyncValue(heatable::getMaxTemperature);
        LongSyncValue storedSync = new LongSyncValue(heatable::getHeatStored);
        LongSyncValue capSync = new LongSyncValue(heatable::getHeatCapacity);
        LongSyncValue inPerSecSync = new LongSyncValue(heatable::getInputPerSec);
        LongSyncValue outPerSecSync = new LongSyncValue(heatable::getOutputPerSec);

        guiSyncManager.syncValue("hatch_temp", tempSync);
        guiSyncManager.syncValue("hatch_max_temp", maxTempSync);
        guiSyncManager.syncValue("hatch_stored", storedSync);
        guiSyncManager.syncValue("hatch_cap", capSync);
        guiSyncManager.syncValue("hatch_in_sec", inPerSecSync);
        guiSyncManager.syncValue("hatch_out_sec", outPerSecSync);

        ProgressWidget heatBar = new ProgressWidget()
                .pos(7, 19)
                .size(162, 7)
                .direction(ProgressWidget.Direction.RIGHT)
                .texture(GTGuiTextures.PROGRESS_BAR_HEAT_TEMP, -1)
                .value(new DoubleValue.Dynamic(
                        () -> MultiblockControllerMath.heatProgress(storedSync.getLongValue(), capSync.getLongValue()),
                        d -> {}));

        return GTGuis.createPanel(this, 176, 166)
                .child(IKey.lang(getMetaFullName()).asWidget().pos(7, 6))
                .child(heatBar)
                .child(IKey.dynamic(() -> IKey.lang("gregtech.heat.ui.temperature",
                        tempSync.getIntValue(), maxTempSync.getIntValue()).get())
                        .asWidget().pos(7, 32))
                .child(IKey.dynamic(() -> IKey.lang("gregtech.heat.trend.header.stored",
                        TextFormattingUtil.formatNumbers(storedSync.getLongValue()),
                        TextFormattingUtil.formatNumbers(capSync.getLongValue())).get())
                        .asWidget().pos(7, 45))
                .child(IKey.dynamic(() -> {
                    long inHu = Math.round(inPerSecSync.getLongValue() / 20.0);
                    long outHu = Math.round(outPerSecSync.getLongValue() / 20.0);
                    return IKey.lang("gregtech.heat.trend.header.flux",
                            HeatTrendWidget.formatSignedLong(inHu - outHu),
                            TextFormattingUtil.formatNumbers(inHu),
                            TextFormattingUtil.formatNumbers(outHu)).get();
                }).asWidget().pos(7, 58))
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
    public int getTrendRequiredTemperatureK() {
        return getController() instanceof IHeatTrendSource controllerTrend ?
                controllerTrend.getTrendRequiredTemperatureK() : 0;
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
