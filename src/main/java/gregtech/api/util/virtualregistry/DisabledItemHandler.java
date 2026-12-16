package gregtech.api.util.virtualregistry;

import gregtech.api.capability.ISlotModifiableHandler;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;

public final class DisabledItemHandler implements IItemHandlerModifiable, ISlotModifiableHandler {

    public static final DisabledItemHandler INSTANCE = new DisabledItemHandler();

    private DisabledItemHandler() {}

    @Override
    public int getSlots() {
        return VirtualChest.DEFAULT_SIZE;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        return stack;
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 0;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return false;
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {}

    @Override
    public boolean isSlotModifiable(int slot) {
        return false;
    }

    @Override
    public boolean isSlotInsertReversible(int slot) {
        return false;
    }
}
