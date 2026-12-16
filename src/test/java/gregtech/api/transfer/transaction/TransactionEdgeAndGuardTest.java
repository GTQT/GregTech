package gregtech.api.transfer.transaction;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionEdgeAndGuardTest {

    @Test
    void resultEnumAndStaticAccessorsTrackOpenAndClosedState() {
        assertTrue(TransactionContext.Result.ABORTED.wasAborted());
        assertFalse(TransactionContext.Result.ABORTED.wasCommitted());
        assertTrue(TransactionContext.Result.COMMITTED.wasCommitted());
        assertFalse(TransactionContext.Result.COMMITTED.wasAborted());
        assertFalse(Transaction.isOpen());
        assertNull(Transaction.getCurrentUnsafe());

        Transaction outer = Transaction.openNested(null);
        assertTrue(Transaction.isOpen());
        assertSame(outer, Transaction.getCurrentUnsafe());
        assertFalse(outer.isClosed() || outer.wasCommitted() || outer.wasAborted());
        assertNull(outer.getResult());
        assertThrows(IndexOutOfBoundsException.class, () -> outer.getOpenTransaction(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> outer.getOpenTransaction(1));
        outer.abort();
        assertTrue(outer.isClosed() && outer.wasAborted() && !outer.wasCommitted());
        assertEquals(TransactionContext.Result.ABORTED, outer.getResult());
        assertFalse(Transaction.isOpen());
    }

    @Test
    void openNestedAndGetOpenTransactionExposeStackDepthsAndCommitState() {
        try (Transaction outer = Transaction.openOuter()) {
            try (Transaction nested = Transaction.openNested(outer)) {
                assertSame(nested, Transaction.getCurrentUnsafe());
                assertSame(outer, nested.getOpenTransaction(0));
                assertSame(nested, nested.getOpenTransaction(1));
                assertTrue(nested.tryCommit());
                assertTrue(nested.isClosed() && nested.wasCommitted());
                assertEquals(TransactionContext.Result.COMMITTED, nested.getResult());
                assertSame(outer, Transaction.getCurrentUnsafe());
            }
            assertTrue(outer.tryCommit());
        }
        assertNull(Transaction.getCurrentUnsafe());
    }

    @Test
    void defaultParticipantHooksAndHasSnapshotAtCoverBaseImplementation() {
        DefaultParticipant p = new DefaultParticipant(5);
        assertFalse(p.hasSnapshot(-1) || p.hasSnapshot(0));
        try (Transaction tx = Transaction.openOuter()) {
            p.set(9, tx);
            assertTrue(p.hasSnapshot(0));
            assertFalse(p.hasSnapshot(1));
            assertTrue(tx.tryCommit());
        }
        assertFalse(p.hasSnapshot(0));
        assertEquals(9, p.value);

        DefaultParticipant rollbackTarget = new DefaultParticipant(1);
        SnapshotParticipant<Integer> failing = new DefaultParticipant(2) {
            @Override protected boolean tryFinalCommit() { return false; }
        };
        try (Transaction tx = Transaction.openOuter()) {
            rollbackTarget.set(7, tx);
            failing.updateSnapshots(tx);
            assertFalse(tx.tryCommit());
        }
        assertEquals(1, rollbackTarget.value);
    }

    @Test
    void abortRestoresStateBeforeAutoCloseAndPropagatesOuterCallbacksToPopulatedParent() {
        DefaultParticipant p = new DefaultParticipant(10);
        List<String> events = new ArrayList<>();
        try (Transaction outer = Transaction.openOuter()) {
            outer.addOuterCloseCallback(r -> events.add("parent:" + r));
            try (Transaction inner = outer.openNested()) {
                inner.addOuterCloseCallback(r -> events.add("child:" + r));
                assertTrue(inner.tryCommit());
            }
            p.set(40, outer);
            outer.abort();
            assertEquals(10, p.value);
            assertFalse(Transaction.isOpen());
            assertTrue(outer.wasAborted());
            assertEquals(Arrays.asList("parent:ABORTED", "child:ABORTED"), events);
        }
    }

    @Test
    void lifecycleLockedDuringCommitAndCloseCallbacksEnforcesCallbackRules() {
        List<String> events = new ArrayList<>();
        DefaultParticipant guard = new DefaultParticipant(1) {
            @Override protected void onFinalCommit() {
                Transaction active = (Transaction) Transaction.getCurrentUnsafe();
                assertThrows(IllegalStateException.class, Transaction::openOuter);
                assertThrows(IllegalStateException.class, active::openNested);
                assertThrows(IllegalStateException.class, () -> active.addCloseCallback((t, r) -> {}));
                assertThrows(IllegalStateException.class, () -> active.addOuterCloseCallback(r -> {}));
                assertThrows(IllegalStateException.class, active::close);
            }
        };
        try (Transaction outer = Transaction.openOuter()) {
            guard.set(2, outer);
            try (Transaction inner = outer.openNested()) {
                assertThrows(IllegalStateException.class, outer::openNested);
                inner.addCloseCallback((t, r) -> {
                    assertThrows(IllegalStateException.class, () -> t.addCloseCallback((x, y) -> {}));
                    outer.addCloseCallback((x, y) -> events.add("parent:" + y));
                    inner.addOuterCloseCallback(y -> events.add("outer:" + y));
                });
                assertTrue(inner.tryCommit());
            }
            assertTrue(outer.tryCommit());
            assertThrows(IllegalStateException.class, () -> outer.addCloseCallback((t, r) -> {}));
            assertThrows(IllegalStateException.class, () -> outer.addOuterCloseCallback(r -> {}));
            assertThrows(IllegalStateException.class, outer::openNested);
        }
        assertEquals(Arrays.asList("parent:COMMITTED", "outer:COMMITTED"), events);
    }

    @Test
    void wrongThreadAndForeignTransactionContextAreRejected() throws InterruptedException {
        TransactionContext foreign = new TransactionContext() {
            @NotNull @Override public Transaction openNested() { throw new UnsupportedOperationException(); }
            @Override public int nestingDepth() { return 0; }
            @NotNull @Override public TransactionContext getOpenTransaction(int d) { throw new UnsupportedOperationException(); }
            @Override public void addCloseCallback(@NotNull CloseCallback cb) {}
            @Override public void addOuterCloseCallback(@NotNull OuterCloseCallback cb) {}
        };
        assertThrows(IllegalArgumentException.class, () -> Transaction.validateActive(foreign));
        AtomicReference<Throwable> workerError = new AtomicReference<>();
        try (Transaction tx = Transaction.openOuter()) {
            Thread other = new Thread(() -> {
                try {
                    assertThrows(IllegalStateException.class, () -> Transaction.validateActive(tx));
                    assertThrows(IllegalStateException.class, () -> tx.getOpenTransaction(0));
                    assertThrows(IllegalStateException.class, () -> tx.addCloseCallback((t, r) -> {}));
                    assertThrows(IllegalStateException.class, () -> tx.addOuterCloseCallback(r -> {}));
                    assertThrows(IllegalStateException.class, tx::openNested);
                    assertThrows(IllegalStateException.class, tx::close);
                } catch (Throwable t) { workerError.set(t); }
            });
            other.start();
            other.join();
            assertNull(workerError.get());
        }
    }

    private static class DefaultParticipant extends SnapshotParticipant<Integer> {

        int value;

        DefaultParticipant(int initial) { this.value = initial; }
        void set(int next, TransactionContext tx) { updateSnapshots(tx); value = next; }
        boolean hasSnapshot(int depth) { return hasSnapshotAt(depth); }
        @NotNull @Override protected Integer createSnapshot() { return value; }
        @Override protected void readSnapshot(@NotNull Integer snapshot) { value = snapshot; }
    }
}
