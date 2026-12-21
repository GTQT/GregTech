package gregtech.api.metatileentity.multiblock;

import gregtech.api.capability.IHeatMachine;
import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.HeatMultiblockRecipeLogic;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.heat.IHeatPriorityProvider;
import gregtech.api.heat.IHeatTrendSource;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.api.heat.OverheatWarning;
import gregtech.api.heat.ThermalPriority;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.api.metatileentity.multiblock.ui.TemplateBarBuilder;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuiTheme;
import gregtech.api.mui.widget.HeatTrendPanel;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.util.HeatHatchUtil;
import gregtech.api.util.KeyUtil;
import gregtech.api.util.TextFormattingUtil;
import gregtech.common.ConfigHolder;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

public abstract class HeatMultiblockController extends RecipeMapMultiblockController
        implements ProgressBarMultiblock, IHeatMachine, IHeatPriorityProvider, IHeatTrendSource {

    @Override
    public ThermalPriority getThermalPriority() {
        return isStructureFormed() && recipeMapWorkable != null && recipeMapWorkable.getProgress() > 0 ?
                ThermalPriority.ACTIVE_PROCESS : ThermalPriority.PREHEAT_READY;
    }

    List<IHeatable> heatHatch = null;

    public HeatMultiblockController(ResourceLocation metaTileEntityId,
                                    RecipeMap<?> recipeMap) {
        super(metaTileEntityId, recipeMap);
        this.recipeMapWorkable = new HeatMultiblockRecipeLogic(this);
    }

    public List<IHeatable> getHeatHatch() {
        return heatHatch;
    }

    @Override
    protected void initializeAbilities() {
        this.inputInventory = new ItemHandlerList(getAbilities(MultiblockAbility.IMPORT_ITEMS));
        this.inputFluidInventory = new FluidTankList(allowSameFluidFillForOutputs(),
                getAbilities(MultiblockAbility.IMPORT_FLUIDS));
        this.outputInventory = new ItemHandlerList(getAbilities(MultiblockAbility.EXPORT_ITEMS));
        this.outputFluidInventory = new FluidTankList(allowSameFluidFillForOutputs(),
                getAbilities(MultiblockAbility.EXPORT_FLUIDS));


        if (!getAbilities(MultiblockAbility.INPUT_HEAT).isEmpty())
            heatHatch = getAbilities(MultiblockAbility.INPUT_HEAT);
        else if (!getAbilities(MultiblockAbility.OUTPUT_HEAT).isEmpty())
            heatHatch = getAbilities(MultiblockAbility.OUTPUT_HEAT);
        else heatHatch = null;
    }

    @Override
    public boolean hasMaintenanceMechanics() {
        return false;
    }

    @Override
    public int getProgressBarCount() {
        return 1;
    }

    @Override
    public GTGuiTheme getUITheme() {
        return GTGuiTheme.STEEL;
    }

    private long getHatchOverheatTemperatures() {
        return isStructureFormed() ? HeatHatchUtil.packActiveOverheat(getHeatHatch(), getTrendWorldTick()) : 0L;
    }

    private static IKey overheatText(long temperatures) {
        return KeyUtil.lang(TextFormatting.RED, "gregtech.top.heat.overheat",
                (int) (temperatures >>> 32), (int) temperatures);
    }

    @Override
    protected void configureWarningText(MultiblockUIBuilder builder) {
        super.configureWarningText(builder);
        builder.addCustom((manager, syncer) -> {
            long temperatures = syncer.syncLong(this::getHatchOverheatTemperatures);
            if (temperatures != 0L) manager.add(overheatText(temperatures));
            if (syncer.syncBoolean(() -> isStructureFormed() && getHeatStored() == 0)) {
                manager.add(KeyUtil.lang(TextFormatting.YELLOW,
                        "gregtech.multiblock.heat_multiblock.no_heat"));
            }
        });
    }

    @Override
    public void registerBars(List<UnaryOperator<TemplateBarBuilder>> bars, PanelSyncManager syncManager) {
        LongSyncValue heatFilledValue = new LongSyncValue(this::getHeatStored);
        LongSyncValue heatCapacityValue = new LongSyncValue(this::getHeatCapacity);
        syncManager.syncValue("heat_filled", heatFilledValue);
        syncManager.syncValue("heat_capacity", heatCapacityValue);
        LongSyncValue overheat = new LongSyncValue(this::getHatchOverheatTemperatures);
        syncManager.syncValue("heat_overheat_temperatures", overheat);

        bars.add(barTest -> barTest
                .progress(() -> MultiblockControllerMath.heatProgress(
                        heatFilledValue.getLongValue(), heatCapacityValue.getLongValue()))
                .texture(GTGuiTextures.PROGRESS_BAR_HEAT_TEMP)
                .tooltipBuilder(tooltip -> {
                    if (isStructureFormed()) {
                        long temperatures = overheat.getLongValue();
                        if (temperatures != 0L) tooltip.addLine(overheatText(temperatures));
                        if (heatFilledValue.getLongValue() == 0L) {
                            tooltip.addLine(IKey.lang("gregtech.multiblock.heat_multiblock.no_heat"));
                        } else {
                            tooltip.addLine(IKey.lang("gregtech.multiblock.heat_multiblock.heat_bar_hover",
                                    heatFilledValue.getLongValue(), heatCapacityValue.getLongValue()));
                        }
                    } else {
                        tooltip.addLine(IKey.lang("gregtech.multiblock.invalid_structure"));
                    }
                }));
    }

    public long getUsableHeat(int requiredTemperature) {
        List<IHeatable> hatches = getHeatHatch();
        if (hatches != null && !hatches.isEmpty()) return HeatHatchUtil.getUsableHeat(hatches, requiredTemperature);
        // Legacy controllers can expose a single internal store instead of hatch abilities.
        return getTemperature() >= requiredTemperature ? getHeatStored() : 0L;
    }

    public int getQualifiedOperatingTemperature(int requiredTemperature, long requestedHeat) {
        List<IHeatable> hatches = getHeatHatch();
        if (hatches != null && !hatches.isEmpty()) {
            return HeatHatchUtil.getQualifiedOperatingTemperature(hatches, requiredTemperature, requestedHeat);
        }
        return requestedHeat > 0 && getUsableHeat(requiredTemperature) >= requestedHeat ? getTemperature() : 0;
    }

    public boolean consumeQualifiedHeat(long amount, int requiredTemperature, boolean simulate) {
        List<IHeatable> hatches = getHeatHatch();
        if (hatches != null && !hatches.isEmpty()) {
            return HeatHatchUtil.consumeQualifiedHeat(hatches, amount, requiredTemperature, simulate);
        }
        if (amount < 0 || getUsableHeat(requiredTemperature) < amount) return false;
        if (!simulate && amount > 0) changeHeat(-amount);
        return true;
    }

    public void changeHeat(long amount) {
        // 总量守恒的公平分摊：已满/已空的热仓会被跳过，剩余量继续平摊给其它热仓，
        // 避免“平均扣但某个热仓只有 0 HU，导致实际扣除量不足”的问题。
        HeatHatchUtil.distribute(getHeatHatch(), amount);
    }

    public long getHeatStored() {
        return MultiblockControllerMath.sumHeatStored(this.getHeatHatch());
    }

    public long getHeatCapacity() {
        return MultiblockControllerMath.sumHeatCapacity(this.getHeatHatch());
    }

    @Override
    public int getTemperature() {
        return MultiblockControllerMath.maxHeatTemperature(this.getHeatHatch());
    }

    @Override
    public @NotNull List<ITextComponent> getDataInfo() {
        List<ITextComponent> list = new ArrayList<>();
        if (recipeMapWorkable.getMaxProgress() > 0) {
            list.add(new TextComponentTranslation("behavior.tricorder.workable_progress",
                    new TextComponentTranslation(
                            TextFormattingUtil.formatNumbers(recipeMapWorkable.getProgress() / 20)).setStyle(
                            new Style().setColor(TextFormatting.GREEN)),
                    new TextComponentTranslation(
                            TextFormattingUtil.formatNumbers(recipeMapWorkable.getMaxProgress() / 20)).setStyle(
                            new Style().setColor(TextFormatting.YELLOW))
            ));
        }

        if (ConfigHolder.machines.enableMaintenance && hasMaintenanceMechanics()) {
            list.add(new TextComponentTranslation("behavior.tricorder.multiblock_maintenance",
                    new TextComponentTranslation(
                            TextFormattingUtil.formatNumbers(getNumMaintenanceProblems())).setStyle(
                            new Style().setColor(TextFormatting.RED))
            ));
        }

        if (recipeMapWorkable.getParallelLimit() > 1) {
            list.add(new TextComponentTranslation("behavior.tricorder.multiblock_parallel",
                    new TextComponentTranslation(
                            TextFormattingUtil.formatNumbers(recipeMapWorkable.getParallelLimit())).setStyle(
                            new Style().setColor(TextFormatting.GREEN))
            ));
        }

        return list;
    }

    @Override
    public boolean isMultiblockPartWeatherResistant(@NotNull IMultiblockPart part) {
        return true;
    }

    @Override
    public boolean getIsWeatherOrTerrainResistant() {
        return true;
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
        return isStructureFormed() ? getTemperature() : HeatContainerHandler.AMBIENT_TEMPERATURE;
    }

    @Override
    public int getTrendRequiredTemperatureK() {
        if (!isStructureFormed()) return 0;
        return recipeMapWorkable instanceof HeatMultiblockRecipeLogic heatLogic ?
                heatLogic.getRecipeRequiredTemperature() : 0;
    }

    @Override
    public int getTrendMaxTemperatureK() {
        return isStructureFormed() ? HeatHatchUtil.getTrendMaxTemperatureK(getHeatHatch(), getTrendWorldTick()) :
                HeatContainerHandler.AMBIENT_TEMPERATURE;
    }

    @Override
    public int getTrendOverheatAttemptK() {
        return isStructureFormed() ? HeatHatchUtil.getTrendOverheatAttemptK(getHeatHatch(), getTrendWorldTick()) : 0;
    }

    @Override
    public long getTrendStoredHu() {
        return isStructureFormed() ? getHeatStored() : 0L;
    }

    @Override
    public long getTrendCapacityHu() {
        return isStructureFormed() ? getHeatCapacity() : 0L;
    }

    @Override
    public long getTrendInputHuPerTick() {
        if (!isStructureFormed()) return 0L;
        List<IHeatable> hatches = getHeatHatch();
        if (hatches == null || hatches.isEmpty()) return 0L;
        long sumPerSec = 0L;
        for (IHeatable hatch : hatches) {
            if (hatch != null) sumPerSec += hatch.getInputPerSec();
        }
        return Math.round(sumPerSec / 20.0);
    }

    @Override
    public long getTrendOutputHuPerTick() {
        if (!isStructureFormed()) return 0L;
        List<IHeatable> hatches = getHeatHatch();
        if (hatches == null || hatches.isEmpty()) return 0L;
        long sumPerSec = 0L;
        for (IHeatable hatch : hatches) {
            if (hatch != null) sumPerSec += hatch.getOutputPerSec();
        }
        return Math.round(sumPerSec / 20.0);
    }
}
