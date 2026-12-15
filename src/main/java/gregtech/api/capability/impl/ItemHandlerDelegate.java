package gregtech.api.capability.impl;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ItemHandlerDelegate implements IItemHandler {

    private static final int MAX_TRANSPARENT_DEPTH = 16;

    /** A filter that changes permissions only, preserving every underlying slot and its index. */
    public interface SlotPreservingFilter {}

    public interface RebindableFilter extends SlotPreservingFilter {

        @NotNull
        IItemHandler rebind(@NotNull IItemHandler delegate);
    }

    public final IItemHandler delegate;

    public ItemHandlerDelegate(IItemHandler delegate) {
        this.delegate = delegate;
    }

    @Override
    public int getSlots() {
        return delegate.getSlots();
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return delegate.getStackInSlot(slot);
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        return delegate.insertItem(slot, stack, simulate);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return delegate.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return delegate.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return delegate.isItemValid(slot, stack);
    }

    private static boolean isTransparentWrapper(@NotNull IItemHandler handler) {
        return handler instanceof ItemHandlerDelegate &&
                (handler instanceof SlotPreservingFilter || handler.getClass() == ItemHandlerDelegate.class);
    }

    @Nullable
    public static IItemHandler unwrapTransparent(@NotNull IItemHandler handler) {
        IItemHandler current = handler;
        for (int depth = 0; isTransparentWrapper(current); depth++) {
            if (depth >= MAX_TRANSPARENT_DEPTH) {
                return null;
            }
            IItemHandler next = ((ItemHandlerDelegate) current).delegate;
            if (next == null || next == current) {
                return null;
            }
            current = next;
        }
        return current;
    }

    @Nullable
    public static IItemHandler rebindTransparent(@NotNull IItemHandler wrapperChain, @NotNull IItemHandler newLeaf) {
        return rebindTransparent(wrapperChain, newLeaf, 0);
    }

    @Nullable
    private static IItemHandler rebindTransparent(@NotNull IItemHandler current, @NotNull IItemHandler newLeaf,
                                                  int depth) {
        if (!isTransparentWrapper(current)) {
            return current instanceof SlotPreservingFilter ? null : newLeaf;
        }
        if (depth >= MAX_TRANSPARENT_DEPTH) {
            return null;
        }
        IItemHandler next = ((ItemHandlerDelegate) current).delegate;
        if (next == null || next == current) {
            return null;
        }
        if (current instanceof RebindableFilter rebindable) {
            IItemHandler rebuilt = rebindTransparent(next, newLeaf, depth + 1);
            return rebuilt == null ? null : rebindable.rebind(rebuilt);
        }
        if (current.getClass() == ItemHandlerDelegate.class) {
            IItemHandler rebuilt = rebindTransparent(next, newLeaf, depth + 1);
            return rebuilt == null ? null : new ItemHandlerDelegate(rebuilt);
        }
        return null;
    }
}
