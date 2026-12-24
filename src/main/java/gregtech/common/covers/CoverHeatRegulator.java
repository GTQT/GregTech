package gregtech.common.covers;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IHeatable;
import gregtech.api.cover.CoverBase;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverWithUI;
import gregtech.api.cover.CoverableView;
import gregtech.api.heat.IHeatRegulatorCover;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.mui.widget.GTTextFieldWidget;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.DoubleSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.google.common.collect.MapMaker;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntSupplier;

public class CoverHeatRegulator extends CoverBase implements CoverWithUI, IControllable, IHeatRegulatorCover {

    public static final long MIN_FLUX_HU_PER_TICK = 0L;
    public static final long MAX_FLUX_HU_PER_TICK = 1_000_000_000L;
    public static final long DEFAULT_FLUX_HU_PER_TICK = 400L;

    public static final int MIN_TARGET_TEMP_K = 293;
    public static final int MAX_TARGET_TEMP_K = 100_000;
    public static final int DEFAULT_TARGET_TEMP_K = 2200;

    public enum RedstoneMode {
        IGNORE, HIGH, LOW;

        private static final RedstoneMode[] MODES = values();

        private static RedstoneMode fromId(int id) {
            return id >= 0 && id < MODES.length ? MODES[id] : IGNORE;
        }
    }

    private RedstoneMode redstoneMode = RedstoneMode.IGNORE;
    private boolean isWorkingAllowed = true;
    private long maxFluxHuPerTick = DEFAULT_FLUX_HU_PER_TICK;
    private int maxTargetTempK = DEFAULT_TARGET_TEMP_K;
    private int hysteresisK;
    private boolean tempLatched;
    private Map<IHeatable, Boolean> latchedTargets;

    private long quotaTick = Long.MIN_VALUE;
    private long usedHuThisTick;
    private long feedbackTick = Long.MIN_VALUE;
    private double passedHu;
    private ThermalStatus status = ThermalStatus.IDLE;

    public CoverHeatRegulator(@NotNull CoverDefinition definition, @NotNull CoverableView coverableView,
                              @NotNull EnumFacing attachedSide) {
        super(definition, coverableView, attachedSide);
    }

    public static long clampFluxLimit(long fluxHuPerTick) {
        return Math.max(MIN_FLUX_HU_PER_TICK, Math.min(MAX_FLUX_HU_PER_TICK, fluxHuPerTick));
    }

    public static int clampTargetTemp(int targetTempK) {
        return Math.max(MIN_TARGET_TEMP_K, Math.min(MAX_TARGET_TEMP_K, targetTempK));
    }

    public long getMaxFluxHuPerTick() {
        return maxFluxHuPerTick;
    }

    public void setMaxFluxHuPerTick(long maxFluxHuPerTick) {
        long clamped = clampFluxLimit(maxFluxHuPerTick);
        if (this.maxFluxHuPerTick != clamped) {
            this.maxFluxHuPerTick = clamped;
            markDirty();
        }
    }

    @Override
    public int getMaxAllowedTargetTempK() {
        return maxTargetTempK;
    }

    public void setMaxAllowedTargetTempK(int maxTargetTempK) {
        int clamped = clampTargetTemp(maxTargetTempK);
        if (this.maxTargetTempK != clamped) {
            this.maxTargetTempK = clamped;
            updateHysteresis(hysteresisK);
            markDirty();
        }
    }

    public int getHysteresisK() {
        return hysteresisK;
    }

    public int getResumeTempK() {
        return Math.max(MIN_TARGET_TEMP_K, maxTargetTempK - hysteresisK);
    }

    public void setHysteresisK(int value) {
        int previous = hysteresisK;
        updateHysteresis(value);
        if (previous != hysteresisK) markDirty();
    }

    private void updateHysteresis(int value) {
        hysteresisK = Math.max(0, Math.min(value, maxTargetTempK - MIN_TARGET_TEMP_K));
        if (hysteresisK == 0) {
            tempLatched = false;
            latchedTargets = null;
            if (status == ThermalStatus.HYSTERESIS_HOLD) status = ThermalStatus.IDLE;
        }
    }

