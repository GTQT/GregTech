package gregtech.api.transfer.transaction;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Thread-local stack-based transaction with nested savepoints, snapshot participants,
 * close callbacks, and exception-safe two-phase outer-commit verification/rollback.
 * <p>
 * Typical usage:
 * <pre>{@code
 * try (Transaction tx = Transaction.openOuter()) {
 *     // perform transactional storage operations with tx
 *     if (tx.tryCommit()) {
 *         // committed cleanly
 *     }
 * }
 * }</pre>
 * Leaving the {@code try}-with-resources block without committing automatically aborts and restores all snapshots.
 */
public final class Transaction implements TransactionContext, AutoCloseable {

    private static final ThreadLocal<TransactionManager> MANAGERS = ThreadLocal.withInitial(TransactionManager::new);

    private final TransactionManager manager;
    private final int nestingDepth;
    private @Nullable List<SnapshotParticipant<?>> participants;
    private @Nullable List<CloseCallback> closeCallbacks;
    private @Nullable List<OuterCloseCallback> outerCloseCallbacks;
    private boolean closed;
    private @Nullable Result result;

    private Transaction(@NotNull TransactionManager manager, int nestingDepth) {
        this.manager = manager;
        this.nestingDepth = nestingDepth;
    }

    /**
     * Opens a new outermost transaction on the current thread.
     *
     * @throws IllegalStateException if another transaction is already open on the current thread
     */
    @NotNull
    public static Transaction openOuter() {
        TransactionManager manager = MANAGERS.get();
        if (manager.lifecycleLocked) {
            throw new IllegalStateException("Cannot open a new transaction while a transaction is closing.");
        }
        if (manager.currentDepth >= 0) {
            throw new IllegalStateException(
                    "Cannot open an outer transaction while transaction at depth " + manager.currentDepth + " is open.");
        }
        return manager.push(0);
    }

    /**
     * Opens a nested transaction inside {@code maybeParent}, or an outer transaction if {@code maybeParent} is null.
     */
    @NotNull
    public static Transaction openNested(@Nullable TransactionContext maybeParent) {
        return maybeParent == null ? openOuter() : maybeParent.openNested();
    }

    /**
     * @return {@code true} if there is currently an open transaction on the calling thread
     */
    public static boolean isOpen() {
        return MANAGERS.get().currentDepth >= 0;
    }

    /**
     * @return the innermost currently open transaction on the calling thread, or {@code null} if none is open
     */
    @Nullable
    public static TransactionContext getCurrentUnsafe() {
        TransactionManager manager = MANAGERS.get();
        return manager.currentDepth >= 0 ? manager.stack.get(manager.currentDepth) : null;
    }

    /**
     * Validates that {@code transaction} is the currently active innermost open transaction on this thread.
     *
     * @throws IllegalStateException if the transaction is closed, belongs to another thread, is not innermost,
     *                               or is currently closing
     */
    public static void validateActive(@NotNull TransactionContext transaction) {
        requireActiveInternal(transaction);
    }

    @NotNull
    static Transaction requireActiveInternal(@NotNull TransactionContext transaction) {
        Objects.requireNonNull(transaction, "TransactionContext must not be null.");
        if (!(transaction instanceof Transaction)) {
            throw new IllegalArgumentException(
                    "Unsupported TransactionContext implementation: " + transaction.getClass());
        }
        Transaction tx = (Transaction) transaction;
        tx.validateActiveForMutation();
        return tx;
    }

    @NotNull
    @Override
    public Transaction openNested() {
        validateActiveForMutation();
        return manager.push(nestingDepth + 1);
    }

    @Override
    public int nestingDepth() {
        return nestingDepth;
    }

    @NotNull
    @Override
    public TransactionContext getOpenTransaction(int nestingDepth) {
        validateThread();
        if (nestingDepth < 0 || nestingDepth > manager.currentDepth) {
            throw new IndexOutOfBoundsException(
                    "No open transaction at depth " + nestingDepth + " (current depth: " + manager.currentDepth + ").");
        }
        return manager.stack.get(nestingDepth);
    }

