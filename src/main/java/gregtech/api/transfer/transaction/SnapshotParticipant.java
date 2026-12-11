package gregtech.api.transfer.transaction;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Base class for stateful participants that support rollback and nested savepoints within a {@link Transaction}.
 * <p>
 * Subclasses MUST call {@link #updateSnapshots(TransactionContext)} before mutating any state tracked by
 * {@link #createSnapshot()} / {@link #readSnapshot(Object)}.
 * <p>
 * Outermost commit runs in two FIFO phases across all participants:
 * <ol>
 * <li>{@link #tryFinalExtractCommit()} — participants with real-world extractions execute them first so every
 * extraction succeeds before any insert-only handler receives insertions.</li>
 * <li>{@link #tryFinalCommit()} — participants execute real-world insertions or single-phase commits (defaults to
 * {@link #onFinalCommit()}).</li>
 * </ol>
 * If either phase fails or throws, {@link #rollbackFinalCommit()} runs in reverse (LIFO) order on every participant
 * that committed (or threw) in either phase before depth-0 snapshots are restored.
 *
 * @param <T> non-null snapshot type capturing participant state at a transaction nesting depth
 */
public abstract class SnapshotParticipant<T> {

    private final List<T> snapshots = new ArrayList<>();
    private boolean defaultExtractCommit;

    /**
     * Captures the current participant state into a non-null snapshot.
     */
    @NotNull
    protected abstract T createSnapshot();

    /**
     * Restores the participant state from a previously captured snapshot.
     */
    protected abstract void readSnapshot(@NotNull T snapshot);

    /**
     * Called once when the outermost transaction commits successfully.
     * Override this (or {@link #tryFinalExtractCommit()} / {@link #tryFinalCommit()} for fallible external-handler
     * commits) to flush side effects or mutate real-world state after simulation succeeds.
     */
    protected void onFinalCommit() {}

    /**
     * Phase 1 of outermost commit: called in FIFO order across all participants BEFORE any participant's
     * {@link #tryFinalCommit()} runs. Override to replay real-world extractions ahead of insertions.
     *
     * @return {@code true} if extraction commit succeeded, {@code false} after reverting own partial changes
     */
    protected boolean tryFinalExtractCommit() {
        defaultExtractCommit = true;
        return true;
    }

    /**
     * Phase 2 of outermost commit: called in FIFO order after every participant's {@link #tryFinalExtractCommit()}
     * succeeded. Defaults to calling {@link #onFinalCommit()} and returning {@code true}.
     *
     * @return {@code true} if real-world commit succeeded, {@code false} to abort and roll back the outer transaction
     */
    protected boolean tryFinalCommit() {
        onFinalCommit();
        return true;
    }

    /**
     * Called in reverse commit order if a participant fails or throws in {@link #tryFinalExtractCommit()} or
     * {@link #tryFinalCommit()}. Subclasses that mutate external state should undo committed insertions first
     * and committed extractions second, and make repeated calls idempotent.
     */
    protected void rollbackFinalCommit() {}

    protected int countOpaqueFinalWrites() {
        return 0;
    }

    /**
     * Called once for every snapshot created by {@link #createSnapshot()} when it is no longer needed
     * (after rollback restoration, nested commit discard, or outer commit completion).
     */
    protected void releaseSnapshot(@NotNull T snapshot) {}

    /**
     * @return {@code true} if this participant currently holds a snapshot at the given nesting depth
     */
    protected final boolean hasSnapshotAt(int depth) {
        return depth >= 0 && depth < snapshots.size() && snapshots.get(depth) != null;
    }

    /**
     * Ensures a snapshot has been captured for the current nesting depth of {@code transaction}.
     * Must be called before mutating state within a transaction.
     */
    public void updateSnapshots(@NotNull TransactionContext transaction) {
        Transaction tx = Transaction.requireActiveInternal(transaction);
        int depth = tx.nestingDepth();
        while (snapshots.size() <= depth) {
            snapshots.add(null);
        }
        if (snapshots.get(depth) == null) {
            T snapshot = createSnapshot();
            Objects.requireNonNull(snapshot, "Snapshot created by " + getClass().getName() + " must not be null.");
            snapshots.set(depth, snapshot);
            tx.registerParticipant(this);
        }
    }

    boolean commitNestedLevel(int depth) {
        T snapshot = snapshots.set(depth, null);
        if (snapshot == null) {
            return false;
        }
        if (snapshots.get(depth - 1) == null) {
            snapshots.set(depth - 1, snapshot);
            return true;
        }
        releaseSnapshot(snapshot);
        return false;
    }

    void abortLevel(int depth) {
        T snapshot = snapshots.set(depth, null);
        if (snapshot != null) {
            try {
                readSnapshot(snapshot);
            } finally {
                releaseSnapshot(snapshot);
            }
        }
    }

    void releaseOuterSnapshot() {
        T snapshot = snapshots.set(0, null);
        if (snapshot != null) {
            releaseSnapshot(snapshot);
        }
    }

    boolean invokeTryFinalExtractCommit() {
        defaultExtractCommit = false;
        return tryFinalExtractCommit();
    }

    boolean didCustomExtractCommit() {
        return !defaultExtractCommit;
    }

    boolean invokeTryFinalCommit() {
        return tryFinalCommit();
    }

    void invokeRollbackFinalCommit() {
        rollbackFinalCommit();
    }

    int invokeCountOpaqueFinalWrites() {
        return Math.max(0, countOpaqueFinalWrites());
    }
}
