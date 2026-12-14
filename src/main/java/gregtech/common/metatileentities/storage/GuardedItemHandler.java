package gregtech.common.metatileentities.storage;

import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerList;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class GuardedItemHandler implements IItemHandler, ISlotModifiableHandler {

    private final BooleanSupplier active;
    private final Supplier<IItemHandler> delegateSupplier;
    private Object networkLayout;
    private Object accessIdentity;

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

    @Nullable
    private IItemHandler resolve() {
        return active.getAsBoolean() ? delegateSupplier.get() : null;
    }

    boolean visitMembers(BiConsumer<Object, QuantumWorkbenchInventory.Member> visitor) {
        if (!(resolve() instanceof QuantumWorkbenchInventory.Network network)) return false;
        Object identity = accessIdentity(network);
        for (QuantumWorkbenchInventory.Member member : network.members) visitor.accept(identity, member);
        return true;
    }

    @Nullable
    Object activeLayout() {
        return resolve() instanceof QuantumWorkbenchInventory.Network network ? accessIdentity(network) : null;
    }

    // A newly installed cover can revoke a cached entrance even if the network itself did not change.
    void invalidateWorkbenchRoutes() {
        networkLayout = null;
    }

    private Object accessIdentity(QuantumWorkbenchInventory.Network network) {
        if (networkLayout != network.layout) {
            networkLayout = network.layout;
            accessIdentity = new Object();
        }
        return accessIdentity;
    }

    @Override
    public boolean isSlotModifiable(int slot) {
        return false;
    }

    @Override
    public boolean isSlotInsertReversible(int slot) {
        IItemHandler current = resolve();
        return current != null && ItemHandlerList.isSlotInsertReversible(current, slot);
    }

    @Override
    public int checkEmptiedSlotValidity(int slot, @NotNull ItemStack stack) {
        return 0;
    }
}