    @Override
    public void addCloseCallback(@NotNull CloseCallback callback) {
        Objects.requireNonNull(callback, "CloseCallback must not be null.");
        validateThread();
        if (closed) {
            throw new IllegalStateException("Cannot add a close callback to a closed transaction.");
        }
        if (manager.lifecycleLocked) {
            if (!manager.inCloseCallbacks || nestingDepth >= manager.currentDepth) {
                throw new IllegalStateException(
                        "Cannot add a close callback to this transaction while lifecycle callbacks are running.");
            }
        } else if (nestingDepth > manager.currentDepth) {
            throw new IllegalStateException("Transaction at depth " + nestingDepth + " is not open.");
        }
        if (closeCallbacks == null) {
            closeCallbacks = new ArrayList<>(4);
        }
        closeCallbacks.add(callback);
    }

    @Override
    public void addOuterCloseCallback(@NotNull OuterCloseCallback callback) {
        Objects.requireNonNull(callback, "OuterCloseCallback must not be null.");
        validateThread();
        if (closed) {
            throw new IllegalStateException("Cannot add an outer close callback to a closed transaction.");
        }
        if (manager.lifecycleLocked) {
            if (!manager.inCloseCallbacks || nestingDepth > manager.currentDepth) {
                throw new IllegalStateException(
                        "Cannot add an outer close callback while final commit or snapshot restoration is running.");
            }
        } else if (nestingDepth > manager.currentDepth) {
            throw new IllegalStateException("Transaction at depth " + nestingDepth + " is not open.");
        }
        if (outerCloseCallbacks == null) {
            outerCloseCallbacks = new ArrayList<>(4);
        }
        outerCloseCallbacks.add(callback);
    }

    /**
     * Commits this transaction. For an outer transaction, if any participant fails real-world final commit,
     * all previously committed participants are rolled back and all snapshots are restored without throwing;
     * callers that need to branch on real-world commit success should use {@link #tryCommit()} or inspect
     * {@link #wasCommitted()}.
     */
    public void commit() {
        tryCommit();
    }

    /**
     * Attempts to commit this transaction.
     * <p>
     * For nested transactions, snapshots and outer close callbacks are propagated to the parent transaction
     * and {@code true} is returned. For outer transactions, phase 1 ({@link SnapshotParticipant#tryFinalExtractCommit()})
     * runs FIFO across all participants before phase 2 ({@link SnapshotParticipant#tryFinalCommit()}); if either phase
     * returns {@code false} or throws, every participant that ran phase 1 or phase 2 is rolled back in reverse order,
     * all depth-0 snapshots are restored, and all close / outer close callbacks are invoked with {@link Result#ABORTED}.
     *
     * @return {@code true} if the transaction committed, {@code false} if outer final commit failed and rolled back
     */
    public boolean tryCommit() {
        validateActiveForMutation();
        if (nestingDepth > 0) {
            commitNestedInternal();
            return true;
        }
        return commitOuterInternal();
    }

    /**
     * Aborts this transaction and restores all snapshots captured at this nesting depth.
     */
    public void abort() {
        validateActiveForMutation();
        abortInternal();
    }

    /**
     * Aborts this transaction if it has not already been committed or aborted.
     *
     * @throws IllegalStateException if child nested transactions were left open when closing this transaction
     */
    @Override
    public void close() {
        validateThread();
        if (closed) {
            return;
        }
        if (manager.lifecycleLocked) {
            throw new IllegalStateException("Cannot close a transaction while another lifecycle operation is running.");
        }
        if (manager.currentDepth != nestingDepth) {
            Throwable primary = null;
            while (manager.currentDepth >= nestingDepth) {
                try {
                    manager.stack.get(manager.currentDepth).abortInternal();
                } catch (Throwable t) {
                    primary = accumulateThrowable(primary, t);
                }
            }
            IllegalStateException leaked = new IllegalStateException("Transaction at depth " + nestingDepth +
                    " was closed while nested child transactions were still open.");
            if (primary != null) {
                leaked.addSuppressed(primary);
            }
            throw leaked;
        }
        abortInternal();
    }

    public boolean isClosed() {
        return closed;
    }

    @Nullable
    public Result getResult() {
        return result;
    }