    @Override
    public boolean allowsHeatTarget(IHeatable target, boolean receiverFace, long worldTick, boolean simulate,
                                    double minStepHu) {
        if (hysteresisK == 0) return true;
        boolean latched = receiverFace ? tempLatched : latchedTargets != null && latchedTargets.containsKey(target);
        SensibleHeatLedger ledger = target instanceof IThermalEndpoint endpoint ?
                endpoint.getSensibleHeatLedger() : null;
        boolean atStop;
        boolean cooled;
        if (ledger == null) {
            int temperature = target.getTemperature();
            atStop = temperature >= maxTargetTempK;
            cooled = temperature <= getResumeTempK();
        } else {
            double rawCeiling = SensibleHeatLedger.maximumHu(ledger.spec(), maxTargetTempK);
            long capacity = target.getHeatCapacity();
            double stopHu = capacity > 0 ? Math.min(capacity, rawCeiling) : rawCeiling;
            double correction = ledger.spec().hasPhaseChange ? ledger.compensationHu() : 0.0;
            double room = stopHu - ledger.storedHu();
            atStop = maxTargetTempK <= ledger.spec().maxTemperature &&
                    (room <= correction || (minStepHu > 0 && room - (minStepHu - 1e-9) < correction));
            double resumeHu = SensibleHeatLedger.minimumHu(ledger.spec(), getResumeTempK());
            cooled = ledger.storedHu() - resumeHu <= -correction;
        }
        boolean blocked = atStop || (latched && !cooled);
        if (simulate) return !blocked;
        if (blocked != latched) {
            if (receiverFace) {
                tempLatched = blocked;
                markDirty();
            } else if (blocked) {
                // Guava weak keys compare by identity and release disconnected receivers.
                if (latchedTargets == null) latchedTargets = new MapMaker().concurrencyLevel(1).weakKeys().makeMap();
                latchedTargets.put(target, Boolean.TRUE);
            } else {
                latchedTargets.remove(target);
            }
        }
        boolean branchFlow = !receiverFace && feedbackTick == worldTick &&
                (status == ThermalStatus.PASSING || status == ThermalStatus.FLUX_CAPPED);
        if (blocked && !branchFlow) {
            recordThermalFeedback(worldTick, atStop ? ThermalStatus.TEMP_CEILING : ThermalStatus.HYSTERESIS_HOLD);
        }
        return !blocked;
    }

    public RedstoneMode getRedstoneMode() {
        return redstoneMode;
    }

    public void setRedstoneMode(@NotNull RedstoneMode mode) {
        if (redstoneMode == mode) return;
        boolean connected = canConnectRedstone();
        redstoneMode = mode;
        World world = getWorld();
        if (world == null || TaskScheduler.isPreviewWorld(world.getClass())) return;
        boolean changed = connected != canConnectRedstone();
        if (world.isRemote) {
            if (changed) scheduleRenderUpdate();
            return;
        }
        markDirty();
        writeCustomData(GregtechDataCodes.UPDATE_COVER_MODE, buf -> buf.writeByte(mode.ordinal()));
        if (!changed) return;
        BlockPos pos = getPos();
        if (pos == null || !world.isBlockLoaded(pos)) return;
        IBlockState state = world.getBlockState(pos);
        if (world.isAreaLoaded(pos, 1, true)) {
            world.notifyNeighborsOfStateChange(pos, state.getBlock(), false);
            return;
        }
        // Vanilla notifies all six neighbors, including those in unloaded chunks.
        EnumSet<EnumFacing> loaded = EnumSet.noneOf(EnumFacing.class);
        for (EnumFacing side : EnumFacing.VALUES) {
            if (world.isBlockLoaded(pos.offset(side))) loaded.add(side);
        }
        if (ForgeEventFactory.onNeighborNotify(world, pos, state, loaded, false).isCanceled()) return;
        for (EnumFacing side : loaded) world.neighborChanged(pos.offset(side), state.getBlock(), pos);
    }

