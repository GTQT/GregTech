package gregtech.integration.storagedrawers;

import gregtech.api.transfer.transaction.Transaction;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeDrawerItemHandler;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawer;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawerGroup;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIFractionalDrawer;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class StorageDrawersPoolEdgeTest {

    private static StorageDrawersReflector reflector;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        reflector = FakeDrawerApi.reflector();
    }

    @Test
    void initiallyEmptyPoolSupportsPendingInsertExtractNestedAbortVoidingAndCommit() {
        EmptyCapableFractional d0 = new EmptyCapableFractional(10, true);
        FakeIDrawerGroup group = groupOf(d0);
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(1, new ItemStack(Items.IRON_INGOT, 6), tx).isEmpty());
            assertEquals(10, storage.getSlotLimit(1));
            assertEquals(6, storage.getStackInSlot(1).getCount());
            assertEquals(2, storage.insert(1, new ItemStack(Items.GOLD_INGOT, 2), tx).getCount());
            assertTrue(storage.insert(1, new ItemStack(Items.IRON_INGOT, 10), tx).isEmpty());
            assertEquals(10, storage.getStackInSlot(1).getCount());
            try (Transaction inner = tx.openNested()) {
                assertEquals(10, storage.extract(1, 10, inner).getCount());
                assertTrue(storage.getStackInSlot(1).isEmpty());
                assertTrue(storage.extract(1, 1, inner).isEmpty());
                inner.abort();
            }
            assertEquals(10, storage.getStackInSlot(1).getCount());
            assertEquals(4, storage.extract(1, 4, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(6, d0.count);
        assertEquals(Items.IRON_INGOT, d0.proto.getItem());
    }

    @Test
    void initiallyEmptyPoolRejectsNonVoidingOverflowAndClearsGhostOnFailedCommit() {
        EmptyCapableFractional d0 = new EmptyCapableFractional(5, false);
        d0.failAdjust = true;
        FakeIDrawerGroup group = groupOf(d0);
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.insert(1, new ItemStack(Items.IRON_INGOT, 7), tx).getCount());
            assertEquals(3, storage.insert(1, new ItemStack(Items.IRON_INGOT, 3), tx).getCount());
            assertFalse(tx.tryCommit());
        }
        assertTrue(d0.proto.isEmpty());
    }

    @Test
    void populatedPoolHandlesSlotLimitsNetZeroNonMatchingAndEmptyMembers() {
        FakeCompactingGroup comp = new FakeCompactingGroup(
                new ItemStack[] { new ItemStack(Blocks.IRON_BLOCK), new ItemStack(Items.IRON_INGOT), ItemStack.EMPTY },
                new int[] { 9, 1, 0 }, 9, 18, false);
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(comp), comp, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.getSlotLimit(1));
            assertEquals(18, storage.getSlotLimit(2));
            assertEquals(0, storage.getSlotLimit(3));
            assertEquals(2, storage.insert(1, new ItemStack(Items.GOLD_INGOT, 2), tx).getCount());
            assertEquals(2, storage.insert(3, new ItemStack(Items.IRON_INGOT, 2), tx).getCount());
            assertTrue(storage.extract(3, 1, tx).isEmpty());
            assertEquals(2, storage.getSlotLimit(1));
            assertEquals(0, storage.getSlotLimit(3));
            assertEquals(1, storage.insert(1, new ItemStack(Blocks.IRON_BLOCK, 2), tx).getCount());
            assertEquals(1, storage.extract(1, 1, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(0, comp.storage.mutationCount);
    }

    @Test
    void poolHandlesUnlimitedVendingNonDivisibleRatesAndFallbackSmallestUnit() {
        FakeIFractionalDrawer vending = mockFractional(new ItemStack(Items.DIAMOND), 1, true, true);
        FakeIDrawerGroup vGroup = groupOf(vending);
        StorageDrawersTransactionalStorage vStorage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(vGroup), vGroup, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(7, vStorage.extract(1, 7, tx).getCount());
            assertTrue(vStorage.insert(1, new ItemStack(Items.DIAMOND, 4), tx).isEmpty());
            assertEquals(Integer.MAX_VALUE, vStorage.getStackInSlot(1).getCount());
            assertTrue(tx.tryCommit());
        }

        FakeIFractionalDrawer oddA = mockFractional(new ItemStack(Items.IRON_INGOT), 2, false, false);
        FakeIFractionalDrawer oddB = mockFractional(new ItemStack(Items.IRON_NUGGET), 3, true, false);
        FakeIDrawerGroup oddGroup = groupOf(oddA, oddB);
        StorageDrawersTransactionalStorage oddStorage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(oddGroup), oddGroup, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, oddStorage.extract(1, 1, tx).getCount());
            assertFalse(tx.tryCommit());
        }
    }

    private static FakeIDrawerGroup groupOf(FakeIDrawer... drawers) {
        int[] order = new int[drawers.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        return new FakeIDrawerGroup() {
            @Override public int getDrawerCount() { return drawers.length; }
            @NotNull @Override public FakeIDrawer getDrawer(int slot) { return drawers[slot]; }
            @NotNull @Override public int[] getAccessibleDrawerSlots() { return order; }
        };
    }

    private static FakeIFractionalDrawer mockFractional(ItemStack proto, int rate, boolean smallest, boolean vending) {
        FakeIFractionalDrawer d = Mockito.mock(FakeIFractionalDrawer.class);
        when(d.isEnabled()).thenReturn(true);
        when(d.isEmpty()).thenReturn(false);
        when(d.getStoredItemPrototype()).thenReturn(proto);
        when(d.getStoredItemCount()).thenReturn(vending ? Integer.MAX_VALUE : 10);
        when(d.getMaxCapacity()).thenReturn(vending ? Integer.MAX_VALUE : 64);
        when(d.getRemainingCapacity()).thenReturn(vending ? Integer.MAX_VALUE : 54);
        when(d.getAcceptingRemainingCapacity()).thenReturn(vending ? Integer.MAX_VALUE : 54);
        when(d.canItemBeStored(any())).thenReturn(true);
        when(d.getConversionRate()).thenReturn(rate);
        when(d.isSmallestUnit()).thenReturn(smallest);
        when(d.adjustStoredItemCount(anyInt())).thenReturn(0);
        return d;
    }

    private static final class EmptyCapableFractional implements FakeIFractionalDrawer {
        ItemStack proto = ItemStack.EMPTY;
        int count;
        final int cap;
        final boolean voiding;
        boolean failAdjust;

        EmptyCapableFractional(int cap, boolean voiding) { this.cap = cap; this.voiding = voiding; }
        @Override public boolean isEnabled() { return true; }
        @Override public boolean isEmpty() { return proto.isEmpty(); }
        @NotNull @Override public ItemStack getStoredItemPrototype() { return proto; }
        @Override public int getStoredItemCount() { return count; }
        @Override public int adjustStoredItemCount(int a) { if (failAdjust) return Math.abs(a); count += a; return 0; }
        @NotNull @Override public FakeIDrawer setStoredItem(@NotNull ItemStack p) { proto = p; count = 0; return this; }
        @Override public int getMaxCapacity() { return cap; }
        @Override public int getMaxCapacity(@NotNull ItemStack p) { return cap; }
        @Override public int getAcceptingMaxCapacity(@NotNull ItemStack p) { return voiding ? Integer.MAX_VALUE : cap; }
        @Override public int getRemainingCapacity() { return cap - count; }
        @Override public int getAcceptingRemainingCapacity() { return voiding ? Integer.MAX_VALUE : cap - count; }
        @Override public boolean canItemBeStored(@NotNull ItemStack p) { return true; }
        @Override public int getConversionRate() { return 0; }
        @Override public boolean isSmallestUnit() { return false; }
    }
}