    public boolean wasCommitted() {
        return result == Result.COMMITTED;
    }

    public boolean wasAborted() {
        return result == Result.ABORTED;
    }

    void registerParticipant(@NotNull SnapshotParticipant<?> participant) {
        if (participants == null) {
            participants = new ArrayList<>(4);
        }
        participants.add(participant);
    }

    private void addAllOuterCloseCallbacks(@NotNull List<OuterCloseCallback> callbacks) {
        if (outerCloseCallbacks == null) {
            outerCloseCallbacks = new ArrayList<>(callbacks.size());
        }
        outerCloseCallbacks.addAll(callbacks);
    }

    private void commitNestedInternal() {
        Transaction parent = manager.stack.get(nestingDepth - 1);
        manager.lifecycleLocked = true;
        Throwable primary = null;
        try {
            if (participants != null) {
                for (int i = 0; i < participants.size(); i++) {
                    SnapshotParticipant<?> participant = participants.get(i);
                    try {
                        if (participant.commitNestedLevel(nestingDepth)) {
                            parent.registerParticipant(participant);
                        }
                    } catch (Throwable t) {
                        primary = accumulateThrowable(primary, t);
                    }
                }
                participants.clear();
            }

            manager.inCloseCallbacks = true;
            try {
                primary = invokeCloseCallbacksSafe(Result.COMMITTED, primary);
            } finally {
                manager.inCloseCallbacks = false;
            }

            if (outerCloseCallbacks != null && !outerCloseCallbacks.isEmpty()) {
                parent.addAllOuterCloseCallbacks(outerCloseCallbacks);
                outerCloseCallbacks.clear();
            }
        } finally {
            finishPop(Result.COMMITTED);
            manager.inCloseCallbacks = false;
            manager.lifecycleLocked = false;
        }
        if (primary != null) {
            rethrow(primary);
        }
    }

    private boolean commitOuterInternal() {
        manager.lifecycleLocked = true;
        Throwable primary = null;
        List<OuterCloseCallback> outerCallbacksToRun = null;
        Result finalResult = Result.COMMITTED;
        try {
            int phase1Completed = 0;
            int phase1ThrowIdx = -1;
            int[] phase2Order = null;
            int phase2Completed = 0;
            int phase2ThrowIdx = -1;
            boolean allSucceeded = true;

            if (participants != null) {
                for (int i = -1; allSucceeded && i < participants.size(); i++) {
                    try {
                        if (i < 0) {
                            if (countOpaqueWrites(participants) > 1) {
                                allSucceeded = false;
                                break;
                            }
                        } else if (participants.get(i).invokeTryFinalExtractCommit()) {
                            phase1Completed++;
                        } else {
                            allSucceeded = false;
                            break;
                        }
                    } catch (Throwable t) {
                        primary = accumulateThrowable(primary, t);
                        allSucceeded = false;
                        phase1ThrowIdx = i;
                        break;
                    }
                }

                if (allSucceeded) {
                    for (int i = -1; i < participants.size(); i++) {
                        try {
                            if (i < 0) {
                                phase2Order = orderPhase2Participants(participants);
                                if (phase2Order == null) {
                                    allSucceeded = false;
                                    break;
                                }
                            } else if (participants.get(phase2Order[i]).invokeTryFinalCommit()) {
                                phase2Completed++;
                            } else {
                                allSucceeded = false;
                                break;
                            }
                        } catch (Throwable t) {
                            primary = accumulateThrowable(primary, t);
                            allSucceeded = false;
                            phase2ThrowIdx = i;
                            break;
                        }
                    }
                }

                if (!allSucceeded) {
                    finalResult = Result.ABORTED;
                    int[] rollbackOrder = buildRollbackOrder(participants, phase1Completed, phase1ThrowIdx,
                            phase2Order, phase2Completed, phase2ThrowIdx);
                    for (int j = 0; j < rollbackOrder.length; j++) {
                        SnapshotParticipant<?> participant = participants.get(rollbackOrder[j]);
                        if (participant != null) {
                            try {
                                participant.invokeRollbackFinalCommit();
                            } catch (Throwable t) {
                                primary = accumulateThrowable(primary, t);
                            }
                        }
                    }
                    for (int j = participants.size() - 1; j >= 0; j--) {
                        try {
                            participants.get(j).abortLevel(0);
                        } catch (Throwable t) {
                            primary = accumulateThrowable(primary, t);
                        }
                    }
                } else {
                    for (int i = 0; i < participants.size(); i++) {
                        try {
                            participants.get(i).releaseOuterSnapshot();
                        } catch (Throwable t) {
                            primary = accumulateThrowable(primary, t);
                        }
                    }
                }
                participants.clear();
            }

            manager.inCloseCallbacks = true;
            try {
                primary = invokeCloseCallbacksSafe(finalResult, primary);
            } finally {
                manager.inCloseCallbacks = false;
            }

            if (outerCloseCallbacks != null && !outerCloseCallbacks.isEmpty()) {
                outerCallbacksToRun = new ArrayList<>(outerCloseCallbacks);
                outerCloseCallbacks.clear();
            }
        } finally {
            finishPop(finalResult);
            manager.inCloseCallbacks = false;
            manager.lifecycleLocked = false;
        }

        primary = invokeOuterCloseCallbacksSafe(outerCallbacksToRun, finalResult, primary);
        if (primary != null) {
            rethrow(primary);
        }
        return finalResult == Result.COMMITTED;
    }

