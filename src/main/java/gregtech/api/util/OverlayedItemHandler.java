package gregtech.api.util;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;

public class OverlayedItemHandler {

    private final OverlayedItemHandlerSlot[] originalSlots;
    private final OverlayedItemHandlerSlot[] slots;
    private final IItemHandler overlayedHandler;

    public OverlayedItemHandler(@NotNull IItemHandler toOverlay) {
        this.slots = new OverlayedItemHandlerSlot[toOverlay.getSlots()];
        this.originalSlots = new OverlayedItemHandlerSlot[toOverlay.getSlots()];
        this.overlayedHandler = toOverlay;
    }

    /**
     * Resets the {slots} array to the state when the handler was
     * first mirrored
     */
    public void reset() {
        for (int i = 0; i < this.originalSlots.length; i++) {
            if (this.originalSlots[i] != null) {
                this.slots[i] = this.originalSlots[i].copy();
            }
        }
    }

    public int getSlots() {
        return overlayedHandler.getSlots();
    }

    /**
     * Populates the {@code originalSlots} and {@code slots}arrays with the current state of the inventory.
     *
     * @param slot the slot to populate
     */

    private void initSlot(int slot) {
        if (this.originalSlots[slot] == null) {
            ItemStack stackToMirror = overlayedHandler.getStackInSlot(slot);
            int slotLimit = overlayedHandler.getSlotLimit(slot);
            this.originalSlots[slot] = new OverlayedItemHandlerSlot(stackToMirror, slotLimit);
            this.slots[slot] = new OverlayedItemHandlerSlot(stackToMirror, slotLimit);
        }
    }

    public int insertStackedItemStack(@NotNull ItemStack stack, int amountToInsert) {
        if (amountToInsert <= 0 || stack.isEmpty()) return amountToInsert;
        // Match GTTransferUtils.insertItem: merge before taking an empty slot needed by a different output.
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < slots.length; i++) {
                initSlot(i);
                OverlayedItemHandlerSlot slot = slots[i];
                ItemStack existing = slot.getItemStack();
                if (existing.isEmpty() != (pass == 1)) continue;
                if (!existing.isEmpty() && !ItemStackHashStrategy.comparingAllButCount().equals(existing, stack)) {
                    continue;
                }
                if (!overlayedHandler.isItemValid(i, stack)) continue;
                int slotCapacity = resolveEffectiveSlotLimit(i, slot, stack);
                int space = slotCapacity - slot.getCount();
                if (space <= 0) continue;
                int inserted = Math.min(space, amountToInsert);
                if (existing.isEmpty()) slot.setItemStack(stack.copy());
                slot.setCount(slot.getCount() + inserted);
                amountToInsert -= inserted;
                if (amountToInsert == 0) return 0;
            }
        }
        return amountToInsert;
    }

    private int resolveEffectiveSlotLimit(int slotIndex, @NotNull OverlayedItemHandlerSlot slot,
                                          @NotNull ItemStack stack) {
        int rawLimit = Math.max(0, slot.getSlotLimit());
        if (rawLimit <= 0) {
            return 0;
        }
        if (stack.getMaxStackSize() <= 1) {
            return Math.min(rawLimit, 1);
        }
        int origCount = slot.getOriginalCount();
        if (origCount >= rawLimit) {
            return rawLimit;
        }
        int probeCount = rawLimit - origCount;
        ItemStack simRemaining = overlayedHandler.insertItem(slotIndex, GTUtility.copy(probeCount, stack), true);
        int accepted = Math.max(0, probeCount - simRemaining.getCount());
        return origCount + accepted;
    }

    private static class OverlayedItemHandlerSlot {

        private ItemStack itemStack = ItemStack.EMPTY;
        private int count = 0;
        private final int originalCount;
        private final int slotLimit;

        protected OverlayedItemHandlerSlot(@NotNull ItemStack stackToMirror, int slotLimit) {
            if (!stackToMirror.isEmpty()) {
                this.itemStack = stackToMirror.copy();
                this.count = stackToMirror.getCount();
                this.originalCount = this.count;
            } else {
                this.originalCount = 0;
            }
            this.slotLimit = slotLimit;
        }

        protected OverlayedItemHandlerSlot(@NotNull ItemStack itemStack, int slotLimit, int count, int originalCount) {
            this.itemStack = itemStack;
            this.count = count;
            this.slotLimit = slotLimit;
            this.originalCount = originalCount;
        }

        public int getSlotLimit() {
            return slotLimit;
        }

        public int getOriginalCount() {
            return originalCount;
        }

        public int getCount() {
            return count;
        }

        /**
         * Storage of this ItemStack elsewhere will require copying it
         * 
         * @return the stored ItemStack
         */
        @NotNull
        public ItemStack getItemStack() {
            return this.itemStack;
        }

        public void setItemStack(@NotNull ItemStack itemStack) {
            if (!ItemStackHashStrategy.comparingAllButCount().equals(this.itemStack, itemStack)) {
                this.itemStack = itemStack;
            }
        }

        public void setCount(int count) {
            this.count = count;
        }

        @NotNull
        OverlayedItemHandlerSlot copy() {
            return new OverlayedItemHandlerSlot(this.itemStack, this.slotLimit, this.count, this.originalCount);
        }
    }
}
