package gregtech.integration.storagedrawers;

import gregtech.api.transfer.transaction.Transaction;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeDrawerItemHandler;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawer;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawerGroup;
import gregtech.integration.storagedrawers.FakeStandardGroup.FakeStandardDrawer;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class StorageDrawersStandardEdgeTest {

    private static StorageDrawersReflector reflector;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        reflector = FakeDrawerApi.reflector();
    }

    @Test
    void slotLimitsBoundsAccessorsAndClosedTxValidationWork() {
        FakeStandardDrawer iron = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 5, 128, false, false);
        FakeStandardDrawer empty = new FakeStandardDrawer(ItemStack.EMPTY, 0, 256, false, false);
        FakeIDrawerGroup group = rawGroup(new FakeIDrawer[] { iron, empty, Mockito.mock(FakeIDrawer.class), null }, new int[] { 0, 1, 2 });
        FakeDrawerItemHandler handler = new FakeDrawerItemHandler(group);
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(handler, group, reflector);
        assertSame(handler, storage.getBacking());
        assertEquals(0, storage.getSlotLimit(-1) + storage.getSlotLimit(5) + storage.getSlotLimit(3) + storage.getSlotLimit(4));
        assertEquals(Integer.MAX_VALUE, storage.getSlotLimit(0));
        assertEquals(128, storage.getSlotLimit(1));
        assertEquals(256, storage.getSlotLimit(2));
        Transaction closed = Transaction.openOuter();
        closed.abort();
        assertThrows(IllegalStateException.class, () -> storage.extract(1, 0, closed));
        assertThrows(IllegalStateException.class, () -> storage.insert(1, ItemStack.EMPTY, closed));
    }

    @Test
    void outOfBoundsEmptyAndDisabledSlotsRejectOperationsUnderOverlay() {
        FakeStandardDrawer iron = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 5, 128, false, false);
        FakeIDrawerGroup group = rawGroup(new FakeIDrawer[] { iron, Mockito.mock(FakeIDrawer.class), null }, new int[] { 0, 1 });
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(group), group, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.extract(4, 1, tx).isEmpty() && storage.extract(2, 1, tx).isEmpty());
            assertTrue(storage.insert(1, ItemStack.EMPTY, tx).isEmpty());
            assertEquals(2, storage.insert(-1, new ItemStack(Items.COAL, 2), tx).getCount());
            assertEquals(2, storage.insert(4, new ItemStack(Items.COAL, 2), tx).getCount());
            assertEquals(2, storage.insert(2, new ItemStack(Items.COAL, 2), tx).getCount());
            assertEquals(2, storage.insert(3, new ItemStack(Items.COAL, 2), tx).getCount());
            assertTrue(storage.getStackInSlot(3).isEmpty() && storage.getStackInSlot(4).isEmpty());
        }
    }

    @Test
    void standardNestedAbortReuseLockedPopulatedNetZeroAndVoidingWork() {
        FakeStandardDrawer d0 = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 10, 20, false, false);
        FakeStandardDrawer d1 = new FakeStandardDrawer(ItemStack.EMPTY, 0, 10, false, true);
        FakeStandardGroup group = new FakeStandardGroup(new int[] { 0, 1 }, true, false, d0, d1);
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);
        try (Transaction outer = Transaction.openOuter()) {
            assertEquals(10, storage.extract(1, 10, outer).getCount());
            assertEquals(2, storage.insert(1, new ItemStack(Items.GOLD_INGOT, 2), outer).getCount());
            try (Transaction inner = outer.openNested()) {
                assertTrue(storage.insert(1, new ItemStack(Items.IRON_INGOT, 4), inner).isEmpty());
                inner.abort();
            }
            assertTrue(storage.getStackInSlot(1).isEmpty());
            assertTrue(storage.insert(1, new ItemStack(Items.IRON_INGOT, 10), outer).isEmpty());
            assertTrue(storage.insert(2, new ItemStack(Items.COAL, 15), outer).isEmpty());
            assertEquals(10, storage.getStackInSlot(2).getCount());
            assertTrue(storage.insert(2, new ItemStack(Items.COAL, 5), outer).isEmpty());
            assertTrue(outer.tryCommit());
        }
        assertEquals(10, d0.count);
        assertEquals(10, d1.count);
        d0.count = 14;
        assertEquals(14, storage.getStackInSlot(1).getCount());
    }

    @Test
    void standardReplacementAndUnlimitedVendingCommitCorrectly() {
        FakeStandardDrawer replaceable = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 4, 16, false, false);
        FakeIDrawer vending = mockDrawer(new ItemStack(Items.DIAMOND), Integer.MAX_VALUE, Integer.MAX_VALUE, false);
        FakeIDrawerGroup group = rawGroup(new FakeIDrawer[] { replaceable, vending }, new int[] { 0, 1 });
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.extract(1, 4, tx).getCount());
            assertEquals(4, storage.insert(1, new ItemStack(Items.GOLD_INGOT, 20), tx).getCount());
            assertEquals(5, storage.extract(2, 5, tx).getCount());
            assertTrue(storage.insert(2, new ItemStack(Items.DIAMOND, 9), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(Items.GOLD_INGOT, replaceable.proto.getItem());
        assertEquals(16, replaceable.count);
    }

    @Test
    void failedReplacementCommitClearsGhostPrototypeWithoutItemTransmutation() {
        FakeIDrawer failOnGold = mockDrawer(new ItemStack(Items.IRON_INGOT), 4, 64, true);
        FakeIDrawerGroup group = rawGroup(new FakeIDrawer[] { failOnGold }, new int[] { 0 });
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.extract(1, 4, tx).getCount());
            assertTrue(storage.insert(1, new ItemStack(Items.GOLD_INGOT, 3), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(Items.IRON_INGOT, failOnGold.getStoredItemPrototype().getItem());
        assertEquals(4, failOnGold.getStoredItemCount());
    }

    @Test
    void standardCommitFailureRollsBackInsertsExtractsAndRecordsOverflow() {
        FakeStandardDrawer inserted = new FakeStandardDrawer(new ItemStack(Items.COAL), 2, 64, false, false);
        FakeIDrawer unreturnable = mockDrawer(new ItemStack(Items.IRON_INGOT), 3, 64, false);
        when(unreturnable.adjustStoredItemCount(anyInt())).thenAnswer(inv -> {
            int a = inv.getArgument(0);
            if (a < 0) { unreturnable.setStoredItem(ItemStack.EMPTY); return 0; }
            return a;
        });
        FakeIDrawer failing = mockDrawer(new ItemStack(Items.DIAMOND), 5, 64, false);
        when(failing.adjustStoredItemCount(anyInt())).thenAnswer(inv -> Math.abs((Integer) inv.getArgument(0)));
        FakeIDrawerGroup group = rawGroup(new FakeIDrawer[] { inserted, unreturnable, failing }, new int[] { 0, 1, 2 });
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(1, new ItemStack(Items.COAL, 4), tx).isEmpty());
            assertEquals(3, storage.extract(2, 3, tx).getCount());
            assertEquals(2, storage.extract(3, 2, tx).getCount());
            assertFalse(tx.tryCommit());
        }
        assertEquals(2, inserted.count);
        List<ItemStack> overflow = storage.drainRollbackOverflow();
        assertEquals(1, overflow.size());
        assertEquals(3, overflow.get(0).getCount());
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }

    private static FakeIDrawerGroup rawGroup(FakeIDrawer[] drawers, int[] order) {
        return new FakeIDrawerGroup() {
            @Override public int getDrawerCount() { return drawers.length; }
            @Override public FakeIDrawer getDrawer(int slot) { return drawers[slot]; }
            @NotNull @Override public int[] getAccessibleDrawerSlots() { return order; }
        };
    }

    private static FakeIDrawer mockDrawer(ItemStack initial, int initCount, int cap, boolean rejectGoldInsert) {
        ItemStack[] proto = { initial };
        int[] count = { initCount };
        boolean vending = initCount == Integer.MAX_VALUE && cap == Integer.MAX_VALUE;
        FakeIDrawer d = Mockito.mock(FakeIDrawer.class);
        when(d.isEnabled()).thenReturn(true);
        when(d.isEmpty()).thenAnswer(inv -> proto[0].isEmpty());
        when(d.getStoredItemPrototype()).thenAnswer(inv -> proto[0]);
        when(d.getStoredItemCount()).thenAnswer(inv -> count[0]);
        when(d.getMaxCapacity()).thenReturn(cap);
        when(d.getMaxCapacity(any())).thenReturn(cap);
        when(d.getAcceptingMaxCapacity(any())).thenReturn(cap);
        when(d.getRemainingCapacity()).thenAnswer(inv -> vending ? Integer.MAX_VALUE : cap - count[0]);
        when(d.getAcceptingRemainingCapacity()).thenAnswer(inv -> vending ? Integer.MAX_VALUE : cap - count[0]);
        when(d.canItemBeStored(any())).thenAnswer(inv -> proto[0].isEmpty() || proto[0].getItem() == ((ItemStack) inv.getArgument(0)).getItem());
        when(d.setStoredItem(any())).thenAnswer(inv -> {
            ItemStack p = inv.getArgument(0);
            proto[0] = p.isEmpty() ? ItemStack.EMPTY : new ItemStack(p.getItem(), 1);
            count[0] = 0;
            return d;
        });
        when(d.adjustStoredItemCount(anyInt())).thenAnswer(inv -> {
            int a = inv.getArgument(0);
            if (rejectGoldInsert && a > 0 && proto[0].getItem() == Items.GOLD_INGOT) return a;
            if (!vending && (count[0] += a) == 0) proto[0] = ItemStack.EMPTY;
            return 0;
        });
        return d;
    }
}