    @Override
    public boolean canConnectRedstone() {
        return redstoneMode != RedstoneMode.IGNORE;
    }

    private boolean isRedstoneConditionMet() {
        if (redstoneMode == RedstoneMode.IGNORE) return true;
        World world = getWorld();
        BlockPos pos = getPos();
        int signal = 0;
        if (world != null && !world.isRemote && pos != null && !TaskScheduler.isPreviewWorld(world.getClass())) {
            // The host's input cache is populated one tick after loading or replacing a pipe.
            boolean unknownNeighbor = false;
            for (EnumFacing face : EnumFacing.VALUES) {
                if (!world.isAreaLoaded(pos.offset(face), 1, true)) {
                    unknownNeighbor = true;
                    continue;
                }
                signal = Math.max(signal, GTUtility.getRedstonePower(world, pos, face));
                if (signal > 0) break;
            }
            if (signal == 0 && unknownNeighbor) return false;
        } else {
            for (EnumFacing face : EnumFacing.VALUES) {
                signal = Math.max(signal, getCoverableView().getInputRedstoneSignal(face, true));
            }
        }
        return redstoneMode == RedstoneMode.HIGH ? signal > 0 : signal == 0;
    }

    @Override
    public boolean isPassAllowed() {
        return isWorkingAllowed && isRedstoneConditionMet();
    }

    public long getRemainingQuota(long worldTick) {
        return isPassAllowed() ? unusedQuota(worldTick) : 0L;
    }

    private long unusedQuota(long worldTick) {
        long used = worldTick == quotaTick ? usedHuThisTick : 0L;
        return Math.max(0L, maxFluxHuPerTick - used);
    }

    private boolean hasRecentFeedback(long worldTick) {
        return feedbackTick != Long.MIN_VALUE && (worldTick == feedbackTick || worldTick == feedbackTick + 1);
    }

    public double getLastPassedHu(long worldTick) {
        return hasRecentFeedback(worldTick) ? passedHu : 0;
    }

    public ThermalStatus getThermalStatus(long worldTick) {
        if (!isWorkingAllowed) return ThermalStatus.MANUAL_OFF;
        if (!isRedstoneConditionMet()) return ThermalStatus.REDSTONE_OFF;
        return hasRecentFeedback(worldTick) ? status : ThermalStatus.IDLE;
    }

    @Override
    public void recordThermalFeedback(long worldTick, ThermalStatus status) {
        if (feedbackTick != worldTick) {
            feedbackTick = worldTick;
            passedHu = 0;
        } else if (this.status == ThermalStatus.SOURCE_OVERHEAT &&
                (status == ThermalStatus.TEMP_CEILING || status == ThermalStatus.HYSTERESIS_HOLD)) {
            return;
        }
        this.status = status;
    }

    @Override
    public long filterHeatOffer(long offeredHu, int sourceTempK, long worldTick, boolean simulate) {
        if (offeredHu <= 0 || sourceTempK < MIN_TARGET_TEMP_K || !isPassAllowed()) return 0;
        long allowed = Math.min(offeredHu, unusedQuota(worldTick));
        if (!simulate) recordFlow(allowed, allowed, worldTick);
        return allowed;
    }

    @Override
    public void commitHeatOffer(long chargeHu, double passedHu, int sourceTempK, long worldTick) {
        if (!isPassAllowed() || chargeHu > unusedQuota(worldTick)) {
            throw new IllegalStateException("Regulator violated simulated quota");
        }
        recordFlow(chargeHu, passedHu, worldTick);
    }

    private void recordFlow(long chargeHu, double flow, long worldTick) {
        if (worldTick != quotaTick) {
            quotaTick = worldTick;
            usedHuThisTick = 0L;
        }
        usedHuThisTick += chargeHu;
        recordPassedHu(worldTick, getPassedHuThisTick(worldTick) + flow);
    }

