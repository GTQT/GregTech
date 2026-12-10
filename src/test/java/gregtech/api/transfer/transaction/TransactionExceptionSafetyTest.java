package gregtech.api.transfer.transaction;

import gregtech.api.transfer.item.OverlayItemHandlerStorage;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionExceptionSafetyTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void participantThrowRollsBackPriorParticipantsAndRunsAllCallbacks() {
        List<String> events = new ArrayList<>();
        RecordingParticipant p1 = new RecordingParticipant("p1", 10, events, false);
        RecordingParticipant p2 = new RecordingParticipant("p2", 20, events, true);

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> {
            try (Transaction tx = Transaction.openOuter()) {
                p1.set(11, tx);
                p2.set(22, tx);
                tx.addCloseCallback((t, r) -> events.add("close1:" + r));
                tx.addCloseCallback((t, r) -> {
                    events.add("close2:" + r);
                    throw new IllegalArgumentException("close-boom");
                });
                tx.addOuterCloseCallback(r -> events.add("outer:" + r));
                tx.tryCommit();
            }
        });

        assertEquals("commit-boom", thrown.getMessage());
        assertEquals(1, thrown.getSuppressed().length);
        assertEquals("close-boom", thrown.getSuppressed()[0].getMessage());
        assertFalse(Transaction.isOpen());
        assertEquals(10, p1.value);
        assertEquals(20, p2.value);
        assertEquals(Arrays.asList(
                "commit:p1", "throw:p2", "rollback:p2", "rollback:p1",
                "close2:ABORTED", "close1:ABORTED", "outer:ABORTED"), events);
    }

    @Test
    void overlayStorageCleansUpAndRollsBackWhenCommitAndOuterCallbackThrow() {
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);
        RecordingParticipant failing = new RecordingParticipant("p2", 1, new ArrayList<>(), true);

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> {
            try (Transaction tx = Transaction.openOuter()) {
                tx.addOuterCloseCallback(r -> { throw new IllegalArgumentException("outer-boom"); });
                assertEquals(2, storage.extract(0, 2, tx).getCount());
                failing.set(2, tx);
                tx.tryCommit();
            }
        });

        assertEquals("commit-boom", thrown.getMessage());
        assertEquals(1, thrown.getSuppressed().length);
        assertEquals("outer-boom", thrown.getSuppressed()[0].getMessage());
        assertFalse(Transaction.isOpen());
        assertEquals(5, backing.getStackInSlot(0).getCount());

        // Verify outerCleanup cleared modifiedSlots so external updates are immediately visible.
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 9));
        assertEquals(9, storage.getStackInSlot(0).getCount());
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }

    @Test
    void throwInPrePhase1OpaqueCountAbortsRestoresSnapshotsAndRethrows() {
        List<String> events = new ArrayList<>();
        ItemStackHandler backing = singleIron(5);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);
        OpaqueCountThrowParticipant throwing = new OpaqueCountThrowParticipant(1, "opaque-pre-boom");
        Transaction[] txRef = new Transaction[1];
        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> {
            try (Transaction tx = Transaction.openOuter()) {
                txRef[0] = tx;
                tx.addCloseCallback((t, r) -> events.add("close:" + r));
                tx.addOuterCloseCallback(r -> events.add("outer:" + r));
                assertEquals(2, storage.extract(0, 2, tx).getCount());
                throwing.touch(tx);
                tx.tryCommit();
            }
        });
        assertEquals("opaque-pre-boom", thrown.getMessage());
        assertFalse(Transaction.isOpen());
        assertTrue(txRef[0].wasAborted());
        assertEquals(5, backing.getStackInSlot(0).getCount());
        assertEquals(Arrays.asList("close:ABORTED", "outer:ABORTED"), events);
    }

    @Test
    void throwInPhase2OrderingOpaqueCountRollsBackPhase1ExtractionAndAborts() {
        List<String> events = new ArrayList<>();
        ItemStackHandler backing = singleIron(5);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);
        OpaqueCountThrowParticipant throwing = new OpaqueCountThrowParticipant(2, "opaque-phase2-boom");
        Transaction[] txRef = new Transaction[1];
        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> {
            try (Transaction tx = Transaction.openOuter()) {
                txRef[0] = tx;
                tx.addCloseCallback((t, r) -> events.add("close:" + r));
                tx.addOuterCloseCallback(r -> events.add("outer:" + r));
                assertEquals(3, storage.extract(0, 3, tx).getCount());
                throwing.touch(tx);
                tx.tryCommit();
            }
        });
        assertEquals("opaque-phase2-boom", thrown.getMessage());
        assertFalse(Transaction.isOpen());
        assertTrue(txRef[0].wasAborted());
        assertEquals(5, backing.getStackInSlot(0).getCount());
        assertTrue(storage.drainRollbackOverflow().isEmpty());
        assertEquals(Arrays.asList("close:ABORTED", "outer:ABORTED"), events);
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        assertEquals(8, storage.getStackInSlot(0).getCount());
    }

    private static ItemStackHandler singleIron(int count) {
        ItemStackHandler h = new ItemStackHandler(1);
        h.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, count));
        return h;
    }

    private static final class OpaqueCountThrowParticipant extends SnapshotParticipant<Integer> {
        private final int throwOnCall;
        private final String message;
        private int calls;
        OpaqueCountThrowParticipant(int throwOnCall, String message) {
            this.throwOnCall = throwOnCall;
            this.message = message;
        }
        void touch(TransactionContext tx) { updateSnapshots(tx); }
        @NotNull @Override protected Integer createSnapshot() { return 0; }
        @Override protected void readSnapshot(@NotNull Integer snapshot) {}
        @Override protected int countOpaqueFinalWrites() {
            if (++calls == throwOnCall) throw new IllegalStateException(message);
            return 0;
        }
    }

    private static final class RecordingParticipant extends SnapshotParticipant<Integer> {

        final String name;
        final List<String> events;
        final boolean throwOnCommit;
        int value;

        RecordingParticipant(String name, int initial, List<String> events, boolean throwOnCommit) {
            this.name = name;
            this.value = initial;
            this.events = events;
            this.throwOnCommit = throwOnCommit;
        }

        void set(int next, TransactionContext tx) {
            updateSnapshots(tx);
            this.value = next;
        }

        @NotNull @Override protected Integer createSnapshot() { return value; }
        @Override protected void readSnapshot(@NotNull Integer snapshot) { this.value = snapshot; }
        @Override protected void rollbackFinalCommit() { events.add("rollback:" + name); }

        @Override
        protected boolean tryFinalCommit() {
            if (throwOnCommit) {
                events.add("throw:" + name);
                throw new IllegalStateException("commit-boom");
            }
            events.add("commit:" + name);
            return true;
        }
    }
}
