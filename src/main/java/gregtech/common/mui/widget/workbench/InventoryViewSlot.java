package gregtech.common.mui.widget.workbench;

import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemHandlerHelper;

import com.cleanroommc.modularui.value.sync.ItemSlotSH;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntConsumer;

class InventoryViewSlot extends ModularSlot {

    private final InventoryViewHandler viewHandler;
    boolean allowActiveSwapProbe;
    private boolean collectingManualDrag;
    private int collectedUninserted;
    private int collectedAccepted;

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

    boolean isSlotModifiable() {
        return viewHandler.isSlotModifiable(getSlotIndex());
    }

    boolean isOversized() {
        return isOversized(viewHandler.getStackInSlot(getSlotIndex()));
    }

    void beginManualDragCollection() {
        this.collectingManualDrag = true;
        this.collectedUninserted = 0;
        this.collectedAccepted = 0;
    }

    int endManualDragCollection(int[] acceptedOut) {
        int uninserted = this.collectedUninserted;
        if (acceptedOut != null) {
            acceptedOut[0] += this.collectedAccepted;
        }
        this.collectingManualDrag = false;
        this.collectedUninserted = 0;
        this.collectedAccepted = 0;
        return uninserted;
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
        if (this.collectingManualDrag) {
            int uninserted = applyPutStack(stack, false, amount -> this.collectedAccepted += amount);
            this.collectedUninserted += uninserted;
            return;
        }
        applyPutStack(stack, true, null);
    }

    int putStackUninserted(@NotNull ItemStack stack, @Nullable IntConsumer onAccepted) {
        return applyPutStack(stack, false, onAccepted);
    }

    int extractForManual(@NotNull ItemStack expected, int amount, @Nullable IntConsumer onExtracted) {
        if (amount <= 0) {
            return 0;
        }
        int slot = getSlotIndex();
        ItemStack raw = viewHandler.getStackInSlot(slot);
        if (raw.isEmpty() || !ItemHandlerHelper.canItemStacksStack(raw, expected)) {
            return 0;
        }
        boolean modifiable = viewHandler.isSlotModifiable(slot);
        boolean wasOversized = isOversized(raw);
        int extracted;
        if (modifiable && wasOversized) {
            extracted = Math.min(amount, raw.getCount());
            int remaining = raw.getCount() - extracted;
            viewHandler.setStackInSlot(slot, remaining > 0 ? GTUtility.copy(remaining, raw) : ItemStack.EMPTY);
            if (onExtracted != null && extracted > 0) {
                onExtracted.accept(extracted);
            }
        } else {
            extracted = extractExact(slot, expected, amount, onExtracted);
        }
        if (extracted > 0) {
            this.onSlotChanged();
        }
        syncAfterMutation(wasOversized || extracted < amount || isOversized(viewHandler.getStackInSlot(slot)));
        return extracted;
    }

    private int applyPutStack(@NotNull ItemStack stack, boolean logRefusal, @Nullable IntConsumer onAccepted) {
        int slot = getSlotIndex();
        ItemStack raw = viewHandler.getStackInSlot(slot);
        boolean modifiable = viewHandler.isSlotModifiable(slot);
        boolean wasOversized = isOversized(raw);
        if (modifiable && !wasOversized) {
            int delta = computeInsertDelta(raw, stack);
            super.putStack(stack);
            if (onAccepted != null && delta > 0) {
                onAccepted.accept(delta);
            }
            return 0;
        }
        int presented = presentedCount(raw);
        ItemStack presentedStack = raw.isEmpty() ? ItemStack.EMPTY : GTUtility.copy(presented, raw);
        if (ItemStack.areItemStacksEqual(stack, presentedStack)) {
            return 0;
        }
        if (wasOversized && modifiable) {
            return applyOversizedModifiablePutStack(slot, raw, presented, stack, onAccepted);
        }
        return applyNonModifiablePutStack(slot, raw, presented, stack, wasOversized, logRefusal, onAccepted);
    }

    private static int computeInsertDelta(@NotNull ItemStack raw, @NotNull ItemStack target) {
        if (target.isEmpty()) {
            return 0;
        }
        if (raw.isEmpty()) {
            return target.getCount();
        }
        if (ItemHandlerHelper.canItemStacksStack(raw, target)) {
            return Math.max(0, target.getCount() - raw.getCount());
        }
        return 0;
    }

    private int finishPutStack(int slot, boolean wasOversized, boolean mutated, int uninserted) {
        if (!mutated) {
            syncAfterMutation(true);
            return uninserted;
        }
        this.onSlotChanged();
        syncAfterMutation(wasOversized || uninserted > 0 || isOversized(viewHandler.getStackInSlot(slot)));
        return uninserted;
    }

