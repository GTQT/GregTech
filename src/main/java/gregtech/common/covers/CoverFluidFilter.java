package gregtech.common.covers;

import gregtech.api.capability.impl.FluidHandlerDelegate;
import gregtech.api.cover.CoverBase;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverWithUI;
import gregtech.api.cover.CoverableView;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.cube.SimpleOverlayRenderer;
import gregtech.common.covers.filter.BaseFilter;
import gregtech.common.covers.filter.BaseFilterContainer;
import gregtech.common.covers.filter.FluidFilterContainer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.drawable.Rectangle;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.EnumSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Flow;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

public class CoverFluidFilter extends CoverBase implements CoverWithUI {

    protected final String titleLocale;
    protected final SimpleOverlayRenderer texture;
    protected final FluidFilterContainer fluidFilterContainer;
    protected FluidFilterMode filterMode;
    protected boolean allowFlow = false;
    protected FluidHandlerDelegate fluidHandler;

    public CoverFluidFilter(@NotNull CoverDefinition definition, @NotNull CoverableView coverableView,
                            @NotNull EnumFacing attachedSide, String titleLocale, SimpleOverlayRenderer texture) {
        super(definition, coverableView, attachedSide);
        this.fluidFilterContainer = new FluidFilterContainer(this);
        this.filterMode = FluidFilterMode.FILTER_FILL;
        this.titleLocale = titleLocale;
        this.texture = texture;
    }

    public void setFilterMode(FluidFilterMode filterMode) {
        if (this.filterMode == filterMode) return;
        this.filterMode = filterMode;
        notifyPipeEndpointChanged();
        markDirty();
    }

    @Override
    public void onAttachment(@NotNull CoverableView coverableView, @NotNull EnumFacing side,
                             @Nullable EntityPlayer player, @NotNull ItemStack itemStack) {
        super.onAttachment(coverableView, side, player, itemStack);
        var dropStack = GTUtility.copy(1, itemStack);
        this.fluidFilterContainer.setFilterStack(dropStack);
    }

    @Override
    public @NotNull ItemStack getPickItem() {
        return this.fluidFilterContainer.getFilterStack().copy();
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        packetBuffer.writeByte(this.filterMode.ordinal());
        packetBuffer.writeBoolean(this.allowFlow);
        packetBuffer.writeBoolean(this.fluidFilterContainer.hasFilter());
        if (this.fluidFilterContainer.hasFilter()) {
            packetBuffer.writeItemStack(this.fluidFilterContainer.getFilterStack());
        }
    }