    private void abortInternal() {
        manager.lifecycleLocked = true;
        Throwable primary = null;
        List<OuterCloseCallback> outerCallbacksToRun = null;
        try {
            if (participants != null) {
                for (int i = participants.size() - 1; i >= 0; i--) {
                    try {
                        participants.get(i).abortLevel(nestingDepth);
                    } catch (Throwable t) {
                        primary = accumulateThrowable(primary, t);
                    }
                }
                participants.clear();
            }

            manager.inCloseCallbacks = true;
            try {
                primary = invokeCloseCallbacksSafe(Result.ABORTED, primary);
            } finally {
                manager.inCloseCallbacks = false;
            }

            if (nestingDepth == 0 && outerCloseCallbacks != null && !outerCloseCallbacks.isEmpty()) {
                outerCallbacksToRun = new ArrayList<>(outerCloseCallbacks);
            }
            if (outerCloseCallbacks != null) {
                outerCloseCallbacks.clear();
            }
        } finally {
            finishPop(Result.ABORTED);
            manager.inCloseCallbacks = false;
            manager.lifecycleLocked = false;
        }

        primary = invokeOuterCloseCallbacksSafe(outerCallbacksToRun, Result.ABORTED, primary);
        if (primary != null) {
            rethrow(primary);
        }
    }

    @Nullable
    private Throwable invokeCloseCallbacksSafe(@NotNull Result closeResult, @Nullable Throwable primary) {
        if (closeCallbacks == null || closeCallbacks.isEmpty()) {
            return primary;
        }
        for (int i = closeCallbacks.size() - 1; i >= 0; i--) {
            try {
                closeCallbacks.get(i).onClose(this, closeResult);
            } catch (Throwable t) {
                primary = accumulateThrowable(primary, t);
            }
        }
        closeCallbacks.clear();
        return primary;
    }

    @Nullable
    private static Throwable invokeOuterCloseCallbacksSafe(@Nullable List<OuterCloseCallback> callbacks,
                                                           @NotNull Result finalResult,
                                                           @Nullable Throwable primary) {
        if (callbacks == null || callbacks.isEmpty()) {
            return primary;
        }
        for (int i = 0; i < callbacks.size(); i++) {
            try {
                callbacks.get(i).onOuterClose(finalResult);
            } catch (Throwable t) {
                primary = accumulateThrowable(primary, t);
            }
        }
        return primary;
    }

    private static int countOpaqueWrites(@NotNull List<SnapshotParticipant<?>> participants) {
        int total = 0;
        for (int i = 0; i < participants.size(); i++) {
            int opaque = participants.get(i).invokeCountOpaqueFinalWrites();
            if (opaque > 1 - total) {
                return 2;
            }
            total += opaque;
        }
        return total;
    }

