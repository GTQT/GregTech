package gregtech.api.transfer.transaction;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TransactionRollbackAndErrorTest {

    @Test
    void prePhaseOneMultipleOpaqueWritesAbortBeforeAnyPhaseOneExtractRuns() {
        AtomicInteger extractCalls = new AtomicInteger();
        StepParticipant extractor = new StepParticipant("ex", new ArrayList<>(), 0, 0) {
            @Override protected boolean tryFinalExtractCommit() { extractCalls.incrementAndGet(); return true; }
        };
        StepParticipant opaqueA = new StepParticipant("oA", new ArrayList<>(), 1, 1);
        StepParticipant opaqueB = new StepParticipant("oB", new ArrayList<>(), 1, 1);

        try (Transaction tx = Transaction.openOuter()) {
            extractor.touch(tx);
            opaqueA.touch(tx);
            opaqueB.touch(tx);
            assertFalse(tx.tryCommit());
        }
        assertEquals(0, extractCalls.get());
    }

    @Test
    void phaseTwoOpaqueOverflowRollsBackPhaseOneCustomExtracts() {
        List<String> events = new ArrayList<>();
        StepParticipant p1 = new StepParticipant("p1", events, 0, 1) {
            @Override protected boolean tryFinalExtractCommit() { events.add("ex:p1"); return true; }
        };
        StepParticipant p2 = new StepParticipant("p2", events, 0, 1);
        try (Transaction tx = Transaction.openOuter()) {
            p1.touch(tx);
            p2.touch(tx);
            assertFalse(tx.tryCommit());
        }
        assertEquals(Arrays.asList("ex:p1", "rb:p1"), events);
    }

    @Test
    void phaseOneThrowRollsBackThrowingAndPriorCustomExtractorsOnly() {
        List<String> events = new ArrayList<>();
        StepParticipant p0 = new StepParticipant("p0", events, 0, 0) {
            @Override protected boolean tryFinalExtractCommit() { events.add("ex:p0"); return true; }
        };
        StepParticipant p1 = new StepParticipant("p1", events, 0, 0) {
            @Override protected boolean tryFinalExtractCommit() { throw new IllegalStateException("ex-boom"); }
        };
        StepParticipant p2 = new StepParticipant("p2", events, 0, 0) {
            @Override protected boolean tryFinalExtractCommit() { events.add("ex:p2"); return true; }
        };
        assertThrows(IllegalStateException.class, () -> {
            try (Transaction tx = Transaction.openOuter()) {
                p0.touch(tx);
                p1.touch(tx);
                p2.touch(tx);
                tx.tryCommit();
            }
        });
        assertEquals(Arrays.asList("ex:p0", "rb:p1", "rb:p0"), events);
    }

    @Test
    void phaseTwoFailureRollsBackCompletedPhaseTwoThenRemainingPhaseOneWithoutDuplicates() {
        List<String> events = new ArrayList<>();
        StepParticipant q0 = new StepParticipant("q0", events, 0, 0) {
            @Override protected boolean tryFinalExtractCommit() { events.add("ex:q0"); return true; }
            @Override protected boolean tryFinalCommit() { events.add("cm:q0"); return true; }
        };
        StepParticipant q1 = new StepParticipant("q1", events, 0, 0) {
            @Override protected boolean tryFinalExtractCommit() { events.add("ex:q1"); return true; }
            @Override protected boolean tryFinalCommit() { events.add("fail:q1"); return false; }
        };
        try (Transaction tx = Transaction.openOuter()) {
            q0.touch(tx);
            q1.touch(tx);
            assertFalse(tx.tryCommit());
        }
        assertEquals(Arrays.asList("ex:q0", "ex:q1", "cm:q0", "fail:q1", "rb:q0", "rb:q1"), events);
    }

    @Test
    void nestedCommitReleaseAndOuterReleaseThrowsRethrowWithoutOuterCallbacks() {
        SnapshotParticipant<Integer> badRelease = new SnapshotParticipant<Integer>() {
            @NotNull @Override protected Integer createSnapshot() { return 1; }
            @Override protected void readSnapshot(@NotNull Integer snapshot) {}
            @Override protected void releaseSnapshot(@NotNull Integer snapshot) {
                throw new IllegalArgumentException("release-boom");
            }
        };
        assertThrows(IllegalArgumentException.class, () -> {
            try (Transaction outer = Transaction.openOuter()) {
                badRelease.updateSnapshots(outer);
                try (Transaction inner = outer.openNested()) {
                    badRelease.updateSnapshots(inner);
                    inner.tryCommit();
                }
            }
        });
        assertThrows(IllegalArgumentException.class, () -> {
            try (Transaction outer = Transaction.openOuter()) {
                badRelease.updateSnapshots(outer);
                outer.tryCommit();
            }
        });
        assertFalse(Transaction.isOpen());
    }

    @Test
    void rollbackAndReadSnapshotThrowsAccumulateSuppressedException() {
        StepParticipant throwingRb = new StepParticipant("rb", new ArrayList<>(), 0, 0) {
            @Override protected boolean tryFinalCommit() { return true; }
            @Override protected void rollbackFinalCommit() { throw new IllegalArgumentException("rb-boom"); }
            @Override protected void readSnapshot(@NotNull Integer s) { throw new IllegalStateException("read-boom"); }
        };
        StepParticipant failer = new StepParticipant("f", new ArrayList<>(), 0, 0) {
            @Override protected boolean tryFinalCommit() { return false; }
        };
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> {
            try (Transaction tx = Transaction.openOuter()) {
                throwingRb.touch(tx);
                failer.touch(tx);
                tx.tryCommit();
            }
        });
        assertEquals("rb-boom", ex.getMessage());
        assertEquals("read-boom", ex.getSuppressed()[0].getMessage());
    }

    @Test
    void leakedChildAbortThrowAndErrorRethrowPropagateCleanly() {
        Transaction leakedOuter = Transaction.openOuter();
        Transaction leakedInner = leakedOuter.openNested();
        leakedInner.addCloseCallback((t, r) -> { throw new IllegalArgumentException("child-abort-boom"); });
        IllegalStateException leaked = assertThrows(IllegalStateException.class, leakedOuter::close);
        assertEquals("child-abort-boom", leaked.getSuppressed()[0].getMessage());
        assertFalse(Transaction.isOpen());

        assertThrows(AssertionError.class, () -> {
            try (Transaction tx = Transaction.openOuter()) {
                tx.addCloseCallback((t, r) -> { throw new AssertionError("err-boom"); });
                tx.abort();
            }
        });
        assertFalse(Transaction.isOpen());
    }

    private static class StepParticipant extends SnapshotParticipant<Integer> {

        private final String name;
        private final List<String> events;
        private final int preOpaque;
        private final int postOpaque;
        private int opaqueCalls;

        StepParticipant(String name, List<String> events, int preOpaque, int postOpaque) {
            this.name = name;
            this.events = events;
            this.preOpaque = preOpaque;
            this.postOpaque = postOpaque;
        }

        void touch(TransactionContext tx) { updateSnapshots(tx); }
        @NotNull @Override protected Integer createSnapshot() { return 0; }
        @Override protected void readSnapshot(@NotNull Integer snapshot) {}
        @Override protected void rollbackFinalCommit() { events.add("rb:" + name); }
        @Override protected int countOpaqueFinalWrites() { return (++opaqueCalls == 1) ? preOpaque : postOpaque; }
    }
}