    @Override
    public void readInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        this.filterMode = FluidFilterMode.VALUES[packetBuffer.readByte()];
        this.allowFlow = packetBuffer.readBoolean();
        if (!packetBuffer.readBoolean()) return;
        try {
            this.fluidFilterContainer.setFilterStack(packetBuffer.readItemStack());
        } catch (IOException e) {
            GTLog.logger.error("Failed to read filter for CoverFluidFilter at {}", getPos(), e);
        }
    }

    public FluidFilterMode getFilterMode() {
        return filterMode;
    }

    public @NotNull BaseFilter getFilter() {
        var filter = getFilterContainer().getFilter();
        if (filter == null) return BaseFilter.ERROR_FILTER;

        return filter;
    }

    public @NotNull BaseFilterContainer getFilterContainer() {
        return this.fluidFilterContainer;
    }

    @Override
    public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) {
        return coverable.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side) != null;
    }

    @Override
    public boolean canPipePassThrough() {
        return true;
    }

    public @NotNull EnumActionResult onScrewdriverClick(@NotNull EntityPlayer playerIn, @NotNull EnumHand hand,
                                                        @NotNull CuboidRayTraceResult hitResult) {
        if (!playerIn.world.isRemote) {
            this.openUI((EntityPlayerMP) playerIn);
        }
        return EnumActionResult.SUCCESS;
    }

    @Override
    public ModularPanel buildUI(SidedPosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        return getFilter().createPanel(guiSyncManager)
                .size(176, 212).padding(7)
                .child(buildContent(guiSyncManager))
                .child(SlotGroupWidget.playerInventory(false).bottom(7).left(7));
    }

    /**
     * 面板内容：主界面与侧边浮动子面板共用，两者的控件与同步值完全一致。
     */
    private @NotNull IWidget buildContent(@NotNull PanelSyncManager guiSyncManager) {
        var filteringMode = new EnumSyncValue<>(FluidFilterMode.class, this::getFilterMode, this::setFilterMode);

        guiSyncManager.syncValue("filtering_mode", filteringMode);
        this.fluidFilterContainer.setMaxTransferSize(1);

        return Flow.column()
                .child(CoverWithUI.createTitleRow(getFilterContainer().getFilterStack()))
                .child(Flow.column().widthRel(1f).posRel(Alignment.TopLeft).top(22).coverChildrenHeight()
                        .child(new EnumRowBuilder<>(FluidFilterMode.class)
                                .value(filteringMode)
                                .lang("cover.filter.mode.title")
                                .overlay(16, GTGuiTextures.FILTER_MODE_OVERLAY)
                                .build())
                        .child(Flow.row()
                                .marginBottom(2)
                                .widthRel(1f)
                                .coverChildrenHeight()
                                .setEnabledIf(b -> getFilterMode() != FluidFilterMode.FILTER_BOTH)
                                .child(new ToggleButton()
                                        .overlay(createEnabledKey("cover.generic", () -> this.allowFlow)
                                                .color(Color.WHITE.main)
                                                .shadow(false))
                                        .tooltip(tooltip -> tooltip
                                                .addLine(IKey.lang("cover.filter.allow_flow.tooltip")))
                                        .size(72, 18)
                                        .value(new BooleanSyncValue(() -> allowFlow, b -> {
                                            allowFlow = b;
                                            markDirty();
                                        })))
                                .child(IKey.lang("cover.filter.allow_flow.label")
                                        .asWidget()
                                        .height(18)
                                        .leftRel(1f).anchorLeft(1f)))
                        .child(new Rectangle().color(UI_TEXT_COLOR).asWidget()
                                .height(1).widthRel(0.95f).margin(0, 4))
                        .child(getFilter().createWidgets(guiSyncManager)));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void renderCover(@NotNull CCRenderState renderState, @NotNull Matrix4 translation,
                            IVertexOperation[] pipeline, @NotNull Cuboid6 plateBox, @NotNull BlockRenderLayer layer) {
        this.texture.renderSided(getAttachedSide(), plateBox, renderState, pipeline, translation);
    }

    @Override
    public <T> T getCapability(@NotNull Capability<T> capability, @Nullable T defaultValue) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            if (defaultValue instanceof IFluidHandler delegate) {
                if (fluidHandler == null || fluidHandler.delegate != delegate) {
                    this.fluidHandler = new FluidHandlerFiltered(delegate);
                }
                return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(fluidHandler);
            }
            return null;
        }
        return defaultValue;
    }

    @Override
    public void writeToNBT(@NotNull NBTTagCompound tagCompound) {
        super.writeToNBT(tagCompound);
        tagCompound.setInteger("FilterMode", this.filterMode.ordinal());
        tagCompound.setTag("Filter", this.fluidFilterContainer.serializeNBT());
        tagCompound.setBoolean("allowFlow", this.allowFlow);
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound tagCompound) {
        super.readFromNBT(tagCompound);
        FluidFilterMode previous = filterMode;
        this.filterMode = FluidFilterMode.VALUES[tagCompound.getInteger("FilterMode")];
        if (tagCompound.hasKey("IsBlacklist")) {
            this.fluidFilterContainer.setFilterStack(getDefinition().getDropItemStack());
            this.fluidFilterContainer.handleLegacyNBT(tagCompound);
            this.fluidFilterContainer.setBlacklistFilter(tagCompound.getBoolean("IsBlacklist"));
        } else {
            this.fluidFilterContainer.deserializeNBT(tagCompound.getCompoundTag("Filter"));
        }
        this.allowFlow = tagCompound.getBoolean("allowFlow");
        if (previous != filterMode) notifyPipeEndpointChanged();
    }

    private class FluidHandlerFiltered extends FluidHandlerDelegate {

        public FluidHandlerFiltered(@NotNull IFluidHandler delegate) {
            super(delegate);
        }

        public int fill(FluidStack resource, boolean doFill) {
            boolean isDrain = getFilterMode() == FluidFilterMode.FILTER_DRAIN;
            if (CoverTransferMath.allowsFilteredInsert(
                    isDrain, allowFlow, !isDrain && fluidFilterContainer.test(resource))) {
                return super.fill(resource, doFill);
            }
            return 0;
        }

        @Nullable
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            boolean isFill = getFilterMode() == FluidFilterMode.FILTER_FILL;
            if (CoverTransferMath.allowsFilteredExtract(
                    isFill, allowFlow, !isFill && fluidFilterContainer.test(resource))) {
                return super.drain(resource, doDrain);
            }
            return null;
        }

        @Nullable
        public FluidStack drain(int maxDrain, boolean doDrain) {
            var f = super.drain(maxDrain, false);
            if (f == null || f.amount <= 0) {
                return null;
            }
            return drain(f, doDrain);
        }
    }
}
