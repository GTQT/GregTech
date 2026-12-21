package gregtech.common.covers;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.CoverBase;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverWithUI;
import gregtech.api.cover.CoverableView;
import gregtech.api.heat.IHeatRegulatorCover;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.mui.widget.GTTextFieldWidget;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.capabilities.Capability;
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
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Flow;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class CoverHeatRegulator extends CoverBase implements CoverWithUI, IControllable, IHeatRegulatorCover {

    public static final long MIN_FLUX_HU_PER_TICK = 0L;
    public static final long MAX_FLUX_HU_PER_TICK = 1_000_000_000L;
    public static final long DEFAULT_FLUX_HU_PER_TICK = 400L;

    public static final int MIN_TARGET_TEMP_K = 293;
    public static final int MAX_TARGET_TEMP_K = 100_000;
    public static final int DEFAULT_TARGET_TEMP_K = 2200;

    private boolean isWorkingAllowed = true;
    private long maxFluxHuPerTick = DEFAULT_FLUX_HU_PER_TICK;
    private int maxTargetTempK = DEFAULT_TARGET_TEMP_K;

    private long quotaTick = Long.MIN_VALUE;
    private long usedHuThisTick = 0L;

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
            markDirty();
        }
    }

    public long getRemainingQuota(long worldTick) {
        if (!isWorkingAllowed) return 0L;
        long used = (worldTick == quotaTick) ? usedHuThisTick : 0L;
        return Math.max(0L, maxFluxHuPerTick - used);
    }

    @Override
    public long filterHeatOffer(long offeredHu, int sourceTempK, long worldTick, boolean simulate) {
        if (!isWorkingAllowed || offeredHu <= 0L || sourceTempK < MIN_TARGET_TEMP_K) {
            return 0L;
        }
        long used = (worldTick == quotaTick) ? usedHuThisTick : 0L;
        long remaining = Math.max(0L, maxFluxHuPerTick - used);
        long allowed = Math.min(offeredHu, remaining);
        if (allowed <= 0L) {
            return 0L;
        }
        if (!simulate) {
            if (worldTick != quotaTick) {
                quotaTick = worldTick;
                usedHuThisTick = 0L;
            }
            usedHuThisTick += allowed;
        }
        return allowed;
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
        guiSyncManager.syncValue("heat_reg_enabled", enabledSync);
        guiSyncManager.syncValue("heat_reg_flux", fluxSync);
        guiSyncManager.syncValue("heat_reg_temp", tempSync);

        return GTGuis.createPanel(this, 176, 192)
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
                                        .size(64, 18)
                                        .value(enabledSync)
                                        .overlay(createEnabledKey("cover.generic", this::isWorkingEnabled)
                                                .color(Color.WHITE.main)
                                                .shadow(false)))
                                .child(IKey.lang("cover.heat.regulator.status")
                                        .asWidget()
                                        .expanded()
                                        .height(18)
                                        .alignment(Alignment.CenterRight)
                                        .color(UI_TITLE_COLOR)))
                        .child(IKey.lang("cover.heat.regulator.flux_limit")
                                .color(UI_TITLE_COLOR)
                                .asWidget()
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
                                        .background(GTGuiTextures.DISPLAY))
                                .child(new ButtonWidget<>()
                                        .right(0).width(18)
                                        .onMousePressed(btn -> {
                                            long step = getIncrementValue(MouseData.create(btn));
                                            fluxSync.setLongValue(clampFluxLimit(fluxSync.getLongValue() + step));
                                            return true;
                                        })
                                        .onUpdateListener(w -> w.overlay(createAdjustOverlay(true)))))
                        .child(IKey.lang("cover.heat.regulator.temp_limit")
                                .color(UI_TITLE_COLOR)
                                .asWidget()
                                .height(11)
                                .marginTop(2)
                                .marginBottom(1))
                        .child(createSettingsRow()
                                .child(new ButtonWidget<>()
                                        .left(0).width(18)
                                        .onMousePressed(btn -> {
                                            int step = getIncrementValue(MouseData.create(btn));
                                            tempSync.setIntValue(clampTargetTemp(tempSync.getIntValue() - step));
                                            return true;
                                        })
                                        .onUpdateListener(w -> w.overlay(createAdjustOverlay(false))))
                                .child(new GTTextFieldWidget()
                                        .left(18).right(18)
                                        .setMaxLength(10)
                                        .setPostFix(" K")
                                        .setTextColor(Color.WHITE.darker(1))
                                        .setNumbers(MIN_TARGET_TEMP_K, MAX_TARGET_TEMP_K)
                                        .value(tempSync)
                                        .background(GTGuiTextures.DISPLAY))
                                .child(new ButtonWidget<>()
                                        .right(0).width(18)
                                        .onMousePressed(btn -> {
                                            int step = getIncrementValue(MouseData.create(btn));
                                            tempSync.setIntValue(clampTargetTemp(tempSync.getIntValue() + step));
                                            return true;
                                        })
                                        .onUpdateListener(w -> w.overlay(createAdjustOverlay(true))))))
                .child(SlotGroupWidget.playerInventory(false).bottom(7).left(7));
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        super.writeInitialSyncData(packetBuffer);
        packetBuffer.writeBoolean(this.isWorkingAllowed);
        packetBuffer.writeVarLong(this.maxFluxHuPerTick);
        packetBuffer.writeVarInt(this.maxTargetTempK);
    }

    @Override
    public void readInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        super.readInitialSyncData(packetBuffer);
        this.isWorkingAllowed = packetBuffer.readBoolean();
        this.maxFluxHuPerTick = clampFluxLimit(packetBuffer.readVarLong());
        this.maxTargetTempK = clampTargetTemp(packetBuffer.readVarInt());
    }

    @Override
    public void writeToNBT(@NotNull NBTTagCompound tagCompound) {
        super.writeToNBT(tagCompound);
        tagCompound.setBoolean("WorkingAllowed", this.isWorkingAllowed);
        tagCompound.setLong("MaxFluxHu", this.maxFluxHuPerTick);
        tagCompound.setInteger("MaxTargetTempK", this.maxTargetTempK);
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound tagCompound) {
        super.readFromNBT(tagCompound);
        this.isWorkingAllowed = !tagCompound.hasKey("WorkingAllowed") || tagCompound.getBoolean("WorkingAllowed");
        this.maxFluxHuPerTick = tagCompound.hasKey("MaxFluxHu") ?
                clampFluxLimit(tagCompound.getLong("MaxFluxHu")) : DEFAULT_FLUX_HU_PER_TICK;
        this.maxTargetTempK = tagCompound.hasKey("MaxTargetTempK") ?
                clampTargetTemp(tagCompound.getInteger("MaxTargetTempK")) : DEFAULT_TARGET_TEMP_K;
    }
}
