package gregtech.api.capability.impl;

import gregtech.api.util.GTTransferUtils;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;

public class ItemHandlerProxy implements IItemHandler {

    private final IItemHandler insertHandler;
    private final IItemHandler extractHandler;

    public ItemHandlerProxy(IItemHandler insertHandler, IItemHandler extractHandler) {
        this.insertHandler = insertHandler;
        this.extractHandler = extractHandler;
    }

    public IItemHandler getInsertHandler() {
        return insertHandler;
    }

    public IItemHandler getExtractHandler() {
        return extractHandler;
    }

    protected boolean supportsExtractSlotReturn() {
        return getClass() == ItemHandlerProxy.class;
    }

    @NotNull
    public ItemStack returnExtractedItem(int slot, @NotNull ItemStack stack) {
        return returnExtractedItem(slot, stack, 0, true);
    }

    @NotNull
    public ItemStack returnExtractedItem(int slot, @NotNull ItemStack stack, int depth) {
        return returnExtractedItem(slot, stack, depth, true);
    }

    @NotNull
    public ItemStack returnExtractedItem(int slot, @NotNull ItemStack stack, int depth,
                                         boolean allowCrossSlotFallback) {
        return returnExtractedItem(slot, stack, depth, allowCrossSlotFallback, true);
    }

    @NotNull
    public ItemStack returnExtractedItem(int slot, @NotNull ItemStack stack, int depth,
                                         boolean allowCrossSlotFallback, boolean allowFilterUnwrap) {
        if (stack.isEmpty() || slot < 0 || depth >= 8 || !supportsExtractSlotReturn() ||
                insertHandler == null || extractHandler == null) {
            return stack;
        }
        int insertSlots = insertHandler.getSlots();
        if (slot < insertSlots) {
            return stack;
        }
        int extractSlot = slot - insertSlots;
        if (extractSlot >= extractHandler.getSlots()) {
            return stack;
        }
        return GTTransferUtils.tryReturnItemsToSource(extractHandler, extractSlot, stack, depth + 1,
                allowCrossSlotFallback, allowFilterUnwrap);
    }

    @Override
    public int getSlots() {
        int insertSlots = insertHandler == null ? 0 : Math.max(0, insertHandler.getSlots());
        int extractSlots = extractHandler == null ? 0 : Math.max(0, extractHandler.getSlots());
        long total = (long) insertSlots + extractSlots;
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot < 0) return ItemStack.EMPTY;
        int insertSlots = insertHandler == null ? 0 : Math.max(0, insertHandler.getSlots());
        if (slot < insertSlots) return insertHandler.getStackInSlot(slot);
        int extractSlot = slot - insertSlots;
        return extractHandler != null && extractSlot < extractHandler.getSlots() ?
                extractHandler.getStackInSlot(extractSlot) : ItemStack.EMPTY;
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        return insertHandler != null && slot >= 0 && slot < insertHandler.getSlots() ?
                insertHandler.insertItem(slot, stack, simulate) : stack;
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0) return ItemStack.EMPTY;
        int insertSlots = insertHandler == null ? 0 : Math.max(0, insertHandler.getSlots());
        if (slot < insertSlots) return ItemStack.EMPTY;
        int extractSlot = slot - insertSlots;
        return extractHandler != null && extractSlot < extractHandler.getSlots() ?
                extractHandler.extractItem(extractSlot, amount, simulate) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot < 0) return 0;
        int insertSlots = insertHandler == null ? 0 : Math.max(0, insertHandler.getSlots());
        if (slot < insertSlots) return insertHandler.getSlotLimit(slot);
        int extractSlot = slot - insertSlots;
        return extractHandler != null && extractSlot < extractHandler.getSlots() ?
                extractHandler.getSlotLimit(extractSlot) : 0;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return insertHandler != null && slot >= 0 && slot < insertHandler.getSlots() &&
                insertHandler.isItemValid(slot, stack);
    }
}
