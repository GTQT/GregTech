package gregtech.api.transfer.item;

import gregtech.api.transfer.transaction.TransactionContext;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;

/**
 * Transactional item storage abstraction supporting snapshot-backed simulation, nested savepoints,
 * and atomic outer-transaction commit across heterogeneous {@link IItemHandler} backends.
 */
public interface TransactionalItemStorage {

    /** A handler with source-specific commit or rollback semantics. Each call starts a fresh overlay. */
    interface Provider extends IItemHandler {

        @NotNull TransactionalItemStorage transactionalStorage();
    }

    /**
     * @return total number of slots exposed by this storage
     */
    int getSlots();

    /**
     * Returns a copy of the stack in {@code slot} reflecting current in-transaction state.
     * Mutating the returned stack does not mutate this storage.
     */
    @NotNull
    ItemStack getStackInSlot(int slot);

    /**
     * @return maximum stack limit for {@code slot}, or {@code 0} if out of bounds
     */
    default int getSlotLimit(int slot) {
        return 64;
    }

    /**
     * Extracts up to {@code amount} items from {@code slot} within {@code transaction}.
     *
     * @return the extracted {@link ItemStack}, or {@link ItemStack#EMPTY} if nothing could be extracted
     */
    @NotNull
    ItemStack extract(int slot, int amount, @NotNull TransactionContext transaction);

    /**
     * Inserts {@code stack} into {@code slot} within {@code transaction} without mutating {@code stack}.
     * Follows Forge {@link IItemHandler#insertItem} convention by returning the un-inserted remainder.
     *
     * @return the remaining {@link ItemStack} that could not be inserted, or {@link ItemStack#EMPTY} if fully inserted
     */
    @NotNull
    ItemStack insert(int slot, @NotNull ItemStack stack, @NotNull TransactionContext transaction);

    /**
     * Drains any items that were extracted during a real-world commit attempt that subsequently rolled back
     * and could not be re-inserted into their backing handler.
     * Empty in normal operation and whenever rollback re-insertion succeeded completely.
     */
    @NotNull
    default List<ItemStack> drainRollbackOverflow() {
        return Collections.emptyList();
    }

    /**
     * Wraps {@code handler} into a {@link TransactionalItemStorage} by consulting
     * {@link TransactionalItemStorageRegistry}, recursively decomposing {@code ItemHandlerList} and
     * passthrough {@code ItemHandlerDelegate}, and falling back to {@link OverlayItemHandlerStorage}.
     */
    @NotNull
    static TransactionalItemStorage of(@NotNull IItemHandler handler) {
        return TransactionalItemStorageRegistry.wrap(handler);
    }
}
