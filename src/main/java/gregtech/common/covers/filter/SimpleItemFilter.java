package gregtech.common.covers.filter;

import gregtech.api.cover.CoverWithUI;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.util.TextFormattingUtil;
import gregtech.common.covers.CoverItemVoidingAdvanced;
import gregtech.common.covers.CoverRoboticArm;
import gregtech.common.covers.TransferMode;
import gregtech.common.covers.VoidingMode;
import gregtech.common.covers.filter.readers.SimpleItemFilterReader;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.items.IItemHandler;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.PhantomItemSlotSH;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.CycleButtonWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.PhantomItemSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.function.BooleanSupplier;

public class SimpleItemFilter extends BaseFilter {

    private static final int MAX_MATCH_SLOTS = 9;
    private final SimpleItemFilterReader filterReader;

    public SimpleItemFilter(ItemStack stack) {
        filterReader = new SimpleItemFilterReader(stack, MAX_MATCH_SLOTS);
    }

    @Override
    public SimpleItemFilterReader getFilterReader() {
        return filterReader;
    }

    @Override
    public MatchResult matchItem(ItemStack itemStack) {
        int matchedSlot = itemFilterMatch(filterReader, filterReader.isIgnoreDamage(), filterReader.isIgnoreNBT(),
                itemStack);
        return MatchResult.create(matchedSlot != -1 == !isBlacklistFilter(),
                filterReader.getStackInSlot(matchedSlot), matchedSlot);
    }

    @Override
    public boolean testItem(ItemStack toTest) {
        int matchedSlot = itemFilterMatch(filterReader, filterReader.isIgnoreDamage(), filterReader.isIgnoreNBT(),
                toTest);
        return matchedSlot != -1;
    }

    @Override
    public int getTransferLimit(int matchSlot, int transferSize) {
        ItemStack stackInFilterSlot = filterReader.getStackInSlot(matchSlot);
        return Math.min(stackInFilterSlot.getCount(), transferSize);
    }

    @Override
    public FilterType getType() {
        return FilterType.ITEM;
    }

    @Override
    public int getTransferLimit(ItemStack stack, int transferSize) {
        int matchedSlot = itemFilterMatch(filterReader, filterReader.isIgnoreDamage(), filterReader.isIgnoreNBT(),
                stack);
        return getTransferLimit(matchedSlot, transferSize);
    }

    @Override
    public @NotNull ModularPanel createPopupPanel(PanelSyncManager syncManager, String panelName) {
        return createPopupPanel(syncManager, panelName, null);
    }

    @Override
    public @NotNull ModularPanel createPopupPanel(PanelSyncManager syncManager, String panelName,
                                                  @Nullable BooleanSupplier canEdit) {
        return GTGuis.createPopupPanel(panelName, 98, 81, false)
                .child(CoverWithUI.createTitleRow(getContainerStack()))
                .child(createWidgets(syncManager, canEdit).top(22).left(4));
    }

    @Override
    public @NotNull ModularPanel createPanel(PanelSyncManager syncManager) {
        return GTGuis.createPanel("simple_item_filter", 176, 166);
    }

    @Override
    public @NotNull Widget<?> createWidgets(PanelSyncManager syncManager) {
        return createWidgets(syncManager, null);
    }

