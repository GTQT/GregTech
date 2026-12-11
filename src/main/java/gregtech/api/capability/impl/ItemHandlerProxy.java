package gregtech.api.capability.impl;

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

    @Override
    public int getSlots() {
        return insertHandler.getSlots() + extractHandler.getSlots();
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot < 0) return ItemStack.EMPTY;
        int insertSlots = insertHandler.getSlots();
        if (slot < insertSlots) return insertHandler.getStackInSlot(slot);
        int extractSlot = slot - insertSlots;
        return extractSlot < extractHandler.getSlots() ? extractHandler.getStackInSlot(extractSlot) : ItemStack.EMPTY;
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        return slot >= 0 && slot < insertHandler.getSlots() ? insertHandler.insertItem(slot, stack, simulate) : stack;
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0) return ItemStack.EMPTY;
        int insertSlots = insertHandler.getSlots();
        if (slot < insertSlots) return ItemStack.EMPTY;
        int extractSlot = slot - insertSlots;
        return extractSlot < extractHandler.getSlots() ?
                extractHandler.extractItem(extractSlot, amount, simulate) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot < 0) return 0;
        int insertSlots = insertHandler.getSlots();
        if (slot < insertSlots) return insertHandler.getSlotLimit(slot);
        int extractSlot = slot - insertSlots;
        return extractSlot < extractHandler.getSlots() ? extractHandler.getSlotLimit(extractSlot) : 0;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return slot >= 0 && slot < insertHandler.getSlots() && insertHandler.isItemValid(slot, stack);
    }
}
