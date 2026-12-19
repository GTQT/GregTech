package gregtech.common.covers.filter;

import gregtech.api.cover.CoverWithUI;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.util.IDirtyNotifiable;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.api.util.NetworkUtil;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.drawable.GuiTextures;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

public abstract class BaseFilterContainer extends ItemStackHandler {

    private int maxTransferSize = 1;
    private int transferSize;
    private @Nullable BaseFilter currentFilter;
    private @Nullable Runnable onFilterInstanceChange;
    private final IDirtyNotifiable dirtyNotifiable;

    protected BaseFilterContainer(IDirtyNotifiable dirtyNotifiable) {
        super();
        this.dirtyNotifiable = dirtyNotifiable;
    }

    public boolean test(Object toTest) {
        return !hasFilter() || getFilter().test(toTest);
    }

    public MatchResult match(Object toMatch) {
        if (!hasFilter())
            return MatchResult.create(true, toMatch, -1);

        return getFilter().match(toMatch);
    }

    public int getTransferLimit(Object stack) {
        if (!hasFilter() || isBlacklistFilter()) {
            return getTransferSize();
        }
        return getFilter().getTransferLimit(stack, getTransferSize());
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    public void onFilterInstanceChange() {
        dirtyNotifiable.markAsDirty();
        if (onFilterInstanceChange != null) {
            onFilterInstanceChange.run();
        }
    }

    public void setOnFilterInstanceChange(@Nullable Runnable onFilterInstanceChange) {
        this.onFilterInstanceChange = onFilterInstanceChange;
    }

    public final @NotNull ItemStack getFilterStack() {
        return this.getStackInSlot(0);
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (ItemStack.areItemStacksEqual(stack, getFilterStack()))
            return;

        setFilter(BaseFilter.getFilterFromStack(stack));

        super.setStackInSlot(slot, stack);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return isItemValid(stack);
    }

    protected abstract boolean isItemValid(ItemStack stack);

    protected abstract @NotNull IKey getFilterKey();

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (!isItemValid(stack)) return stack;
        var remainder = super.insertItem(slot, stack, simulate);
        if (!simulate && remainder.getCount() < stack.getCount()) {
            setFilter(BaseFilter.getFilterFromStack(getFilterStack()));
        }
        return remainder;
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        var extracted = super.extractItem(slot, amount, simulate);
        if (!simulate && !extracted.isEmpty()) {
            setFilter(null);
        }
        return extracted;
    }

    public final void setFilterStack(ItemStack stack) {
        setStackInSlot(0, stack);
    }

    public int getMaxTransferSize() {
        return !showGlobalTransferLimitSlider() && hasFilter() ? currentFilter.getMaxTransferSize() :
                this.maxTransferSize;
    }

    public void setMaxTransferSize(int maxTransferSize) {
        this.maxTransferSize = MathHelper.clamp(maxTransferSize, 1, Integer.MAX_VALUE);
        this.transferSize = MathHelper.clamp(this.transferSize, 1, this.maxTransferSize);
        if (hasFilter()) currentFilter.setMaxTransferSize(this.maxTransferSize);
    }

    public final boolean hasFilter() {
        return currentFilter != null;
    }

    public final @Nullable BaseFilter getFilter() {
        return currentFilter;
    }

    public final void setFilter(@Nullable BaseFilter newFilter) {
        this.currentFilter = BaseFilter.ERROR_FILTER == newFilter ? null : newFilter;
        if (hasFilter()) {
            this.currentFilter.setDirtyNotifiable(this.dirtyNotifiable);
            this.currentFilter.setMaxTransferSize(this.maxTransferSize);
        }
        if (onFilterInstanceChange != null) {
            this.onFilterInstanceChange.run();
        }
    }

    public boolean showGlobalTransferLimitSlider() {
        return this.maxTransferSize > 0 && (!hasFilter() || getFilter().showGlobalTransferLimitSlider());
    }

    public void setBlacklistFilter(boolean blacklistFilter) {
        if (hasFilter()) getFilter().setBlacklistFilter(blacklistFilter);
        onFilterInstanceChange();
    }

    public final boolean isBlacklistFilter() {
        return hasFilter() && getFilter().isBlacklistFilter();
    }

    public int getTransferSize() {
        if (!showGlobalTransferLimitSlider()) {
            return getMaxTransferSize();
        }
        return this.transferSize;
    }

    public int getTransferLimit(int slotIndex) {
        if (isBlacklistFilter() || !hasFilter()) {
            return getTransferSize();
        }
        return this.currentFilter.getTransferLimit(slotIndex, getTransferSize());
    }

    public void setTransferSize(int transferSize) {
        this.transferSize = MathHelper.clamp(transferSize, 1, getMaxTransferSize());
        onFilterInstanceChange();
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tagCompound = new NBTTagCompound();
        tagCompound.setTag("FilterInventory", super.serializeNBT());
        tagCompound.setInteger("TransferStackSize", getTransferSize());
        return tagCompound;
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        super.deserializeNBT(nbt.getCompoundTag("FilterInventory"));
        setFilter(BaseFilter.getFilterFromStack(getFilterStack()));
        if (nbt.hasKey("TransferStackSize"))
            this.transferSize = nbt.getInteger("TransferStackSize");
    }

