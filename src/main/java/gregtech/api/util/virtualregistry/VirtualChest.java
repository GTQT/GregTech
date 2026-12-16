package gregtech.api.util.virtualregistry;

import gregtech.api.capability.ISlotModifiableHandler;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;

public class VirtualChest extends VirtualEntry implements IItemHandlerModifiable, ISlotModifiableHandler {

    public static final int DEFAULT_SIZE = 9;

    private final ItemStackHandler handler;
    private boolean loading;

    public VirtualChest() {
        this(DEFAULT_SIZE);
    }

    public VirtualChest(int size) {
        this.handler = new ItemStackHandler(size) {

            @Override
            protected void onContentsChanged(int slot) {
                super.onContentsChanged(slot);
                if (!loading) {
                    notifyContentChanged();
                }
            }
        };
    }

    @Override
    public EntryTypes<VirtualChest> getType() {
        return EntryTypes.ENDER_ITEM;
    }

    @Override
    public int getSlots() {
        return handler.getSlots();
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        if (isInvalidated()) return ItemStack.EMPTY;
        return handler.getStackInSlot(slot);
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (isInvalidated()) return stack;
        return handler.insertItem(slot, stack, simulate);
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (isInvalidated()) return ItemStack.EMPTY;
        return handler.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        if (isInvalidated()) return 0;
        return handler.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        if (isInvalidated()) return false;
        return handler.isItemValid(slot, stack);
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (isInvalidated()) return;
        handler.setStackInSlot(slot, stack);
    }

    @Override
    public boolean isSlotModifiable(int slot) {
        return !isInvalidated() && slot >= 0 && slot < handler.getSlots();
    }

    @Override
    public boolean isSlotInsertReversible(int slot) {
        return isSlotModifiable(slot);
    }

    @Override
    public boolean isEmpty() {
        if (isInvalidated()) return true;
        for (int i = 0; i < handler.getSlots(); i++) {
            if (!handler.getStackInSlot(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public @NotNull ItemStack getFirstNonEmptyStack() {
        if (isInvalidated()) return ItemStack.EMPTY;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public int getOccupiedSlotCount() {
        if (isInvalidated()) return 0;
        int occupied = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            if (!handler.getStackInSlot(i).isEmpty()) {
                occupied++;
            }
        }
        return occupied;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = super.serializeNBT();
        tag.setTag("handler", this.handler.serializeNBT());
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        if (isInvalidated()) return;
        this.loading = true;
        try {
            this.handler.deserializeNBT(nbt.getCompoundTag("handler"));
            super.deserializeNBT(nbt);
        } finally {
            this.loading = false;
        }
    }
}
