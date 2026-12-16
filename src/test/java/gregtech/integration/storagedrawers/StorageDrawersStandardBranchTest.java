package gregtech.integration.storagedrawers;

import gregtech.api.transfer.transaction.Transaction;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeDrawerItemHandler;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawer;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawerGroup;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIFractionalDrawer;
import gregtech.integration.storagedrawers.FakeStandardGroup.FakeStandardDrawer;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class StorageDrawersStandardBranchTest {

    private static StorageDrawersReflector reflector;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        reflector = FakeDrawerApi.reflector();
    }

    @Test
    void emptyPrevSlotNullEntryAndDisabledVirtualSlotControlRouting() {
        FakeStandardDrawer e0 = new FakeStandardDrawer(ItemStack.EMPTY, 0, 64, false, false);
        FakeStandardDrawer e1 = new FakeStandardDrawer(ItemStack.EMPTY, 0, 64, false, false);
        FakeIDrawerGroup g1 = groupOf(e0, e1);
        StorageDrawersTransactionalStorage s1 = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g1), g1, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(s1.insert(2, new ItemStack(Items.IRON_INGOT, 3), tx).isEmpty());
            assertTrue(s1.getStackInSlot(1).isEmpty() && s1.getStackInSlot(2).getCount() == 3);
            assertTrue(tx.tryCommit());
        }

        FakeStandardDrawer fullCoal = new FakeStandardDrawer(new ItemStack(Items.COAL), 10, 10, false, false);
        FakeStandardDrawer lockedEmpty = new FakeStandardDrawer(ItemStack.EMPTY, 0, 10, true, false);
        FakeIDrawerGroup g2 = groupOf(null, fullCoal, lockedEmpty);
        StorageDrawersTransactionalStorage s2 = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g2), g2, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(3, s2.insert(0, new ItemStack(Items.DIAMOND, 3), tx).getCount());
            assertEquals(3, s2.insert(3, new ItemStack(Items.DIAMOND, 3), tx).getCount());
        }
    }

    @Test
    void disabledVirtualSlotSkipsFullScanOnLaterEmptyDrawer() {
        StorageDrawersReflectorTest.FakeMainConfig.config =
                new StorageDrawersReflectorTest.FakeCfg(new StorageDrawersReflectorTest.FakeCache(Boolean.FALSE));
        try {
            StorageDrawersReflector noVirt = StorageDrawersReflector.forClasses(
                    FakeDrawerItemHandler.class, FakeIDrawerGroup.class, FakeIDrawer.class, FakeIFractionalDrawer.class,
                    null, null, null, null, null, null, StorageDrawersReflectorTest.FakeMainConfig.class);
            FakeStandardDrawer pop = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 5, 64, false, false);
            FakeStandardDrawer emp = new FakeStandardDrawer(ItemStack.EMPTY, 0, 64, false, false);
            FakeIDrawerGroup g = groupOf(pop, emp);
            StorageDrawersTransactionalStorage s = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g), g, noVirt);
            try (Transaction tx = Transaction.openOuter()) {
                assertTrue(s.insert(2, new ItemStack(Items.IRON_INGOT, 4), tx).isEmpty());
                assertEquals(4, s.getStackInSlot(2).getCount());
            }
        } finally {
            StorageDrawersReflectorTest.FakeMainConfig.config = null;
        }
    }

    @Test
    void lockedPopulatedZeroExtractReplacementSecondInsertAndMaxIntFlagsWork() {
        FakeStandardDrawer lockedPop = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 4, 10, false, false);
        FakeStandardGroup g = new FakeStandardGroup(new int[] { 0 }, true, false, lockedPop);
        StorageDrawersTransactionalStorage s = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g), g, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, s.extract(1, 4, tx).getCount());
            assertTrue(s.extract(1, 1, tx).isEmpty() && s.getStackInSlot(1).isEmpty());
            assertEquals(2, s.insert(1, new ItemStack(Items.IRON_INGOT, 12), tx).getCount());
            assertTrue(tx.tryCommit());
        }
        FakeStandardDrawer rep = new FakeStandardDrawer(new ItemStack(Items.COAL), 4, 10, false, false);
        FakeIDrawer maxCount = mockStd(new ItemStack(Items.IRON_INGOT), Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0);
        FakeIDrawer maxRem = mockStd(new ItemStack(Items.DIAMOND), 10, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
        FakeIDrawerGroup g2 = groupOf(rep, maxCount, maxRem, mockEmptyStd(Integer.MAX_VALUE, Integer.MAX_VALUE), Mockito.mock(FakeIDrawer.class));
        StorageDrawersTransactionalStorage s2 = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g2), g2, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, s2.extract(1, 4, tx).getCount());
            assertTrue(s2.insert(1, new ItemStack(Items.GOLD_INGOT, 3), tx).isEmpty());
            assertEquals(1, s2.insert(1, new ItemStack(Items.GOLD_INGOT, 8), tx).getCount());
            assertTrue(s2.insert(4, new ItemStack(Items.COAL, 2), tx).isEmpty() && s2.getStackInSlot(5).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(10, rep.count);
    }

    @Test
    void throwingReplacementAdjustClearsGhostPrototypeWithoutTransmutation() {
        FakeStandardDrawer base = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 4, 16, false, false);
        FakeIDrawer d = mockStd(base.proto, 4, 16, 12, 12);
        when(d.isEmpty()).thenAnswer(inv -> base.isEmpty());
        when(d.getStoredItemPrototype()).thenAnswer(inv -> base.getStoredItemPrototype());
        when(d.getStoredItemCount()).thenAnswer(inv -> base.getStoredItemCount());
        when(d.getMaxCapacity(any())).thenReturn(16); when(d.getAcceptingMaxCapacity(any())).thenReturn(16);
        when(d.setStoredItem(any())).thenAnswer(inv -> { base.setStoredItem(inv.getArgument(0)); return d; });
        when(d.adjustStoredItemCount(anyInt())).thenAnswer(inv -> {
            int a = inv.getArgument(0);
            if (a > 0 && base.proto.getItem() == Items.GOLD_INGOT) throw new IllegalStateException("boom");
            return base.adjustStoredItemCount(a);
        });
        FakeIDrawerGroup g = groupOf(d);
        StorageDrawersTransactionalStorage s = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g), g, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, s.extract(1, 4, tx).getCount());
            assertTrue(s.insert(1, new ItemStack(Items.GOLD_INGOT, 3), tx).isEmpty());
            assertThrows(IllegalStateException.class, tx::tryCommit);
        }
        assertEquals(Items.IRON_INGOT, base.proto.getItem()); assertEquals(4, base.count);
    }

    @Test
    void partialBindFailureRollsBackPartialCountWithoutClearingPrototypeEarly() {
        int[] count = { 0 };
        FakeIDrawer partialBind = mockEmptyStd(64, 64);
        when(partialBind.setStoredItem(any())).thenReturn(partialBind);
        when(partialBind.getStoredItemCount()).thenAnswer(inv -> count[0]);
        when(partialBind.adjustStoredItemCount(anyInt())).thenAnswer(inv -> {
            int a = inv.getArgument(0);
            if (a > 0) { count[0] += 2; return a - 2; }
            count[0] += a;
            return 0;
        });
        FakeIDrawerGroup g1 = groupOf(partialBind);
        StorageDrawersTransactionalStorage s1 = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g1), g1, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(s1.insert(1, new ItemStack(Items.IRON_INGOT, 5), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(0, count[0]);
    }

    @Test
    void multiOverflowStandardRollbackAccumulatesAllUnreturnableStacks() {
        FakeIDrawer u1 = unreturnable(new ItemStack(Items.IRON_INGOT), 2);
        FakeIDrawer u2 = unreturnable(new ItemStack(Items.GOLD_INGOT), 3);
        FakeIDrawer fail = mockStd(new ItemStack(Items.DIAMOND), 4, 64, 60, 60);
        when(fail.adjustStoredItemCount(anyInt())).thenReturn(2);
        FakeIDrawerGroup g2 = groupOf(u1, u2, fail);
        StorageDrawersTransactionalStorage s2 = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(g2), g2, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, s2.extract(1, 2, tx).getCount());
            assertEquals(3, s2.extract(2, 3, tx).getCount());
            assertEquals(2, s2.extract(3, 2, tx).getCount());
            assertFalse(tx.tryCommit());
        }
        assertEquals(2, s2.drainRollbackOverflow().size());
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

    private static FakeIDrawer mockEmptyStd(int cap, int accCap) {
        FakeIDrawer d = Mockito.mock(FakeIDrawer.class);
        when(d.isEnabled()).thenReturn(true); when(d.isEmpty()).thenReturn(true);
        when(d.getStoredItemPrototype()).thenReturn(ItemStack.EMPTY); when(d.canItemBeStored(any())).thenReturn(true);
        when(d.getMaxCapacity(any())).thenReturn(cap); when(d.getAcceptingMaxCapacity(any())).thenReturn(accCap); return d;
    }

    private static FakeIDrawer mockStd(ItemStack proto, int count, int cap, int rem, int accRem) {
        FakeIDrawer d = Mockito.mock(FakeIDrawer.class);
        when(d.isEnabled()).thenReturn(true); when(d.getStoredItemPrototype()).thenReturn(proto);
        when(d.getStoredItemCount()).thenReturn(count); when(d.getMaxCapacity()).thenReturn(cap);
        when(d.getRemainingCapacity()).thenReturn(rem); when(d.getAcceptingRemainingCapacity()).thenReturn(accRem);
        when(d.canItemBeStored(any())).thenReturn(true); return d;
    }

    private static FakeIDrawer unreturnable(ItemStack proto, int count) {
        FakeIDrawer d = mockStd(proto, count, 64, 64 - count, 64 - count);
        when(d.setStoredItem(any())).thenReturn(d);
        when(d.adjustStoredItemCount(anyInt())).thenAnswer(inv -> (Integer) inv.getArgument(0) < 0 ? 0 : inv.getArgument(0));
        return d;
    }
}