    @Override
    public double getPassedHuThisTick(long worldTick) {
        return feedbackTick == worldTick ? passedHu : 0;
    }

    @Override
    public void recordPassedHu(long worldTick, double totalHu) {
        recordThermalFeedback(worldTick, unusedQuota(worldTick) == 0 ?
                ThermalStatus.FLUX_CAPPED : ThermalStatus.PASSING);
        passedHu = totalHu;
    }

    @Override
    public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) {
        return coverable.getCapability(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, side) != null;
    }

    @Override
    public boolean canPipePassThrough() {
        return true;
    }

    @Override
    public boolean shouldAutoConnectToPipes() {
        return true;
    }

    @Override
    public boolean canInteractWithOutputSide() {
        return true;
    }

    @Override
    public boolean isWorkingEnabled() {
        return isWorkingAllowed;
    }

    @Override
    public void setWorkingEnabled(boolean isActivationAllowed) {
        if (this.isWorkingAllowed != isActivationAllowed) {
            this.isWorkingAllowed = isActivationAllowed;
            // Setpoint and enablement changes intentionally never call notifyPipeEndpointChanged():
            // topology stays invariant and filtering happens dynamically inside HeatNetHandler / HeatContainerHandler.
            markDirty();
        }
    }

    @Override
    public <T> @Nullable T getCapability(@NotNull Capability<T> capability, @Nullable T defaultValue) {
        if (capability == GregtechTileCapabilities.CAPABILITY_CONTROLLABLE) {
            return GregtechTileCapabilities.CAPABILITY_CONTROLLABLE.cast(this);
        }
        return defaultValue;
    }

    @Override
    public @NotNull EnumActionResult onScrewdriverClick(@NotNull EntityPlayer playerIn, @NotNull EnumHand hand,
                                                        @NotNull CuboidRayTraceResult hitResult) {
        if (!playerIn.world.isRemote && playerIn instanceof EntityPlayerMP playerMP) {
            openUI(playerMP);
        }
        return EnumActionResult.SUCCESS;
    }

    @Override
    public @NotNull EnumActionResult onSoftMalletClick(@NotNull EntityPlayer playerIn, @NotNull EnumHand hand,
                                                       @NotNull CuboidRayTraceResult hitResult) {
        setWorkingEnabled(!isWorkingAllowed);
        if (!playerIn.world.isRemote) {
            playerIn.sendMessage(new TextComponentTranslation(isWorkingEnabled() ?
                    "cover.heat.regulator.message.enabled" : "cover.heat.regulator.message.disabled"));
        }
        return EnumActionResult.SUCCESS;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void renderCover(@NotNull CCRenderState renderState, @NotNull Matrix4 translation,
                            @NotNull IVertexOperation[] pipeline, @NotNull Cuboid6 plateBox,
                            @NotNull BlockRenderLayer layer) {
        Textures.SHUTTER.renderSided(getAttachedSide(), plateBox, renderState, pipeline, translation);
        Textures.HEAT_IN.renderSided(getAttachedSide(), plateBox, renderState, pipeline, translation);
    }

    @Override
    public ModularPanel buildUI(SidedPosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        BooleanSyncValue enabledSync = new BooleanSyncValue(this::isWorkingEnabled, this::setWorkingEnabled);
        LongSyncValue fluxSync = new LongSyncValue(this::getMaxFluxHuPerTick, this::setMaxFluxHuPerTick);
        IntSyncValue tempSync = new IntSyncValue(this::getMaxAllowedTargetTempK, this::setMaxAllowedTargetTempK);
        IntSyncValue hysteresisSync = new IntSyncValue(this::getHysteresisK, this::setHysteresisK);
        RedstoneMode[] modes = RedstoneMode.MODES;
        ThermalStatus[] states = ThermalStatus.values();
        IntSyncValue modeSync = new IntSyncValue(() -> getRedstoneMode().ordinal(), mode -> {
            if (mode >= 0 && mode < modes.length) setRedstoneMode(modes[mode]);
        });
        IntSyncValue statusSync = new IntSyncValue(() -> getThermalStatus(getWorld().getTotalWorldTime()).ordinal());
        DoubleSyncValue passedSync = new DoubleSyncValue(() -> getLastPassedHu(getWorld().getTotalWorldTime()));
        LongSyncValue quotaSync = new LongSyncValue(() -> getRemainingQuota(getWorld().getTotalWorldTime()));
        guiSyncManager.syncValue("heat_reg_enabled", enabledSync);
        guiSyncManager.syncValue("heat_reg_flux", fluxSync);
        guiSyncManager.syncValue("heat_reg_temp", tempSync);
        guiSyncManager.syncValue("heat_reg_redstone", modeSync);
        guiSyncManager.syncValue("heat_reg_status", statusSync);
        guiSyncManager.syncValue("heat_reg_passed", passedSync);
        guiSyncManager.syncValue("heat_reg_quota", quotaSync);
        guiSyncManager.syncValue("heat_reg_hysteresis", hysteresisSync);

        return GTGuis.createPanel(this, 224, 232)
                .padding(7)
                .child(CoverWithUI.createTitleRow(getPickItem()))
                .child(Flow.column()
                        .widthRel(1.0f)
                        .posRel(Alignment.TopLeft)
                        .top(24)
                        .coverChildrenHeight()
                        .child(Flow.row()
                                .widthRel(1.0f)
                                .height(18)
                                .marginBottom(4)
                                .child(new ToggleButton()
                                        .size(64, 18).marginRight(3)
                                        .value(enabledSync)
                                        .overlay(createEnabledKey("cover.generic", enabledSync::getBoolValue)
                                                .color(Color.WHITE.main)
                                                .shadow(false)))
                                .child(new ButtonWidget<>()
                                        .expanded().height(18)
                                        .background(GTGuiTextures.MC_BUTTON)
                                        .onMousePressed(btn -> {
                                            modeSync.setIntValue((modeSync.getIntValue() + 1) % modes.length);
                                            return true;
                                        })
                                        .overlay(IKey.lang(() -> "cover.heat.regulator.redstone." +
                                                modes[modeSync.getIntValue()].name().toLowerCase(Locale.ROOT))
                                                .color(Color.WHITE.main).shadow(false))
                                        .addTooltipLine(IKey.lang("cover.heat.regulator.redstone.tooltip"))))
                        .child(IKey.lang(() -> "cover.heat.regulator.status." +
                                states[statusSync.getIntValue()].name().toLowerCase(Locale.ROOT))
                                .color(() -> statusColor(states[statusSync.getIntValue()]))
                                .alignment(Alignment.CenterLeft)
                                .asWidget().widthRel(1.0f).height(11))
                        .child(IKey.lang("cover.heat.regulator.flow", () -> new Object[] {
                                formatHeatFlow(passedSync.getDoubleValue()),
                                TextFormattingUtil.formatLongToCompactString(fluxSync.getLongValue()),
                                TextFormattingUtil.formatLongToCompactString(quotaSync.getLongValue()) })
                                .color(UI_TITLE_COLOR).scale(0.75f).alignment(Alignment.CenterLeft)
                                .asWidget().widthRel(1.0f).height(11).marginBottom(2)
                                .addTooltipLine(IKey.lang("cover.heat.regulator.flow.tooltip", () -> new Object[] {
                                        TextFormattingUtil.formatNumbers(passedSync.getDoubleValue()),
                                        TextFormattingUtil.formatNumbers(fluxSync.getLongValue()),
                                        TextFormattingUtil.formatNumbers(quotaSync.getLongValue()) })))
                        .child(IKey.lang("cover.heat.regulator.flux_limit")
                                .color(UI_TITLE_COLOR)
                                .asWidget()
                                .addTooltipLine(IKey.lang("cover.heat.regulator.flux_limit.tooltip"))
                                .height(11)
                                .marginBottom(1))
                        .child(createSettingsRow()
                                .child(new ButtonWidget<>()
                                        .left(0).width(18)
                                        .onMousePressed(btn -> {
                                            long step = getIncrementValue(MouseData.create(btn));
                                            fluxSync.setLongValue(clampFluxLimit(fluxSync.getLongValue() - step));
                                            return true;
                                        })
                                        .onUpdateListener(w -> w.overlay(createAdjustOverlay(false))))
                                .child(new GTTextFieldWidget()
                                        .left(18).right(18)
                                        .setMaxLength(14)
                                        .setPostFix(" HU/t")
                                        .setTextColor(Color.WHITE.darker(1))
                                        .setNumbersLong(MIN_FLUX_HU_PER_TICK, MAX_FLUX_HU_PER_TICK)
                                        .value(fluxSync)
                                        .addTooltipLine(IKey.lang("cover.heat.regulator.flux_limit.tooltip"))
                                        .background(GTGuiTextures.DISPLAY))
                                .child(new ButtonWidget<>()
                                        .right(0).width(18)
                                        .onMousePressed(btn -> {
                                            long step = getIncrementValue(MouseData.create(btn));
                                            fluxSync.setLongValue(clampFluxLimit(fluxSync.getLongValue() + step));
                                            return true;
                                        })
                                        .onUpdateListener(w -> w.overlay(createAdjustOverlay(true)))))
                        .child(Flow.row().widthRel(1.0f).height(11).marginTop(2).marginBottom(1)
                                .child(IKey.lang("cover.heat.regulator.temp_limit")
                                        .color(UI_TITLE_COLOR).scale(0.75f).alignment(Alignment.CenterLeft)
                                        .asWidget().expanded().height(11).marginRight(4)
                                        .addTooltipLine(IKey.lang("cover.heat.regulator.temp_limit.tooltip")))
                                .child(IKey.lang("cover.heat.regulator.hysteresis")
                                        .color(UI_TITLE_COLOR).scale(0.75f).alignment(Alignment.CenterLeft)
                                        .asWidget().expanded().height(11)
                                        .addTooltipLine(IKey.lang("cover.heat.regulator.hysteresis.tooltip"))))
                        .child(Flow.row().widthRel(1.0f).height(18)
                                .child(temperatureField(tempSync, MIN_TARGET_TEMP_K, () -> MAX_TARGET_TEMP_K,
                                        "cover.heat.regulator.temp_limit.tooltip").marginRight(4))
                                .child(temperatureField(hysteresisSync, 0,
                                        () -> tempSync.getIntValue() - MIN_TARGET_TEMP_K,
                                        "cover.heat.regulator.hysteresis.tooltip")))
                        .child(IKey.lang("cover.heat.regulator.resume", () -> new Object[] {
                                Math.max(MIN_TARGET_TEMP_K, tempSync.getIntValue() - hysteresisSync.getIntValue()) })
                                .color(UI_TITLE_COLOR).alignment(Alignment.Center)
                                .asWidget().widthRel(1.0f).height(11)))
                .child(SlotGroupWidget.playerInventory(false).bottom(7).left(31));
    }

    private ParentWidget<?> temperatureField(IntSyncValue value, int min, IntSupplier max, String tooltip) {
        return new ParentWidget<>().expanded().height(16)
                .child(new ButtonWidget<>()
                        .left(0).width(18)
                        .onMousePressed(btn -> {
                            int step = getIncrementValue(MouseData.create(btn));
                            value.setIntValue(Math.max(min, value.getIntValue() - step));
                            return true;
                        })
                        .onUpdateListener(w -> w.overlay(createAdjustOverlay(false))))
                .child(new GTTextFieldWidget()
                        .left(18).right(18)
                        .setMaxLength(10)
                        .setPostFix(" K")
                        .setTextColor(Color.WHITE.darker(1))
                        .setNumbers(() -> min, max)
                        .value(value)
                        .addTooltipLine(IKey.lang(tooltip))
                        .background(GTGuiTextures.DISPLAY))
                .child(new ButtonWidget<>()
                        .right(0).width(18)
                        .onMousePressed(btn -> {
                            int step = getIncrementValue(MouseData.create(btn));
                            value.setIntValue(Math.min(max.getAsInt(), value.getIntValue() + step));
                            return true;
                        })
                        .onUpdateListener(w -> w.overlay(createAdjustOverlay(true))));
    }

    private static String formatHeatFlow(double flow) {
        return flow < 1000 ? TextFormattingUtil.formatNumbers(flow) :
                TextFormattingUtil.formatLongToCompactString((long) flow);
    }

    private static int statusColor(ThermalStatus status) {
        switch (status) {
            case PASSING:
                return 0xFF12602D;
            case TEMP_CEILING:
            case HYSTERESIS_HOLD:
            case FLUX_CAPPED:
                return 0xFF854200;
            case MANUAL_OFF:
            case REDSTONE_OFF:
            case SOURCE_OVERHEAT:
                return 0xFF971D19;
            default:
                return UI_TEXT_COLOR;
        }
    }

    @Override
    public void readCustomData(int discriminator, @NotNull PacketBuffer buf) {
        super.readCustomData(discriminator, buf);
        if (discriminator == GregtechDataCodes.UPDATE_COVER_MODE) {
            boolean connected = canConnectRedstone();
            redstoneMode = RedstoneMode.fromId(buf.readUnsignedByte());
            if (connected != canConnectRedstone()) scheduleRenderUpdate();
        }
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        super.writeInitialSyncData(packetBuffer);
        packetBuffer.writeBoolean(this.isWorkingAllowed);
        packetBuffer.writeVarLong(this.maxFluxHuPerTick);
        packetBuffer.writeVarInt(this.maxTargetTempK);
        packetBuffer.writeByte(redstoneMode.ordinal());
    }

    @Override
    public void readInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        super.readInitialSyncData(packetBuffer);
        this.isWorkingAllowed = packetBuffer.readBoolean();
        this.maxFluxHuPerTick = clampFluxLimit(packetBuffer.readVarLong());
        this.maxTargetTempK = clampTargetTemp(packetBuffer.readVarInt());
        updateHysteresis(hysteresisK);
        redstoneMode = RedstoneMode.fromId(packetBuffer.readUnsignedByte());
    }

    @Override
    public void writeToNBT(@NotNull NBTTagCompound tagCompound) {
        super.writeToNBT(tagCompound);
        tagCompound.setBoolean("WorkingAllowed", this.isWorkingAllowed);
        tagCompound.setLong("MaxFluxHu", this.maxFluxHuPerTick);
        tagCompound.setInteger("MaxTargetTempK", this.maxTargetTempK);
        tagCompound.setInteger("HysteresisK", hysteresisK);
        tagCompound.setBoolean("TempLatched", tempLatched);
        tagCompound.setInteger("RedstoneMode", redstoneMode.ordinal());
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound tagCompound) {
        super.readFromNBT(tagCompound);
        this.isWorkingAllowed = !tagCompound.hasKey("WorkingAllowed") || tagCompound.getBoolean("WorkingAllowed");
        this.maxFluxHuPerTick = tagCompound.hasKey("MaxFluxHu") ?
                clampFluxLimit(tagCompound.getLong("MaxFluxHu")) : DEFAULT_FLUX_HU_PER_TICK;
        this.maxTargetTempK = tagCompound.hasKey("MaxTargetTempK") ?
                clampTargetTemp(tagCompound.getInteger("MaxTargetTempK")) : DEFAULT_TARGET_TEMP_K;
        updateHysteresis(tagCompound.getInteger("HysteresisK"));
        tempLatched = hysteresisK > 0 && tagCompound.getBoolean("TempLatched");
        latchedTargets = null;
        redstoneMode = RedstoneMode.fromId(tagCompound.getInteger("RedstoneMode"));
    }
}
