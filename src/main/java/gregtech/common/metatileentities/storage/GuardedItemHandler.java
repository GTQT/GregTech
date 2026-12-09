package gregtech.common.metatileentities.storage;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class GuardedItemHandler implements IItemHandler {

    private final BooleanSupplier active;
    private final Supplier<IItemHandler> delegateSupplier;

    GuardedItemHandler(@NotNull BooleanSupplier active,
                       @NotNull Supplier<IItemHandler> delegateSupplier) {
        this.active = active;
        this.delegateSupplier = delegateSupplier;
    }

    @Override
    public int getSlots() {
        return active.getAsBoolean() ? delegateSupplier.get().getSlots() : 0;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        if (!active.getAsBoolean()) return ItemStack.EMPTY;
        IItemHandler delegate = delegateSupplier.get();
        return slot >= 0 && slot < delegate.getSlots() ? delegate.getStackInSlot(slot) : ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (!active.getAsBoolean()) return stack;
        IItemHandler delegate = delegateSupplier.get();
        return slot >= 0 && slot < delegate.getSlots() ? delegate.insertItem(slot, stack, simulate) : stack;
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (!active.getAsBoolean()) return ItemStack.EMPTY;
        IItemHandler delegate = delegateSupplier.get();
        return slot >= 0 && slot < delegate.getSlots() ? delegate.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (!active.getAsBoolean()) return 0;
        IItemHandler delegate = delegateSupplier.get();
        return slot >= 0 && slot < delegate.getSlots() ? delegate.getSlotLimit(slot) : 0;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        if (!active.getAsBoolean()) return false;
        IItemHandler delegate = delegateSupplier.get();
        return slot >= 0 && slot < delegate.getSlots() && delegate.isItemValid(slot, stack);
    }
}
