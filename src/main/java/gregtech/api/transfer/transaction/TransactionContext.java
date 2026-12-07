package gregtech.api.transfer.transaction;

import org.jetbrains.annotations.NotNull;

/**
 * Context passed into transactional storage operations so participants can snapshot state and register
 * lifecycle callbacks without being able to commit or abort the caller's transaction.
 */
public interface TransactionContext {

    /**
     * Opens a new nested transaction inside this transaction.
     *
     * @return the newly opened nested {@link Transaction}
     * @throws IllegalStateException if this transaction is not the innermost open transaction on the current thread
     */
    @NotNull
    Transaction openNested();

    /**
     * @return the nesting depth of this transaction ({@code 0} for an outer transaction, {@code 1+} for nested ones)
     */
    int nestingDepth();

    /**
     * Returns an open transaction at the given nesting depth on the current thread.
     *
     * @param nestingDepth depth in {@code [0, currentDepth]}
     * @return the open transaction context at {@code nestingDepth}
     */
    @NotNull
    TransactionContext getOpenTransaction(int nestingDepth);

    /**
     * Registers a callback invoked when this transaction closes (committed or aborted).
     * Callbacks on the same transaction are invoked in reverse registration order (LIFO).
     */
    void addCloseCallback(@NotNull CloseCallback callback);

    /**
     * Registers a callback invoked once after the outermost transaction finishes closing.
     * Callbacks registered on a nested transaction are propagated to its parent on commit and discarded on abort.
     * Outer close callbacks are invoked in registration order (FIFO) after the outer transaction is popped.
     */
    void addOuterCloseCallback(@NotNull OuterCloseCallback callback);

    /**
     * Final outcome of a closed transaction.
     */
    enum Result {

        ABORTED,
        COMMITTED;

        public boolean wasAborted() {
            return this == ABORTED;
        }

        public boolean wasCommitted() {
            return this == COMMITTED;
        }
    }

    /**
     * Listener invoked when a specific transaction level closes.
     */
    @FunctionalInterface
    interface CloseCallback {

        void onClose(@NotNull TransactionContext transaction, @NotNull Result result);
    }

    /**
     * Listener invoked once after the outermost transaction closes.
     */
    @FunctionalInterface
    interface OuterCloseCallback {

        void onOuterClose(@NotNull Result result);
    }
}
