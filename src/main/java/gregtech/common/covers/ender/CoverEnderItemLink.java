package gregtech.common.covers.ender;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverWithUI;
import gregtech.api.cover.CoverableView;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.ItemContainerSwitchShim;
import gregtech.api.util.virtualregistry.DisabledItemHandler;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.filter.ItemFilterContainer;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.value.sync.EnumSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.cleanroommc.modularui.widgets.layout.Grid;
import com.cleanroommc.modularui.widgets.layout.Row;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CoverEnderItemLink extends CoverAbstractEnderLink<VirtualChest>
        implements CoverWithUI, ITickable, IControllable {

    public static final int TRANSFER_RATE = 1000;

    protected final ItemFilterContainer itemFilter;
    private final ItemContainerSwitchShim linkedShim;
    protected CoverConveyor.ConveyorMode conveyorMode = CoverConveyor.ConveyorMode.IMPORT;
    protected int itemsLeftToTransferLastSecond;

    public CoverEnderItemLink(@NotNull CoverDefinition definition, @NotNull CoverableView coverableView,
                              @NotNull EnumFacing attachedSide) {
        super(definition, coverableView, attachedSide);
        this.linkedShim = new ItemContainerSwitchShim(DisabledItemHandler.INSTANCE);
        this.itemFilter = new ItemFilterContainer(this);
    }

    @Override
    protected void onActiveEntryChanged(@Nullable VirtualChest entry) {
        if (this.linkedShim != null) {
            this.linkedShim.changeInventory(entry != null ? entry : DisabledItemHandler.INSTANCE);
        }
    }

    @Override
    protected EntryTypes<VirtualChest> getType() {
        return EntryTypes.ENDER_ITEM;
    }

    @Override
    protected String identifier() {
        return "EILink#";
    }

    @Override
    protected int getPanelHeight() {
        return 220;
    }

    public ItemFilterContainer getItemFilterContainer() {
        return this.itemFilter;
    }

    public boolean isIOEnabled() {
        return isIoEnabled();
    }

    @Override
    public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) {
        return coverable.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side);
    }

    @Override
    public void renderCover(@NotNull CCRenderState renderState, @NotNull Matrix4 translation,
                            IVertexOperation[] pipeline, @NotNull Cuboid6 plateBox, @NotNull BlockRenderLayer layer) {
        Textures.ENDER_ITEM_LINK.renderSided(getAttachedSide(), plateBox, renderState, pipeline, translation);
    }

    @Override
    public void onRemoval() {
        dropInventoryContents(this.itemFilter);
    }

    @Override
    public void update() {
        long timer = this.getOffsetTimer();
        VirtualChest entry = resolveServerEntry(false);
        if (entry != null && isWorkingEnabled() && isIoEnabled() && itemsLeftToTransferLastSecond > 0 &&
                timer % 5 == 0) {
            IItemHandler targetInventory = getCoverableView().getCapability(
                    CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, getAttachedSide());
            if (targetInventory != null) {
                int totalTransferred = doTransferItemsAny(targetInventory, this.linkedShim,
                        itemsLeftToTransferLastSecond);
                this.itemsLeftToTransferLastSecond -= totalTransferred;
            }
        }

        if (timer % 20 == 0) {
            this.itemsLeftToTransferLastSecond = TRANSFER_RATE;
        }
    }

    protected int doTransferItemsAny(IItemHandler otherHandler, IItemHandler enderHandler, int maxTransferAmount) {
        if (conveyorMode == CoverConveyor.ConveyorMode.IMPORT) {
            return moveInventoryItems(otherHandler, enderHandler, maxTransferAmount);
        } else if (conveyorMode == CoverConveyor.ConveyorMode.EXPORT) {
            return moveInventoryItems(enderHandler, otherHandler, maxTransferAmount);
        }
        return 0;
    }

    protected int moveInventoryItems(IItemHandler sourceInventory, IItemHandler targetInventory,
                                     int maxTransferAmount) {
        if (sourceInventory == null || targetInventory == null || maxTransferAmount <= 0) {
            return 0;
        }
        int itemsLeftToTransfer = maxTransferAmount;
        for (int srcIndex = 0; srcIndex < sourceInventory.getSlots(); srcIndex++) {
            ItemStack sourceStack = sourceInventory.extractItem(srcIndex, itemsLeftToTransfer, true);
            if (sourceStack.isEmpty()) {
                continue;
            }
            if (!itemFilter.test(sourceStack)) {
                continue;
            }
            GTTransferUtils.ItemInsertResult simResult = GTTransferUtils.insertItemDetailed(
                    targetInventory, sourceStack.copy(), true);
            if (simResult.contractViolated) {
                break;
            }
            int amountToInsert = Math.min(itemsLeftToTransfer,
                    Math.min(simResult.confirmedInserted, sourceStack.getCount() - simResult.remainder.getCount()));

            if (amountToInsert > 0) {
                sourceStack = sourceInventory.extractItem(srcIndex, amountToInsert, false);
                if (!sourceStack.isEmpty()) {
                    GTTransferUtils.ItemInsertResult insertResult = GTTransferUtils.insertItemDetailed(
                            targetInventory, sourceStack.copy(), false);
                    ItemStack unreturned = ItemStack.EMPTY;
                    if (!insertResult.remainder.isEmpty()) {
                        unreturned = GTTransferUtils.returnItemsToSource(
                                sourceInventory, srcIndex, insertResult.remainder);
                    }
                    int delivered = insertResult.confirmedInserted;
                    itemsLeftToTransfer = Math.max(0, itemsLeftToTransfer - delivered);

                    if (itemsLeftToTransfer == 0 || insertResult.contractViolated || !unreturned.isEmpty()) {
                        break;
                    }
                }
            }
        }
        return maxTransferAmount - itemsLeftToTransfer;
    }

    public CoverConveyor.ConveyorMode getConveyorMode() {
        return conveyorMode;
    }

    public void setConveyorMode(CoverConveyor.ConveyorMode mode) {
        conveyorMode = mode;
        this.markDirty();
    }

    @Override
    public void writeToNBT(@NotNull NBTTagCompound tagCompound) {
        super.writeToNBT(tagCompound);
        tagCompound.setInteger("ConveyorMode", conveyorMode.ordinal());
        tagCompound.setTag("Filter", itemFilter.serializeNBT());
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound tagCompound) {
        super.readFromNBT(tagCompound);
        CoverConveyor.ConveyorMode[] values = CoverConveyor.ConveyorMode.VALUES;
        int ordinal = tagCompound.getInteger("ConveyorMode");
        this.conveyorMode = (ordinal >= 0 && ordinal < values.length) ? values[ordinal] :
                CoverConveyor.ConveyorMode.IMPORT;
        this.itemFilter.deserializeNBT(tagCompound.getCompoundTag("Filter"));
    }

    @Override
    public <T> T getCapability(@NotNull Capability<T> capability, T defaultValue) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            resolveServerEntry(false);
            return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.linkedShim);
        }
        if (capability == GregtechTileCapabilities.CAPABILITY_CONTROLLABLE) {
            return GregtechTileCapabilities.CAPABILITY_CONTROLLABLE.cast(this);
        }
        return defaultValue;
    }

    @Override
    protected IWidget createContentRow(GuiData data, PanelSyncManager syncManager, UUID viewerUuid) {
        IItemHandlerModifiable slotHandler = data.isClient()
                ? new ItemStackHandler(VirtualChest.DEFAULT_SIZE)
                : createAccessCheckedHandler(viewerUuid);
        syncManager.registerSlotGroup("item_inv", VirtualChest.DEFAULT_SIZE);

        List<IWidget> itemSlots = new ArrayList<>(VirtualChest.DEFAULT_SIZE);
        for (int i = 0; i < VirtualChest.DEFAULT_SIZE; i++) {
            itemSlots.add(new ItemSlot().slot(new ModularSlot(slotHandler, i).accessibility(false, false)));
        }

        return new Row().marginBottom(2)
                .coverChildrenHeight()
                .child(new Grid()
                        .height(18)
                        .minElementMargin(0, 0)
                        .minColWidth(18).minRowHeight(18)
                        .row(itemSlots));
    }

    @Override
    protected Flow createWidgets(GuiData data, PanelSyncManager syncManager) {
        getItemFilterContainer().setMaxTransferSize(1);
        UUID uuid = data.getPlayer().getUniqueID();

        var conveyorModeSync = new EnumSyncValue<>(CoverConveyor.ConveyorMode.class, this::getConveyorMode, mode -> {
            if (data.isClient() || (isAttachedToHost() && canAccess(uuid))) {
                setConveyorMode(mode);
            }
        });
        syncManager.syncValue("conveyor_mode", conveyorModeSync);

        return super.createWidgets(data, syncManager)
                .child(getItemFilterContainer().initUI(data, syncManager,
                        () -> data.isClient() || (isAttachedToHost() && canAccess(uuid))))
                .child(new EnumRowBuilder<>(CoverConveyor.ConveyorMode.class)
                        .value(conveyorModeSync)
                        .overlay(GTGuiTextures.CONVEYOR_MODE_OVERLAY)
                        .lang("cover.pump.mode")
                        .build());
    }

    IItemHandlerModifiable createAccessCheckedHandler(UUID viewerUuid) {
        return new AccessCheckedItemHandler(viewerUuid);
    }

    private final class AccessCheckedItemHandler implements IItemHandlerModifiable, ISlotModifiableHandler {

        private final UUID viewerUuid;

        private AccessCheckedItemHandler(UUID viewerUuid) {
            this.viewerUuid = viewerUuid;
        }

        private IItemHandlerModifiable delegate() {
            if (!isAttachedToHost() || !canAccess(viewerUuid) || resolveServerEntry(false) == null) {
                return DisabledItemHandler.INSTANCE;
            }
            return linkedShim;
        }

        @Override
        public int getSlots() {
            return VirtualChest.DEFAULT_SIZE;
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return delegate().getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return delegate().getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return false;
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {}

        @Override
        public boolean isSlotModifiable(int slot) {
            return false;
        }

        @Override
        public boolean isSlotInsertReversible(int slot) {
            return false;
        }
    }
}
