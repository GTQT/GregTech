package gregtech.common.mui.widget.workbench;

import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemHandlerHelper;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;

class InventoryViewSlot extends ModularSlot {

    private final InventoryViewHandler viewHandler;

    InventoryViewSlot(@NotNull InventoryViewHandler viewHandler, int index) {
        super(viewHandler, index);
        this.viewHandler = viewHandler;
    }

    @NotNull
    @Override
    public ItemStack getStack() {
        ItemStack stack = super.getStack();
        return stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }

    @Override
    public boolean isItemValid(@NotNull ItemStack stack) {
        if (!isCanPut() || stack.isEmpty() || !getFilter().test(stack)) {
            return false;
        }
        int slot = getSlotIndex();
        if (viewHandler.isSlotModifiable(slot)) {
            return super.isItemValid(stack);
        }
        if (!viewHandler.isItemValid(slot, stack)) {
            return false;
        }
        ItemStack current = viewHandler.getStackInSlot(slot);
        if (!current.isEmpty()) {
            if (!ItemHandlerHelper.canItemStacksStack(current, stack)) {
                return false;
            }
            if ((long) current.getCount() + stack.getCount() > Integer.MAX_VALUE) {
                return false;
            }
        }
        return viewHandler.insertItem(slot, stack, true).getCount() < stack.getCount();
    }

    @Override
    public int getItemStackLimit(@NotNull ItemStack stack) {
        if (isIgnoreMaxStackSize()) {
            return getSlotStackLimit();
        }
        int slot = getSlotIndex();
        if (viewHandler.isSlotModifiable(slot)) {
            return super.getItemStackLimit(stack);
        }
        if (stack.isEmpty()) {
            return 0;
        }
        ItemStack current = viewHandler.getStackInSlot(slot);
        if (!current.isEmpty() && !ItemHandlerHelper.canItemStacksStack(current, stack)) {
            return 0;
        }
        int maxInput = Math.max(1, stack.getMaxStackSize());
        ItemStack maxAdd = GTUtility.copy(maxInput, stack);
        ItemStack remainder = viewHandler.insertItem(slot, maxAdd, true);
        int added = Math.max(0, maxInput - remainder.getCount());
        return (int) Math.min(Integer.MAX_VALUE, (long) current.getCount() + added);
    }

    @Override
    public void putStack(@NotNull ItemStack stack) {
        int slot = getSlotIndex();
        if (viewHandler.isSlotModifiable(slot)) {
            super.putStack(stack);
            return;
        }
        ItemStack current = viewHandler.getStackInSlot(slot);
        if (ItemStack.areItemStacksEqual(stack, current)) {
            return;
        }
        if (current.isEmpty()) {
            insertExact(slot, stack);
        } else if (stack.isEmpty()) {
            extractExact(slot, current, current.getCount());
        } else if (ItemHandlerHelper.canItemStacksStack(current, stack)) {
            int delta = stack.getCount() - current.getCount();
            if (delta > 0) {
                insertExact(slot, GTUtility.copy(delta, stack));
            } else if (delta < 0) {
                extractExact(slot, current, -delta);
            }
        } else {
            GTLog.logger.error(
                    "Refused cross-item putStack on non-modifiable workbench slot {} (backingSlot={}): current={}, target={}",
                    slot, viewHandler.getBackingSlot(slot), current, stack);
            if (isInitialized()) {
                getSyncHandler().checkUpdate();
            }
            return;
        }
        this.onSlotChanged();
        if (isInitialized()) {
            getSyncHandler().checkUpdate();
        }
    }

    private void insertExact(int slot, @NotNull ItemStack toInsert) {
        ItemStack remaining = toInsert.copy();
        while (!remaining.isEmpty()) {
            int before = remaining.getCount();
            remaining = viewHandler.insertItem(slot, remaining, false);
            if (remaining.getCount() >= before) {
                GTLog.logger.error(
                        "Non-modifiable workbench slot {} (backingSlot={}) refused {}x {} during putStack insert",
                        slot, viewHandler.getBackingSlot(slot), remaining.getCount(), remaining);
                break;
            }
        }
    }

    private void extractExact(int slot, @NotNull ItemStack expected, int amount) {
        int remaining = amount;
        while (remaining > 0) {
            ItemStack extracted = viewHandler.extractItem(slot, remaining, false);
            if (extracted.isEmpty() || extracted.getCount() <= 0) {
                GTLog.logger.error(
                        "Non-modifiable workbench slot {} (backingSlot={}) failed to extract remaining {}x {} during putStack",
                        slot, viewHandler.getBackingSlot(slot), remaining, expected);
                break;
            }
            if (extracted.getCount() > remaining || !ItemHandlerHelper.canItemStacksStack(extracted, expected)) {
                GTLog.logger.error(
                        "Non-modifiable workbench slot {} (backingSlot={}) returned mismatched stack {} while extracting {}x {}",
                        slot, viewHandler.getBackingSlot(slot), extracted, remaining, expected);
                break;
            }
            remaining -= extracted.getCount();
        }
    }
}
