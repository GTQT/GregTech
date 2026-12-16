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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class StorageDrawersPoolBranchTest {

    private static StorageDrawersReflector reflector;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        reflector = FakeDrawerApi.reflector();
    }

    @Test
    void activePoolSlotLimitZeroConvRateAndSmallestFlagTieBreakWork() {
        FakeIFractionalDrawer m0 = mockFrac(new ItemStack(Blocks.IRON_BLOCK), 1, true, 10, 64, 54, 54);
        FakeIFractionalDrawer m1 = mockFrac(new ItemStack(Items.IRON_NUGGET), 9, false, 90, 576, 486, 486);
        FakeIFractionalDrawer m2 = mockFrac(new ItemStack(Items.IRON_INGOT), 3, true, 30, 192, 162, 162);
        FakeIFractionalDrawer emptyMem = mockFrac(ItemStack.EMPTY, 0, false, 0, 0, 0, 0);
        when(emptyMem.isEmpty()).thenReturn(true);
        FakeIFractionalDrawer zeroRate = mockFrac(new ItemStack(Items.COAL), 0, false, 5, 64, 59, 59);
        FakeIDrawerGroup g = groupOf(m0, m1, m2, emptyMem, zeroRate);
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(g), g, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, storage.extract(1, 1, tx).getCount());
            assertTrue(storage.getSlotLimit(1) > 0);
            assertEquals(0, storage.getSlotLimit(4) + storage.getSlotLimit(5));
            assertTrue(storage.getStackInSlot(5).isEmpty() && storage.extract(5, 1, tx).isEmpty());
            assertEquals(2, storage.insert(5, new ItemStack(Items.COAL, 2), tx).getCount());
            assertTrue(tx.tryCommit());
        }
    }

    @Test
    void fullVoidingPoolAndNonSmallestHigherBaseUnitFallbackWork() {
        FakeCompactingGroup fullVoid = new FakeCompactingGroup(
                new ItemStack[] { new ItemStack(Blocks.IRON_BLOCK), new ItemStack(Items.IRON_INGOT), ItemStack.EMPTY },
                new int[] { 9, 1, 0 }, 18, 18, true);
        StorageDrawersTransactionalStorage fvStorage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(fullVoid), fullVoid, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(fvStorage.insert(2, new ItemStack(Items.IRON_INGOT, 5), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(0, fullVoid.storage.mutationCount);

        FakeIFractionalDrawer smallFirst = mockFrac(new ItemStack(Items.IRON_NUGGET), 9, false, 90, 576, 486, 486);
        FakeIFractionalDrawer bigSecond = mockFrac(new ItemStack(Blocks.IRON_BLOCK), 1, false, 10, 64, 54, 54);
        FakeIDrawerGroup g = groupOf(smallFirst, bigSecond);
        StorageDrawersTransactionalStorage s = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(g), g, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, s.extract(2, 1, tx).getCount());
            assertEquals(81, s.getStackInSlot(1).getCount());
        }
    }

    @Test
    void poolBoundaryMaxIntAndInitialEmptyCanStoreRejectionWork() {
        FakeIFractionalDrawer maxCount = mockFrac(new ItemStack(Items.DIAMOND), 1, true, Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0);
        FakeIFractionalDrawer maxRem = mockFrac(new ItemStack(Items.EMERALD), 1, true, 10, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
        FakeIDrawerGroup g1 = groupOf(maxCount);
        FakeIDrawerGroup g2 = groupOf(maxRem);
        StorageDrawersTransactionalStorage s1 = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g1), g1, reflector);
        StorageDrawersTransactionalStorage s2 = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g2), g2, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, s1.extract(1, 1, tx).getCount());
            assertEquals(1, s2.extract(1, 1, tx).getCount());
        }
        FakeIFractionalDrawer rejectEmpty = mockFrac(ItemStack.EMPTY, 0, false, 0, 0, 0, 0);
        when(rejectEmpty.isEmpty()).thenReturn(true);
        when(rejectEmpty.canItemBeStored(any())).thenReturn(false);
        FakeIFractionalDrawer maxEmpty = mockFrac(ItemStack.EMPTY, 0, false, 0, Integer.MAX_VALUE, 0, 0);
        when(maxEmpty.isEmpty()).thenReturn(true);
        when(maxEmpty.getMaxCapacity(any())).thenReturn(Integer.MAX_VALUE);
        when(maxEmpty.getAcceptingMaxCapacity(any())).thenReturn(Integer.MAX_VALUE);
        FakeIDrawerGroup g3 = groupOf(rejectEmpty, maxEmpty);
        StorageDrawersTransactionalStorage s3 = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g3), g3, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, s3.insert(1, new ItemStack(Items.COAL, 2), tx).getCount());
            assertTrue(s3.insert(2, new ItemStack(Items.COAL, 2), tx).isEmpty());
        }
    }

    private static FakeIDrawerGroup groupOf(FakeIDrawer... drawers) {
        int[] order = new int[drawers.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        return new FakeIDrawerGroup() {
            @Override public int getDrawerCount() { return drawers.length; }
            @Override public FakeIDrawer getDrawer(int slot) { return drawers[slot]; }
            @NotNull @Override public int[] getAccessibleDrawerSlots() { return order; }
        };
    }

    private static FakeIFractionalDrawer mockFrac(ItemStack proto, int rate, boolean smallest,
                                                  int count, int cap, int rem, int accRem) {
        FakeIFractionalDrawer d = Mockito.mock(FakeIFractionalDrawer.class);
        when(d.isEnabled()).thenReturn(true);
        when(d.getStoredItemPrototype()).thenReturn(proto);
        when(d.getStoredItemCount()).thenReturn(count);
        when(d.getMaxCapacity()).thenReturn(cap);
        when(d.getRemainingCapacity()).thenReturn(rem);
        when(d.getAcceptingRemainingCapacity()).thenReturn(accRem);
        when(d.canItemBeStored(any())).thenReturn(true);
        when(d.getConversionRate()).thenReturn(rate);
        when(d.isSmallestUnit()).thenReturn(smallest);
        return d;
    }
}