    @Nullable
    private static int[] orderPhase2Participants(@NotNull List<SnapshotParticipant<?>> participants) {
        int count = participants.size();
        int[] opaqueCounts = new int[count];
        int totalOpaque = 0;
        for (int i = 0; i < count; i++) {
            int opaque = participants.get(i).invokeCountOpaqueFinalWrites();
            if (opaque > 1 - totalOpaque) {
                return null;
            }
            opaqueCounts[i] = opaque;
            totalOpaque += opaque;
        }
        int[] order = new int[count];
        int cursor = 0;
        for (int i = 0; i < count; i++) {
            if (opaqueCounts[i] == 0) {
                order[cursor++] = i;
            }
        }
        for (int i = 0; i < count; i++) {
            if (opaqueCounts[i] > 0) {
                order[cursor++] = i;
            }
        }
        return order;
    }

    @NotNull
    private static int[] buildRollbackOrder(@NotNull List<SnapshotParticipant<?>> participants,
                                            int phase1Completed, int phase1ThrowIdx,
                                            @Nullable int[] phase2Order, int phase2Completed, int phase2ThrowIdx) {
        int count = participants.size();
        boolean[] scheduled = new boolean[count];
        int[] order = new int[count];
        int cursor = 0;
        if (phase2Order != null) {
            for (int k = count - 1; k >= 0; k--) {
                if (k < phase2Completed || k == phase2ThrowIdx) {
                    int idx = phase2Order[k];
                    scheduled[idx] = true;
                    order[cursor++] = idx;
                }
            }
        }
        for (int j = count - 1; j >= 0; j--) {
            if (!scheduled[j]
                    && (j < phase1Completed || j == phase1ThrowIdx)
                    && participants.get(j).didCustomExtractCommit()) {
                scheduled[j] = true;
                order[cursor++] = j;
            }
        }
        return cursor == count ? order : Arrays.copyOf(order, cursor);
    }

    private void finishPop(@NotNull Result finalResult) {
        if (!closed) {
            this.closed = true;
            this.result = finalResult;
            if (manager.currentDepth == nestingDepth) {
                manager.pop(nestingDepth);
            }
        }
    }

    @NotNull
    private static Throwable accumulateThrowable(@Nullable Throwable primary, @NotNull Throwable secondary) {
        if (primary == null) {
            return secondary;
        }
        primary.addSuppressed(secondary);
        return primary;
    }

    private static void rethrow(@NotNull Throwable throwable) {
        if (throwable instanceof RuntimeException) {
            throw (RuntimeException) throwable;
        }
        if (throwable instanceof Error) {
            throw (Error) throwable;
        }
        throw new IllegalStateException("Unexpected checked throwable during transaction lifecycle", throwable);
    }

    private void validateThread() {
        if (Thread.currentThread() != manager.thread) {
            throw new IllegalStateException("Transaction accessed from wrong thread: expected " +
                    manager.thread.getName() + ", got " + Thread.currentThread().getName() + ".");
        }
    }

    private void validateActiveForMutation() {
        validateThread();
        if (closed) {
            throw new IllegalStateException("Transaction at depth " + nestingDepth + " is already closed.");
        }
        if (manager.lifecycleLocked) {
            throw new IllegalStateException("Cannot perform transaction operations while a transaction is closing.");
        }
        if (manager.currentDepth != nestingDepth) {
            throw new IllegalStateException("Transaction at depth " + nestingDepth +
                    " is not the active innermost transaction (current depth: " + manager.currentDepth + ").");
        }
    }

    private static final class TransactionManager {

        final Thread thread = Thread.currentThread();
        final List<Transaction> stack = new ArrayList<>(4);
        int currentDepth = -1;
        boolean lifecycleLocked;
        boolean inCloseCallbacks;

        @NotNull
        Transaction push(int depth) {
            Transaction tx = new Transaction(this, depth);
            stack.add(tx);
            currentDepth = depth;
            return tx;
        }

        void pop(int expectedDepth) {
            if (currentDepth != expectedDepth || stack.size() != expectedDepth + 1) {
                throw new IllegalStateException("Corrupted transaction stack at depth " + expectedDepth + ".");
            }
            stack.remove(expectedDepth);
            currentDepth = expectedDepth - 1;
        }
    }
}
