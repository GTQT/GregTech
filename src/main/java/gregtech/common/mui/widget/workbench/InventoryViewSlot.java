package gregtech.common.mui.widget.workbench;

import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemHandlerHelper;

import com.cleanroommc.modularui.value.sync.ItemSlotSH;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;

class InventoryViewSlot extends ModularSlot {

    private final InventoryViewHandler viewHandler;
    boolean allowActiveSwapProbe;

    InventoryViewSlot(@NotNull InventoryViewHandler viewHandler, int index) {
        super(viewHandler, index);
        this.viewHandler = viewHandler;
    }

    int rawCount() {
        return viewHandler.getStackInSlot(getSlotIndex()).getCount();
    }

    boolean isInteractionLocked() {
        return viewHandler.isInteractionLocked();
    }

    @Override
    public boolean canTakeStack(EntityPlayer playerIn) {
        return !viewHandler.isInteractionLocked() && super.canTakeStack(playerIn);
    }

    @Override
    public boolean canDragIntoSlot() {
        return !viewHandler.isInteractionLocked() && super.canDragIntoSlot();
    }

    @NotNull
    @Override
    public ItemStack getStack() {
        ItemStack raw = super.getStack();
        return raw.isEmpty() ? ItemStack.EMPTY : GTUtility.copy(presentedCount(raw), raw);
    }