    @SuppressWarnings("UnstableApiUsage")
    @Override
    public @NotNull Widget<?> createWidgets(PanelSyncManager syncManager, @Nullable BooleanSupplier canEdit) {
        BooleanSupplier allowed = () -> syncManager.isClient() || canEdit == null || canEdit.getAsBoolean();
        SlotGroup filterInventory = new SlotGroup("filter_inv", 3, 1000, true);
        var ignoreDamage = new BooleanSyncValue(this.filterReader::isIgnoreDamage,
                b -> {
                    if (allowed.getAsBoolean()) this.filterReader.setIgnoreDamage(b);
                });
        var ignoreNBT = new BooleanSyncValue(this.filterReader::isIgnoreNBT,
                b -> {
                    if (allowed.getAsBoolean()) this.filterReader.setIgnoreNBT(b);
                });

        syncManager.registerSlotGroup(filterInventory);

        return Flow.row().coverChildren()
                .child(SlotGroupWidget.builder()
                        .matrix("XXX",
                                "XXX",
                                "XXX")
                        .key('X', index -> new PhantomItemSlot()
                                .syncHandler(new PhantomItemSlotSH(new ModularSlot(this.filterReader, index) {

                                    @Override
                                    public boolean isItemValid(@NotNull ItemStack stack) {
                                        return allowed.getAsBoolean() && super.isItemValid(stack);
                                    }

                                    @Override
                                    public boolean canTakeStack(EntityPlayer playerIn) {
                                        return allowed.getAsBoolean() && super.canTakeStack(playerIn);
                                    }

                                    @Override
                                    public void putStack(@NotNull ItemStack stack) {
                                        if (!allowed.getAsBoolean()) return;
                                        super.putStack(stack);
                                    }
                                }
                                        .ignoreMaxStackSize(true)
                                        .slotGroup(filterInventory)
                                        .changeListener((newItem, onlyAmountChanged, client, init) -> {
                                            if (onlyAmountChanged && !init) {
                                                markDirty();
                                            }
                                        })) {

                                    @Override
                                    public void readOnServer(int id, PacketBuffer buf) throws IOException {
                                        if (!allowed.getAsBoolean()) return;
                                        super.readOnServer(id, buf);
                                    }
                                })
                                .tooltipAutoUpdate(true)
                                .tooltipTextColor(Color.GREY.main)
                                .tooltipBuilder(tooltip -> {
                                    if (dirtyNotifiable instanceof CoverRoboticArm coverArm &&
                                            coverArm.getTransferMode() != TransferMode.TRANSFER_ANY ||
                                            dirtyNotifiable instanceof CoverItemVoidingAdvanced coverItem &&
                                                    coverItem.getVoidingMode() != VoidingMode.VOID_ANY) {
                                        int count = this.filterReader.getTagAt(index)
                                                .getInteger(SimpleItemFilterReader.COUNT);
                                        if (count > 0) {
                                            tooltip.addLine(IKey.lang("cover.item_filter.config_amount"));
                                            tooltip.addLine(
                                                    IKey.str("Count: %s", TextFormattingUtil.formatNumbers(count)));
                                        }
                                    }
                                }))
                        .build().marginRight(4))
                .child(Flow.column().width(18).coverChildren()
                        .child(createBlacklistUI(allowed))
                        .child(new CycleButtonWidget()
                                .value(ignoreDamage)
                                .stateBackground(0, GTGuiTextures.BUTTON_IGNORE_DAMAGE[0])
                                .stateBackground(1, GTGuiTextures.BUTTON_IGNORE_DAMAGE[1])
                                .addTooltip(0, IKey.lang("cover.item_filter.ignore_damage.disabled"))
                                .addTooltip(1, IKey.lang("cover.item_filter.ignore_damage.enabled")))
                        .child(new CycleButtonWidget()
                                .value(ignoreNBT)
                                .stateBackground(0, GTGuiTextures.BUTTON_IGNORE_NBT[0])
                                .stateBackground(1, GTGuiTextures.BUTTON_IGNORE_NBT[1])
                                .addTooltip(0, IKey.lang("cover.item_filter.ignore_nbt.disabled"))
                                .addTooltip(1, IKey.lang("cover.item_filter.ignore_nbt.enabled"))));
    }

    public static int itemFilterMatch(IItemHandler filterSlots, boolean ignoreDamage,
                                      boolean ignoreNBTData, ItemStack itemStack) {
        for (int i = 0; i < filterSlots.getSlots(); i++) {
            ItemStack filterStack = filterSlots.getStackInSlot(i);
            if (!filterStack.isEmpty() && areItemsEqual(ignoreDamage, ignoreNBTData, filterStack, itemStack)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean areItemsEqual(boolean ignoreDamage, boolean ignoreNBTData,
                                         ItemStack filterStack, ItemStack itemStack) {
        if (ignoreDamage) {
            if (!filterStack.isItemEqualIgnoreDurability(itemStack)) {
                return false;
            }
        } else if (!filterStack.isItemEqual(itemStack)) {
            return false;
        }
        return ignoreNBTData || ItemStack.areItemStackTagsEqual(filterStack, itemStack);
    }
}
