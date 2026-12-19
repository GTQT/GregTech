package gregtech.common.covers.ender;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverWithUI;
import gregtech.api.cover.CoverableView;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.util.FluidTankSwitchShim;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.entries.VirtualTank;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.covers.CoverPump;
import gregtech.common.covers.filter.FluidFilterContainer;
import gregtech.common.mui.widget.GTFluidSlot;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.value.sync.EnumSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.layout.Flow;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class CoverEnderFluidLink extends CoverAbstractEnderLink<VirtualTank>
        implements CoverWithUI, ITickable, IControllable {

    public static final int TRANSFER_RATE = 8000; // mB/t

    protected CoverPump.PumpMode pumpMode = CoverPump.PumpMode.IMPORT;
    private final FluidTankSwitchShim linkedTank;
    protected final FluidFilterContainer fluidFilter;

    public CoverEnderFluidLink(@NotNull CoverDefinition definition, @NotNull CoverableView coverableView,
                               @NotNull EnumFacing attachedSide) {
        super(definition, coverableView, attachedSide);
        this.linkedTank = new FluidTankSwitchShim(null);
        this.fluidFilter = new FluidFilterContainer(this);
    }

    @Override
    protected void onActiveEntryChanged(@Nullable VirtualTank entry) {
        if (this.linkedTank != null) {
            this.linkedTank.changeTank(entry);
        }
    }

    @Override
    protected EntryTypes<VirtualTank> getType() {
        return EntryTypes.ENDER_FLUID;
    }

    @Override
    protected String identifier() {
        return "EFLink#";
    }

    public FluidFilterContainer getFluidFilterContainer() {
        return this.fluidFilter;
    }

    @Override
    public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) {
        return coverable.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side);
    }

    @Override
    public void renderCover(@NotNull CCRenderState renderState, @NotNull Matrix4 translation,
                            IVertexOperation[] pipeline, @NotNull Cuboid6 plateBox, @NotNull BlockRenderLayer layer) {
        Textures.ENDER_FLUID_LINK.renderSided(getAttachedSide(), plateBox, renderState, pipeline, translation);
    }

    @Override
    public void onRemoval() {
        dropInventoryContents(fluidFilter);
    }

    @Override
    public void update() {
        VirtualTank entry = resolveServerEntry(false);
        if (entry != null && isWorkingEnabled() && isIoEnabled()) {
            transferFluids(entry);
        }
    }

    protected void transferFluids(VirtualTank entry) {
        IFluidHandler fluidHandler = getCoverableView().getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,
                getAttachedSide());
        if (fluidHandler == null) return;
        if (pumpMode == CoverPump.PumpMode.IMPORT) {
            GTTransferUtils.transferFluids(fluidHandler, entry, TRANSFER_RATE, fluidFilter::test);
        } else if (pumpMode == CoverPump.PumpMode.EXPORT) {
            GTTransferUtils.transferFluids(entry, fluidHandler, TRANSFER_RATE, fluidFilter::test);
        }
    }

    public void setPumpMode(CoverPump.PumpMode pumpMode) {
        this.pumpMode = pumpMode;
        markDirty();
    }

    public CoverPump.PumpMode getPumpMode() {
        return pumpMode;
    }

    @Override
    protected IWidget createInlineEntrySlot(GuiData data, PanelSyncManager syncManager, UUID viewerUuid) {
        IFluidTank slotTank = data.isClient()
                ? new FluidTank(VirtualTank.DEFAULT_CAPACITY)
                : createAccessCheckedTank(viewerUuid);
        return new GTFluidSlot()
                .size(18)
                .background(GTGuiTextures.FLUID_SLOT)
                .syncHandler(GTFluidSlot.sync(slotTank).accessibility(true, true))
                .marginRight(2);
    }

    @Override
    protected Flow createWidgets(GuiData data, PanelSyncManager syncManager) {
        getFluidFilterContainer().setMaxTransferSize(1);
        UUID uuid = data.getPlayer().getUniqueID();

        var pumpModeSync = new EnumSyncValue<>(CoverPump.PumpMode.class, this::getPumpMode, mode -> {
            if (data.isClient() || (isAttachedToHost() && canAccess(uuid))) {
                setPumpMode(mode);
            }
        });
        syncManager.syncValue("pump_mode", pumpModeSync);

        return super.createWidgets(data, syncManager)
                .child(getFluidFilterContainer().initUI(data, syncManager,
                        () -> data.isClient() || (isAttachedToHost() && canAccess(uuid))))
                .child(new EnumRowBuilder<>(CoverPump.PumpMode.class)
                        .value(pumpModeSync)
                        .overlay(GTGuiTextures.CONVEYOR_MODE_OVERLAY)
                        .lang("cover.pump.mode")
                        .build());
    }

    @Override
    public void writeToNBT(@NotNull NBTTagCompound tagCompound) {
        super.writeToNBT(tagCompound);
        tagCompound.setInteger("PumpMode", pumpMode.ordinal());
        tagCompound.setTag("Filter", fluidFilter.serializeNBT());
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound tagCompound) {
        super.readFromNBT(tagCompound);
        CoverPump.PumpMode[] values = CoverPump.PumpMode.VALUES;
        int ordinal = tagCompound.getInteger("PumpMode");
        this.pumpMode = (ordinal >= 0 && ordinal < values.length) ? values[ordinal] : CoverPump.PumpMode.IMPORT;
        this.fluidFilter.deserializeNBT(tagCompound.getCompoundTag("Filter"));
    }

    @Override
    public <T> T getCapability(@NotNull Capability<T> capability, T defaultValue) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            resolveServerEntry(false);
            return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.linkedTank);
        }
        if (capability == GregtechTileCapabilities.CAPABILITY_CONTROLLABLE) {
            return GregtechTileCapabilities.CAPABILITY_CONTROLLABLE.cast(this);
        }
        return defaultValue;
    }

    IFluidTank createAccessCheckedTank(UUID viewerUuid) {
        return new AccessCheckedFluidTank(viewerUuid);
    }

    private final class AccessCheckedFluidTank implements IFluidTank {

        private final UUID viewerUuid;

        private AccessCheckedFluidTank(UUID viewerUuid) {
            this.viewerUuid = viewerUuid;
        }

        private boolean allowed() {
            if (!isAttachedToHost() || !canAccess(viewerUuid)) return false;
            return resolveServerEntry(false) != null;
        }

        @Override
        public @Nullable FluidStack getFluid() {
            return allowed() ? linkedTank.getFluid() : null;
        }

        @Override
        public int getFluidAmount() {
            return allowed() ? linkedTank.getFluidAmount() : 0;
        }

        @Override
        public int getCapacity() {
            return allowed() ? linkedTank.getCapacity() : 0;
        }

        @Override
        public FluidTankInfo getInfo() {
            return allowed() ? linkedTank.getInfo() : new FluidTankInfo(null, 0);
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return allowed() ? linkedTank.fill(resource, doFill) : 0;
        }

        @Override
        public @Nullable FluidStack drain(int maxDrain, boolean doDrain) {
            return allowed() ? linkedTank.drain(maxDrain, doDrain) : null;
        }
    }
}
