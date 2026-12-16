package gregtech.api.transfer.transaction;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionPropertyTest {

    @Property(tries = 120)
    void randomNestedTransactionTreesPreserveParticipantStateAndReleaseSnapshots(
            @ForAll @Size(min = 1, max = 30) List<@IntRange(min = 0, max = 5) Integer> ops,
            @ForAll boolean outerCommit) {
        StateParticipant p0 = new StateParticipant(100);
        StateParticipant p1 = new StateParticipant(200);
        Deque<Transaction> stack = new ArrayDeque<>();
        Deque<int[]> refStack = new ArrayDeque<>();
        int[] ref = { 100, 200 };
        stack.push(Transaction.openOuter());
        refStack.push(ref.clone());
        boolean p0AtRoot;
        try {
            ref = runStateOps(ops, p0, p1, stack, refStack, ref);
            while (stack.size() > 1) {
                assertTrue(stack.pop().tryCommit());
                refStack.pop();
            }
            Transaction outer = stack.pop();
            int[] initial = refStack.pop();
            p0AtRoot = p0.hasSnapshotAt(0);
            if (outerCommit) assertTrue(outer.tryCommit());
            else { outer.abort(); ref = initial; }
        } finally {
            while (!stack.isEmpty()) stack.pop().close();
        }
        assertFalse(Transaction.isOpen());
        assertEquals(ref[0], p0.value);
        assertEquals(ref[1], p1.value);
        assertEquals(p0.created, p0.released);
        assertEquals(p1.created, p1.released);
        assertEquals(outerCommit && p0AtRoot ? 1 : 0, p0.finalCommits);
    }

    @Property(tries = 100)
    void randomNestedTreesPreserveLifoCloseAndFifoOuterCloseCallbackOrdering(
            @ForAll @Size(min = 1, max = 24) List<@IntRange(min = 0, max = 4) Integer> ops,
            @ForAll boolean outerCommit) {
        List<String> actualClose = new ArrayList<>();
        List<String> expectedClose = new ArrayList<>();
        List<String> actualOuter = new ArrayList<>();
        Deque<Transaction> stack = new ArrayDeque<>();
        Deque<List<String>> closeStacks = new ArrayDeque<>();
        Deque<List<String>> outerQueues = new ArrayDeque<>();
        stack.push(Transaction.openOuter());
        closeStacks.push(new ArrayList<>());
        outerQueues.push(new ArrayList<>());
        try {
            runCallbackOps(ops, stack, closeStacks, outerQueues, actualClose, expectedClose, actualOuter);
            while (stack.size() > 1) closeLevel(stack, closeStacks, outerQueues, expectedClose, true);
            TransactionContext.Result outerRes = outerCommit ? TransactionContext.Result.COMMITTED :
                    TransactionContext.Result.ABORTED;
            if (outerCommit) assertTrue(stack.pop().tryCommit());
            else stack.pop().abort();
            appendReversed(expectedClose, closeStacks.pop(), outerRes);
            List<String> expectedOuter = new ArrayList<>();
            for (String tag : outerQueues.pop()) expectedOuter.add(tag + ":" + outerRes);
            assertEquals(expectedClose, actualClose);
            assertEquals(expectedOuter, actualOuter);
        } finally {
            while (!stack.isEmpty()) stack.pop().close();
        }
        assertFalse(Transaction.isOpen());
    }

    private static int[] runStateOps(List<Integer> ops, StateParticipant p0, StateParticipant p1,
                                     Deque<Transaction> stack, Deque<int[]> refStack, int[] ref) {
        for (int i = 0; i < ops.size(); i++) {
            int op = ops.get(i);
            Transaction top = stack.peek();
            if (op == 0 && stack.size() < 5) {
                stack.push(top.openNested());
                refStack.push(ref.clone());
            } else if (op == 1) {
                p0.set(ref[0] + i + 1, top);
                ref[0] += i + 1;
            } else if (op == 2) {
                p1.set(ref[1] - (i + 1), top);
                ref[1] -= i + 1;
            } else if (op == 3 && stack.size() > 1) {
                assertTrue(stack.pop().tryCommit());
                refStack.pop();
            } else if (op == 4 && stack.size() > 1) {
                stack.pop().abort();
                ref = refStack.pop();
            } else if (op == 5) {
                p0.set(ref[0] + 1, top);
                p1.set(ref[1] + 2, top);
                ref[0] += 1;
                ref[1] += 2;
            }
            assertEquals(ref[0], p0.value);
            assertEquals(ref[1], p1.value);
        }
        return ref;
    }

    private static void runCallbackOps(List<Integer> ops, Deque<Transaction> stack,
                                       Deque<List<String>> closeStacks, Deque<List<String>> outerQueues,
                                       List<String> actualClose, List<String> expectedClose,
                                       List<String> actualOuter) {
        int seq = 0;
        for (int op : ops) {
            if (op == 0 && stack.size() < 5) {
                stack.push(stack.peek().openNested());
                closeStacks.push(new ArrayList<>());
                outerQueues.push(new ArrayList<>());
            } else if (op == 1) {
                String tag = "c" + (++seq);
                stack.peek().addCloseCallback((t, r) -> actualClose.add(tag + ":" + r));
                closeStacks.peek().add(tag);
            } else if (op == 2) {
                String tag = "o" + (++seq);
                stack.peek().addOuterCloseCallback(r -> actualOuter.add(tag + ":" + r));
                outerQueues.peek().add(tag);
            } else if ((op == 3 || op == 4) && stack.size() > 1) {
                closeLevel(stack, closeStacks, outerQueues, expectedClose, op == 3);
            }
        }
    }

    private static void closeLevel(Deque<Transaction> stack, Deque<List<String>> closeStacks,
                                   Deque<List<String>> outerQueues, List<String> expectedClose, boolean commit) {
        Transaction tx = stack.pop();
        List<String> levelClose = closeStacks.pop();
        List<String> levelOuter = outerQueues.pop();
        TransactionContext.Result res = commit ? TransactionContext.Result.COMMITTED :
                TransactionContext.Result.ABORTED;
        if (commit) {
            assertTrue(tx.tryCommit());
            outerQueues.peek().addAll(levelOuter);
        } else {
            tx.abort();
        }
        appendReversed(expectedClose, levelClose, res);
    }

    private static void appendReversed(List<String> out, List<String> tags, TransactionContext.Result res) {
        for (int i = tags.size() - 1; i >= 0; i--) {
            out.add(tags.get(i) + ":" + res);
        }
    }

    private static final class StateParticipant extends SnapshotParticipant<Integer> {

        int value;
        int created;
        int released;
        int finalCommits;

        StateParticipant(int initial) { this.value = initial; }

        void set(int next, TransactionContext tx) { updateSnapshots(tx); value = next; }

        @NotNull @Override protected Integer createSnapshot() { created++; return value; }
        @Override protected void readSnapshot(@NotNull Integer snapshot) { value = snapshot; }
        @Override protected void releaseSnapshot(@NotNull Integer snapshot) { released++; }
        @Override protected void onFinalCommit() { finalCommits++; }
    }
}
