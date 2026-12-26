package gregtech.common.mui;

import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;

import net.minecraftforge.items.IItemHandler;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.layout.Grid;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

import java.util.function.Consumer;

public enum MachineSlotPanel {

    CHARGER,
    DATA_ACCESS,
    FUEL_ROD_OUTPUT;

    private static final String SLOT_GROUP = "item_inv";

    public ModularPanel build(MetaTileEntity machine, PanelSyncManager syncManager) {
        IItemHandler inventory = this == FUEL_ROD_OUTPUT ? machine.getExportItems() : machine.getImportItems();
        int count = inventory.getSlots();
        if (count == 0) return null;

        int columns = (int) Math.ceil(Math.sqrt(count));
        int rows = (count + columns - 1) / columns;
        syncManager.registerSlotGroup(SLOT_GROUP, columns);
        Grid grid = new Grid()
                .top(18).size(columns * 18, rows * 18).alignX(0.5f)
                .minElementMargin(0, 0).minColWidth(18).minRowHeight(18);
        forEachSlot(inventory, machine::markDirty, slot -> {
            if (slot.getSlotIndex() % columns == 0) grid.nextRow();
            ItemSlot widget = new ItemSlot().slot(slot);
            if (this == CHARGER) widget.background(GTGuiTextures.SLOT, GTGuiTextures.CHARGER_OVERLAY);
            grid.child(widget);
        });
        return GTGuis.createPanel(machine, 176, 18 + rows * 18 + 94)
                .child(IKey.lang(machine.getMetaFullName()).asWidget().pos(6, 6))
                .child(grid)
                .bindPlayerInventory();
    }

    void forEachSlot(IItemHandler inventory, Runnable markDirty, Consumer<ModularSlot> addSlot) {
        for (int index = 0; index < inventory.getSlots(); index++) {
            addSlot.accept(slot(inventory, index, markDirty));
        }
    }

    ModularSlot slot(IItemHandler inventory, int index, Runnable markDirty) {
        return trackedSlot(inventory, index, this != FUEL_ROD_OUTPUT, markDirty).slotGroup(SLOT_GROUP);
    }

    static ModularSlot trackedSlot(IItemHandler inventory, int index, boolean input, Runnable markDirty) {
        return new ModularSlot(inventory, index)
                .accessibility(input, true)
                .canDragInto(input)
                .changeListener((stack, amountOnly, client, init) -> {
                    if (client || init) return;
                    if (input && !amountOnly && !stack.isEmpty()) return;
                    if (inventory instanceof GTItemStackHandler) {
                        ((GTItemStackHandler) inventory).onContentsChanged(index);
                    } else {
                        markDirty.run();
                    }
                });
    }
}