    public void handleLegacyNBT(NBTTagCompound nbt) {
        // for filters as covers, the stack is set manually, and "FilterInventory" doesn't exist to be deserialized
        // also, ItemStackHandler's deserialization doesn't use setStackInSlot, so I have to do that manually here
        if (nbt.hasKey("FilterInventory")) {
            super.deserializeNBT(nbt.getCompoundTag("FilterInventory"));
            setFilter(BaseFilter.getFilterFromStack(getFilterStack()));
        }

        if (hasFilter())
            getFilter().getFilterReader().handleLegacyNBT(nbt);
    }

    /** Uses Cleanroom MUI */
    public IWidget initUI(GuiData data, PanelSyncManager manager) {
        return initUI(data, manager, null);
    }

    public IWidget initUI(GuiData data, PanelSyncManager manager, @Nullable BooleanSupplier canEdit) {
        // i bet brachy is gonna really hate this, but it *does* work
        // todo Find a better way to handle the filter popup panel than making
        // a new panel handler every time it changes
        // Could use a DynamicSyncedWidget or a client only panel in a future PR
        AtomicReference<IPanelHandler> filterPanel = new AtomicReference<>();
        AtomicReference<ItemStack> oldStack = new AtomicReference<>(getFilterStack());
        AtomicInteger counter = new AtomicInteger();
        if (hasFilter()) filterPanel.set(getFilter().createPanelHandler(manager, counter.getAndIncrement(), canEdit));
        manager.registerSyncedAction("update_filter_panel", packet -> {
            if (canEdit != null && !canEdit.getAsBoolean()) return;
            if (hasFilter()) {
                // make new panel handler only when we have a filter
                filterPanel.set(getFilter().createPanelHandler(manager, counter.getAndIncrement(), canEdit));
            }
        });
        if (canEdit != null) {
            manager.syncValue("filter_access_guard", new SyncHandler() {

                private boolean closeSent;

                @Override
                public void detectAndSendChanges(boolean init) {
                    if (getSyncManager().isClient()) return;
                    IPanelHandler panel = filterPanel.get();
                    if (panel == null || !panel.isPanelOpen()) {
                        closeSent = false;
                        return;
                    }
                    if (!canEdit.getAsBoolean() && !closeSent) {
                        closeSent = true;
                        panel.closePanel();
                    }
                }

                @Override
                public void readOnClient(int id, PacketBuffer buf) {}

                @Override
                public void readOnServer(int id, PacketBuffer buf) {}
            });
        }
        ItemStackHashStrategy strategy = ItemStackHashStrategy.comparingItemDamageCount();

        return Flow.row().coverChildrenHeight()
                .marginBottom(2).widthRel(1f)
                .child(new ItemSlot()
                        .slot(createFilterSlot(canEdit)
                                .singletonSlotGroup(101)
                                .changeListener((newItem, onlyAmountChanged, client, init) -> {
                                    if (strategy.equals(oldStack.get(), newItem)) return;
                                    oldStack.set(newItem);

                                    IPanelHandler panel = filterPanel.get();
                                    if (panel != null && panel.isPanelOpen()) {
                                        panel.closePanel();
                                    }
                                    if (client) {
                                        manager.callSyncedAction("update_filter_panel", packetBuffer -> {});
                                    }
                                }))
                        .size(18).marginRight(2)
                        .background(GTGuiTextures.SLOT, GTGuiTextures.FILTER_SLOT_OVERLAY.asIcon().size(16)))
                .child(new ButtonWidget<>()
                        .background(GTGuiTextures.MC_BUTTON, GTGuiTextures.FILTER_SETTINGS_OVERLAY.asIcon().size(16))
                        .hoverBackground(GuiTextures.MC_BUTTON_HOVERED,
                                GTGuiTextures.FILTER_SETTINGS_OVERLAY.asIcon().size(16))
                        .setEnabledIf(w -> hasFilter())
                        .onMousePressed(i -> {
                            if (canEdit != null && !canEdit.getAsBoolean()) return false;
                            IPanelHandler panel = filterPanel.get();
                            if (panel == null) return false;
                            if (!panel.isPanelOpen()) {
                                setMaxTransferSize(getMaxTransferSize());
                                panel.openPanel();
                            } else {
                                panel.closePanel();
                            }
                            return true;
                        }))
                .child(getFilterKey()
                        .color(CoverWithUI.UI_TEXT_COLOR)
                        .shadow(false)
                        .alignment(Alignment.CenterRight).asWidget()
                        .left(36).right(0).height(18));
    }

    public ModularSlot createFilterSlot(@Nullable BooleanSupplier canEdit) {
        return new ModularSlot(this, 0) {

            @Override
            public boolean isItemValid(@NotNull ItemStack stack) {
                return (canEdit == null || canEdit.getAsBoolean()) && super.isItemValid(stack);
            }

            @Override
            public boolean canTakeStack(EntityPlayer playerIn) {
                return (canEdit == null || canEdit.getAsBoolean()) && super.canTakeStack(playerIn);
            }

            @Override
            public boolean canDragIntoSlot() {
                return (canEdit == null || canEdit.getAsBoolean()) && super.canDragIntoSlot();
            }
        }.filter(this::isItemValid);
    }

    public void writeInitialSyncData(PacketBuffer packetBuffer) {
        NetworkUtil.writeItemStack(packetBuffer, this.getFilterStack());
        packetBuffer.writeInt(this.maxTransferSize);
        packetBuffer.writeInt(this.transferSize);
    }

    public void readInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        this.setFilterStack(NetworkUtil.readItemStack(packetBuffer));
        this.setMaxTransferSize(packetBuffer.readInt());
        this.setTransferSize(packetBuffer.readInt());
    }
}
