package gregtech.api.transfer.transaction;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionLifecycleTest {

    @Test
    void outerCommitFinalizesParticipantsAndCallbacksInOrder() {
        List<String> events = new ArrayList<>();
        IntParticipant first = new IntParticipant("p1", 10, events, true);
        IntParticipant second = new IntParticipant("p2", 20, events, true);

        try (Transaction tx = Transaction.openOuter()) {
            first.set(15, tx);
            second.set(25, tx);
            tx.addCloseCallback((t, r) -> events.add("close1:" + r));
            tx.addCloseCallback((t, r) -> events.add("close2:" + r));
            tx.addOuterCloseCallback(r -> events.add("outer1:" + r + ":open=" + Transaction.isOpen()));
            tx.addOuterCloseCallback(r -> events.add("outer2:" + r));
            assertTrue(tx.tryCommit());
            assertTrue(tx.wasCommitted());
        }

        assertEquals(15, first.value);
        assertEquals(25, second.value);
        assertEquals(1, first.releasedSnapshots);
        assertEquals(1, second.releasedSnapshots);
        assertEquals(Arrays.asList(
                "commit:p1=15", "commit:p2=25",
                "close2:COMMITTED", "close1:COMMITTED",
                "outer1:COMMITTED:open=false", "outer2:COMMITTED"), events);
    }

    @Test
    void outerAutoCloseAbortsAndRestoresWithZeroFinalCommits() {
        List<String> events = new ArrayList<>();
        IntParticipant participant = new IntParticipant("p1", 10, events, true);

        Transaction outer;
        try (Transaction tx = Transaction.openOuter()) {
            outer = tx;
            participant.set(99, tx);
            tx.addCloseCallback((t, r) -> events.add("close:" + r));
            tx.addOuterCloseCallback(r -> events.add("outer:" + r));
        }

        assertTrue(outer.wasAborted());
        assertEquals(10, participant.value);
        assertEquals(1, participant.releasedSnapshots);
        assertEquals(Arrays.asList("close:ABORTED", "outer:ABORTED"), events);
    }

    @Test
    void nestedCommitThenOuterAbortRestoresOriginalState() {
        List<String> events = new ArrayList<>();
        IntParticipant participant = new IntParticipant("p1", 5, events, true);

        try (Transaction outer = Transaction.openOuter()) {
            try (Transaction inner = outer.openNested()) {
                assertEquals(1, inner.nestingDepth());
                participant.set(42, inner);
                inner.addOuterCloseCallback(r -> events.add("propagated:" + r));
                inner.commit();
            }
            assertEquals(42, participant.value);
            outer.abort();
        }

        assertEquals(5, participant.value);
        assertEquals(1, participant.releasedSnapshots);
        assertEquals(Arrays.asList("propagated:ABORTED"), events);
    }

    @Test
    void nestedAbortThenOuterCommitPreservesOuterAndDropsInnerOuterCallback() {
        List<String> events = new ArrayList<>();
        IntParticipant participant = new IntParticipant("p1", 10, events, true);

        try (Transaction outer = Transaction.openOuter()) {
            participant.set(20, outer);
            try (Transaction inner = outer.openNested()) {
                participant.set(30, inner);
                inner.addOuterCloseCallback(r -> events.add("dropped:" + r));
                inner.abort();
            }
            assertEquals(20, participant.value);
            outer.commit();
        }

        assertEquals(20, participant.value);
        assertEquals(2, participant.releasedSnapshots);
        assertEquals(Arrays.asList("commit:p1=20"), events);
    }

    @Test
    void nestedCommitThenOuterCommitReleasesAllSnapshotsAndFinalizesOnce() {
        List<String> events = new ArrayList<>();
        IntParticipant participant = new IntParticipant("p1", 1, events, true);

        try (Transaction outer = Transaction.openOuter()) {
            participant.set(2, outer);
            try (Transaction inner = outer.openNested()) {
                participant.set(3, inner);
                inner.commit();
            }
            outer.commit();
        }

        assertEquals(3, participant.value);
        assertEquals(2, participant.releasedSnapshots);
        assertEquals(Arrays.asList("commit:p1=3"), events);
    }

    @Test
    void failedTryFinalCommitRollsBackPriorParticipantsInReverseOrder() {
        List<String> events = new ArrayList<>();
        IntParticipant p1 = new IntParticipant("p1", 10, events, true);
        IntParticipant p2 = new IntParticipant("p2", 20, events, true);
        IntParticipant p3 = new IntParticipant("p3", 30, events, false);

        try (Transaction tx = Transaction.openOuter()) {
            p1.set(11, tx);
            p2.set(22, tx);
            p3.set(33, tx);
            tx.addOuterCloseCallback(r -> events.add("outer:" + r));
            assertFalse(tx.tryCommit());
            assertTrue(tx.wasAborted());
        }

        assertEquals(10, p1.value);
        assertEquals(20, p2.value);
        assertEquals(30, p3.value);
        assertEquals(Arrays.asList(
                "commit:p1=11", "commit:p2=22", "fail:p3=33",
                "rollback:p2", "rollback:p1", "outer:ABORTED"), events);
    }

    @Test
    void strictLifecycleChecksRejectInvalidTransitionsAndCleanUpLeakedChild() {
        IntParticipant participant = new IntParticipant("p", 1, new ArrayList<>(), true);
        Transaction leakedOuter = Transaction.openOuter();
        assertThrows(IllegalStateException.class, Transaction::openOuter);

        Transaction leakedInner = leakedOuter.openNested();
        assertThrows(IllegalStateException.class, leakedOuter::commit);
        assertThrows(IllegalStateException.class, () -> participant.set(2, leakedOuter));

        assertThrows(IllegalStateException.class, leakedOuter::close);
        assertFalse(Transaction.isOpen());
        assertTrue(leakedInner.wasAborted());
        assertTrue(leakedOuter.wasAborted());
        assertThrows(IllegalStateException.class, leakedOuter::abort);
    }

    private static final class IntParticipant extends SnapshotParticipant<Integer> {

        final String name;
        final List<String> events;
        final boolean commitSucceeds;
        int value;
        int releasedSnapshots;

        IntParticipant(String name, int initial, List<String> events, boolean commitSucceeds) {
            this.name = name;
            this.value = initial;
            this.events = events;
            this.commitSucceeds = commitSucceeds;
        }

        void set(int next, TransactionContext tx) { updateSnapshots(tx); this.value = next; }

        @NotNull @Override protected Integer createSnapshot() { return value; }
        @Override protected void readSnapshot(@NotNull Integer snapshot) { this.value = snapshot; }
        @Override protected void rollbackFinalCommit() { events.add("rollback:" + name); }
        @Override protected void releaseSnapshot(@NotNull Integer snapshot) { releasedSnapshots++; }

        @Override
        protected boolean tryFinalCommit() {
            events.add((commitSucceeds ? "commit:" : "fail:") + name + "=" + value);
            return commitSucceeds;
        }
    }
}