    @NotNull
    @Override
    public ItemStack decrStackSize(int amount) {
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }
        int slot = getSlotIndex();
        ItemStack raw = viewHandler.getStackInSlot(slot);
        if (raw.isEmpty()) {
            return ItemStack.EMPTY;
        }
        boolean wasOversized = isOversized(raw);
        int clamped = Math.min(amount, maxStackSize(raw));
        ItemStack extracted = super.decrStackSize(clamped);
        if (wasOversized && !extracted.isEmpty()) {
            syncAfterMutation(true);
        }
        return extracted;
    }

    @Override
    public boolean isItemValid(@NotNull ItemStack stack) {
        if (viewHandler.isInteractionLocked() || !isCanPut() || stack.isEmpty() || !getFilter().test(stack)) {
            return false;
        }
        int slot = getSlotIndex();
        if (!viewHandler.isItemValid(slot, stack)) {
            return false;
        }
        ItemStack raw = viewHandler.getStackInSlot(slot);
        if (raw.isEmpty()) {
            return viewHandler.insertItem(slot, GTUtility.copy(1, stack), true).isEmpty();
        }
        if (isOversized(raw) || !viewHandler.isSlotModifiable(slot)) {
            return ItemHandlerHelper.canItemStacksStack(raw, stack)
                    && viewHandler.insertItem(slot, GTUtility.copy(1, stack), true).isEmpty();
        }
        int slotLimit = viewHandler.getSlotLimit(slot);
        if (slotLimit <= 0) {
            return false;
        }
        if (ItemHandlerHelper.canItemStacksStack(raw, stack)) {
            if (viewHandler.insertItem(slot, GTUtility.copy(1, stack), true).isEmpty()) {
                return true;
            }
            if (raw.getCount() < Math.min(slotLimit, maxStackSize(stack))) {
                return false;
            }
        }
        int validity = viewHandler.checkEmptiedSlotValidity(slot, stack);
        if (validity >= 0) {
            return validity == 1;
        }
        return allowActiveSwapProbe && probeEmptiedSlotInsert(slot, raw, stack);
    }

    @Override
    public int getItemStackLimit(@NotNull ItemStack stack) {
        if (isIgnoreMaxStackSize()) {
            return getSlotStackLimit();
        }
        if (stack.isEmpty()) {
            return 0;
        }
        int slot = getSlotIndex();
        ItemStack raw = viewHandler.getStackInSlot(slot);
        if (!raw.isEmpty() && !ItemHandlerHelper.canItemStacksStack(raw, stack)) {
            if (isOversized(raw) || !viewHandler.isSlotModifiable(slot) || !viewHandler.isItemValid(slot, stack)) {
                return 0;
            }
            int validity = viewHandler.checkEmptiedSlotValidity(slot, stack);
            if (validity == 1) {
                return Math.min(Math.max(0, viewHandler.getSlotLimit(slot)), maxStackSize(stack));
            }
            return validity < 0 && allowActiveSwapProbe ? probeEmptiedSlotLimit(slot, raw, stack) : 0;
        }
        if (!viewHandler.isItemValid(slot, stack)) {
            return 0;
        }
        int presented = presentedCount(raw);
        int maxInput = maxStackSize(stack);
        ItemStack maxAdd = GTUtility.copy(maxInput, stack);
        ItemStack remainder = viewHandler.insertItem(slot, maxAdd, true);
        int added = Math.max(0, maxInput - remainder.getCount());
        return (int) Math.min(Integer.MAX_VALUE, (long) presented + added);
    }

    @Override
    public void putStack(@NotNull ItemStack stack) {
        int slot = getSlotIndex();
        ItemStack raw = viewHandler.getStackInSlot(slot);
        boolean modifiable = viewHandler.isSlotModifiable(slot);
        boolean wasOversized = isOversized(raw);
        if (modifiable && !wasOversized) {
            super.putStack(stack);
            return;
        }
        int presented = presentedCount(raw);
        ItemStack presentedStack = raw.isEmpty() ? ItemStack.EMPTY : GTUtility.copy(presented, raw);
        if (ItemStack.areItemStacksEqual(stack, presentedStack)) {
            return;
        }
        boolean mutated = wasOversized && modifiable
                ? applyOversizedModifiablePutStack(slot, raw, presented, stack)
                : applyNonModifiablePutStack(slot, raw, presented, stack);
        if (!mutated) {
            syncAfterMutation(true);
            return;
        }
        this.onSlotChanged();
        syncAfterMutation(wasOversized || isOversized(viewHandler.getStackInSlot(slot)));
    }

    private boolean applyOversizedModifiablePutStack(int slot, @NotNull ItemStack raw, int presented,
                                                     @NotNull ItemStack target) {
        if (target.isEmpty()) {
            int remaining = raw.getCount() - presented;
            viewHandler.setStackInSlot(slot, remaining > 0 ? GTUtility.copy(remaining, raw) : ItemStack.EMPTY);
            return true;
        }
        if (!ItemHandlerHelper.canItemStacksStack(raw, target)) {
            GTLog.logger.error(
                    "Refused cross-item putStack on oversized workbench slot {} (backingSlot={}): current={}, target={}",
                    slot, viewHandler.getBackingSlot(slot), raw, target);
            return false;
        }
        int delta = target.getCount() - presented;
        if (delta > 0) {
            int slotLimit = viewHandler.getSlotLimit(slot);
            long desired = (long) raw.getCount() + delta;
            if (desired > slotLimit) {
                GTLog.logger.error(
                        "Oversized modifiable workbench slot {} (backingSlot={}) exceeded slotLimit {} during putStack: current={}, delta={}",
                        slot, viewHandler.getBackingSlot(slot), slotLimit, raw, delta);
            }
            int clamped = (int) Math.min(desired, Math.max(raw.getCount(), slotLimit));
            if (clamped != raw.getCount()) {
                viewHandler.setStackInSlot(slot, GTUtility.copy(clamped, raw));
            }
        } else if (delta < 0) {
            long desired = (long) raw.getCount() + delta;
            viewHandler.setStackInSlot(slot, desired > 0 ? GTUtility.copy((int) desired, raw) : ItemStack.EMPTY);
        }
        return true;
    }

    private boolean applyNonModifiablePutStack(int slot, @NotNull ItemStack raw, int presented,
                                               @NotNull ItemStack target) {
        if (raw.isEmpty()) {
            insertExact(slot, target);
            return true;
        }
        if (target.isEmpty()) {
            extractExact(slot, raw, presented);
            return true;
        }
        if (ItemHandlerHelper.canItemStacksStack(raw, target)) {
            int delta = target.getCount() - presented;
            if (delta > 0) {
                insertExact(slot, GTUtility.copy(delta, target));
            } else if (delta < 0) {
                extractExact(slot, raw, -delta);
            }
            return true;
        }
        GTLog.logger.error(
                "Refused cross-item putStack on non-modifiable workbench slot {} (backingSlot={}): current={}, target={}",
                slot, viewHandler.getBackingSlot(slot), raw, target);
        return false;
    }

    private void syncAfterMutation(boolean forceSync) {
        if (!isInitialized()) {
            return;
        }
        ItemSlotSH syncHandler = getSyncHandler();
        if (forceSync) {
            if (syncHandler.isValid() && !syncHandler.getSyncManager().isClient()) {
                syncHandler.forceSyncItem();
            }
            return;
        }
        syncHandler.checkUpdate();
    }

    private boolean probeEmptiedSlotInsert(int slot, @NotNull ItemStack raw, @NotNull ItemStack stack) {
        ItemStack saved = raw.copy();
        viewHandler.setStackInSlot(slot, ItemStack.EMPTY);
        try {
            return viewHandler.insertItem(slot, GTUtility.copy(1, stack), true).isEmpty();
        } finally {
            viewHandler.setStackInSlot(slot, saved);
        }
    }

    private int probeEmptiedSlotLimit(int slot, @NotNull ItemStack raw, @NotNull ItemStack stack) {
        int maxInput = maxStackSize(stack);
        ItemStack saved = raw.copy();
        viewHandler.setStackInSlot(slot, ItemStack.EMPTY);
        try {
            ItemStack remainder = viewHandler.insertItem(slot, GTUtility.copy(maxInput, stack), true);
            return Math.max(0, maxInput - remainder.getCount());
        } finally {
            viewHandler.setStackInSlot(slot, saved);
        }
    }

    private static int maxStackSize(@NotNull ItemStack stack) {
        return Math.max(1, stack.getMaxStackSize());
    }

    private static int presentedCount(@NotNull ItemStack raw) {
        return raw.isEmpty() ? 0 : Math.min(raw.getCount(), maxStackSize(raw));
    }

    private static boolean isOversized(@NotNull ItemStack raw) {
        return !raw.isEmpty() && raw.getCount() > maxStackSize(raw);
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
