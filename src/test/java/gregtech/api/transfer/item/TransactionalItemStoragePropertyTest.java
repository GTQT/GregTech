package gregtech.api.transfer.item;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.transaction.Transaction;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionalItemStoragePropertyTest {

    private static final Item[] PALETTE = { Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND };

    @Property(tries = 120)
    void overlayRandomNestedOperationsConserveItemsAndMatchReferenceModel(
            @ForAll @Size(min = 1, max = 25) List<@IntRange(min = 0, max = 35) Integer> steps,
            @ForAll boolean outerCommit) {
        Bootstrap.register();
        ItemStackHandler backing = new ItemStackHandler(3);
        int[] initTypes = { 0, 1, -1 };
        int[] initCounts = { 20, 15, 0 };
        seedHandler(backing, 0, initTypes, initCounts);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);
        verifyModel(storage, backing, initTypes, initCounts, steps, outerCommit);
    }

    @Property(tries = 100)
    void compositeRandomNestedOperationsConserveItemsAndMatchReferenceModel(
            @ForAll @Size(min = 1, max = 25) List<@IntRange(min = 0, max = 35) Integer> steps,
            @ForAll boolean outerCommit) {
        Bootstrap.register();
        ItemStackHandler left = new ItemStackHandler(2);
        ItemStackHandler right = new ItemStackHandler(2);
        int[] initTypes = { 0, -1, 1, 2 };
        int[] initCounts = { 18, 0, 12, 9 };
        seedHandler(left, 0, initTypes, initCounts);
        seedHandler(right, 2, initTypes, initCounts);
        ItemHandlerList combined = new ItemHandlerList(left, right);
        TransactionalItemStorage storage = TransactionalItemStorage.of(combined);
        verifyModel(storage, combined, initTypes, initCounts, steps, outerCommit);
    }

    private static void seedHandler(ItemStackHandler handler, int offset, int[] types, int[] counts) {
        for (int i = 0; i < handler.getSlots(); i++) {
            int t = types[offset + i];
            int c = counts[offset + i];
            if (t >= 0 && c > 0) handler.setStackInSlot(i, new ItemStack(PALETTE[t], c));
        }
    }

    private static void verifyModel(TransactionalItemStorage storage, IItemHandler backing,
                                    int[] initTypes, int[] initCounts, List<Integer> steps, boolean outerCommit) {
        int slots = initTypes.length;
        int[] types = initTypes.clone();
        int[] counts = initCounts.clone();
        int[] netDelta = new int[PALETTE.length];
        Deque<Transaction> txStack = new ArrayDeque<>();
        Deque<ModelSnap> snapStack = new ArrayDeque<>();
        txStack.push(Transaction.openOuter());
        snapStack.push(new ModelSnap(types, counts, netDelta));
        try {
            for (int code : steps) {
                int op = code % 6;
                int slot = (code / 6) % slots;
                int itemIdx = (code / 3) % PALETTE.length;
                int qty = 1 + (code % 11);
                if (op == 0 && txStack.size() < 4) {
                    txStack.push(txStack.peek().openNested());
                    snapStack.push(new ModelSnap(types, counts, netDelta));
                } else if (op == 1 && txStack.size() > 1) {
                    assertTrue(txStack.pop().tryCommit());
                    snapStack.pop();
                } else if (op == 2 && txStack.size() > 1) {
                    txStack.pop().abort();
                    ModelSnap prev = snapStack.pop();
                    types = prev.types;
                    counts = prev.counts;
                    netDelta = prev.delta;
                } else if (op == 3) {
                    applyExtract(storage, txStack.peek(), slot, qty, types, counts, netDelta);
                } else {
                    applyInsert(storage, txStack.peek(), slot, itemIdx, qty, types, counts, netDelta);
                }
                assertOverlayMatches(storage, types, counts);
            }
            while (txStack.size() > 1) {
                assertTrue(txStack.pop().tryCommit());
                snapStack.pop();
            }
            Transaction outer = txStack.pop();
            ModelSnap root = snapStack.pop();
            if (outerCommit) {
                assertTrue(outer.tryCommit());
            } else {
                outer.abort();
                types = root.types;
                counts = root.counts;
                netDelta = root.delta;
            }
        } finally {
            while (!txStack.isEmpty()) txStack.pop().close();
        }
        assertBackingAndConservation(backing, initTypes, initCounts, types, counts, netDelta);
    }

    private static void applyExtract(TransactionalItemStorage storage, Transaction tx, int slot, int qty,
                                     int[] types, int[] counts, int[] netDelta) {
        ItemStack got = storage.extract(slot, qty, tx);
        int expected = counts[slot] == 0 ? 0 : Math.min(qty, counts[slot]);
        assertEquals(expected, got.getCount());
        if (expected > 0) {
            assertEquals(PALETTE[types[slot]], got.getItem());
            netDelta[types[slot]] -= expected;
            counts[slot] -= expected;
            if (counts[slot] == 0) types[slot] = -1;
        }
    }

    private static void applyInsert(TransactionalItemStorage storage, Transaction tx, int slot, int itemIdx, int qty,
                                    int[] types, int[] counts, int[] netDelta) {
        ItemStack rem = storage.insert(slot, new ItemStack(PALETTE[itemIdx], qty), tx);
        boolean compatible = counts[slot] == 0 || types[slot] == itemIdx;
        int accepted = compatible ? Math.min(qty, 64 - counts[slot]) : 0;
        assertEquals(qty - accepted, rem.getCount());
        if (accepted > 0) {
            types[slot] = itemIdx;
            counts[slot] += accepted;
            netDelta[itemIdx] += accepted;
        }
    }

    private static void assertOverlayMatches(TransactionalItemStorage storage, int[] types, int[] counts) {
        for (int i = 0; i < counts.length; i++) {
            ItemStack s = storage.getStackInSlot(i);
            assertEquals(counts[i], s.getCount());
            if (counts[i] > 0) assertEquals(PALETTE[types[i]], s.getItem());
        }
    }

    private static void assertBackingAndConservation(IItemHandler backing, int[] initTypes, int[] initCounts,
                                                     int[] finalTypes, int[] finalCounts, int[] netDelta) {
        int[] initialTotals = new int[PALETTE.length];
        int[] actualTotals = new int[PALETTE.length];
        for (int i = 0; i < initCounts.length; i++) {
            if (initTypes[i] >= 0) initialTotals[initTypes[i]] += initCounts[i];
            ItemStack s = backing.getStackInSlot(i);
            assertEquals(finalCounts[i], s.getCount());
            if (finalCounts[i] > 0) {
                assertEquals(PALETTE[finalTypes[i]], s.getItem());
                actualTotals[finalTypes[i]] += s.getCount();
            }
        }
        for (int t = 0; t < PALETTE.length; t++) {
            assertEquals(initialTotals[t] + netDelta[t], actualTotals[t]);
        }
    }

    private static final class ModelSnap {

        final int[] types;
        final int[] counts;
        final int[] delta;

        ModelSnap(int[] types, int[] counts, int[] delta) {
            this.types = types.clone();
            this.counts = counts.clone();
            this.delta = delta.clone();
        }
    }
}