    private int applyOversizedModifiablePutStack(int slot, @NotNull ItemStack raw, int presented,
                                                 @NotNull ItemStack target, @Nullable IntConsumer onAccepted) {
        if (target.isEmpty()) {
            int remaining = raw.getCount() - presented;
            viewHandler.setStackInSlot(slot, remaining > 0 ? GTUtility.copy(remaining, raw) : ItemStack.EMPTY);
            return finishPutStack(slot, true, true, 0);
        }
        if (!ItemHandlerHelper.canItemStacksStack(raw, target)) {
            GTLog.logger.error(
                    "Refused cross-item putStack on oversized workbench slot {} (backingSlot={}): current={}, target={}",
                    slot, viewHandler.getBackingSlot(slot), raw, target);
            return finishPutStack(slot, true, false, 0);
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
            int accepted = clamped - raw.getCount();
            if (accepted > 0) {
                viewHandler.setStackInSlot(slot, GTUtility.copy(clamped, raw));
                if (onAccepted != null) {
                    onAccepted.accept(accepted);
                }
            }
            return finishPutStack(slot, true, accepted > 0, delta - accepted);
        }
        if (delta < 0) {
            long desired = (long) raw.getCount() + delta;
            viewHandler.setStackInSlot(slot, desired > 0 ? GTUtility.copy((int) desired, raw) : ItemStack.EMPTY);
        }
        return finishPutStack(slot, true, true, 0);
    }

    private int applyNonModifiablePutStack(int slot, @NotNull ItemStack raw, int presented,
                                           @NotNull ItemStack target, boolean wasOversized, boolean logRefusal,
                                           @Nullable IntConsumer onAccepted) {
        if (raw.isEmpty()) {
            int uninserted = insertExact(slot, target, logRefusal, onAccepted);
            return finishPutStack(slot, wasOversized, uninserted < target.getCount(), uninserted);
        }
        if (target.isEmpty()) {
            int extracted = extractExact(slot, raw, presented, null);
            return finishPutStack(slot, wasOversized, extracted > 0, 0);
        }
        if (ItemHandlerHelper.canItemStacksStack(raw, target)) {
            int delta = target.getCount() - presented;
            if (delta > 0) {
                int uninserted = insertExact(slot, GTUtility.copy(delta, target), logRefusal, onAccepted);
                return finishPutStack(slot, wasOversized, uninserted < delta, uninserted);
            }
            if (delta < 0) {
                int extracted = extractExact(slot, raw, -delta, null);
                return finishPutStack(slot, wasOversized, extracted > 0, 0);
            }
            return finishPutStack(slot, wasOversized, true, 0);
        }
        GTLog.logger.error(
                "Refused cross-item putStack on non-modifiable workbench slot {} (backingSlot={}): current={}, target={}",
                slot, viewHandler.getBackingSlot(slot), raw, target);
        return finishPutStack(slot, wasOversized, false, 0);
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

    private int insertExact(int slot, @NotNull ItemStack toInsert, boolean logRefusal,
                            @Nullable IntConsumer onAccepted) {
        ItemStack remaining = toInsert.copy();
        while (!remaining.isEmpty()) {
            int before = remaining.getCount();
            ItemStack next = viewHandler.insertItem(slot, remaining, false);
            if (next.isEmpty()) {
                if (onAccepted != null) {
                    onAccepted.accept(before);
                }
                return 0;
            }
            if (next.getCount() >= before) {
                if (logRefusal) {
                    GTLog.logger.error(
                            "Non-modifiable workbench slot {} (backingSlot={}) refused {}x {} during putStack insert",
                            slot, viewHandler.getBackingSlot(slot), before, remaining);
                }
                return before;
            }
            if (onAccepted != null) {
                onAccepted.accept(before - next.getCount());
            }
            remaining = next;
        }
        return 0;
    }

    private int extractExact(int slot, @NotNull ItemStack expected, int amount, @Nullable IntConsumer onExtracted) {
        ItemStack expectedSnapshot = expected.copy();
        int remaining = amount;
        while (remaining > 0) {
            ItemStack extracted = viewHandler.extractItem(slot, remaining, false);
            if (extracted.isEmpty() || extracted.getCount() <= 0) {
                GTLog.logger.error(
                        "Non-modifiable workbench slot {} (backingSlot={}) failed to extract remaining {}x {} during putStack",
                        slot, viewHandler.getBackingSlot(slot), remaining, expectedSnapshot);
                break;
            }
            if (extracted.getCount() > remaining
                    || !ItemHandlerHelper.canItemStacksStack(extracted, expectedSnapshot)) {
                GTLog.logger.error(
                        "Non-modifiable workbench slot {} (backingSlot={}) returned mismatched stack {} while extracting {}x {}",
                        slot, viewHandler.getBackingSlot(slot), extracted, remaining, expectedSnapshot);
                break;
            }
            remaining -= extracted.getCount();
            if (onExtracted != null) {
                onExtracted.accept(extracted.getCount());
            }
        }
        return amount - remaining;
    }
}
