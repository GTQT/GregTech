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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class StorageDrawersCoverageEdgeTest {

    private static StorageDrawersReflector reflector;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        reflector = FakeDrawerApi.reflector();
    }

    @Test
    void activeOverlaySlotLimitsDisabledAndNullEntriesAndEmptyCommitWork() {
        FakeStandardDrawer iron = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 5, 128, false, false);
        FakeIDrawer emptyDiffCap = Mockito.mock(FakeIDrawer.class);
        when(emptyDiffCap.isEnabled()).thenReturn(true);
        when(emptyDiffCap.isEmpty()).thenReturn(true);
        when(emptyDiffCap.getMaxCapacity()).thenReturn(64);
        when(emptyDiffCap.getMaxCapacity(any())).thenReturn(256);
        when(emptyDiffCap.canItemBeStored(any())).thenReturn(true);
        FakeIDrawerGroup group = groupOf(new FakeIDrawer[] { iron, emptyDiffCap, Mockito.mock(FakeIDrawer.class), null }, new int[] { 0, 1, 2 });
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(group), group, reflector);
        assertEquals(256, storage.getSlotLimit(2));
        try (Transaction tx = Transaction.openOuter()) { storage.updateSnapshots(tx); assertTrue(tx.tryCommit()); }
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, storage.extract(1, 1, tx).getCount());
            assertEquals(128, storage.getSlotLimit(1));
            assertEquals(256, storage.getSlotLimit(2));
            assertEquals(0, storage.getSlotLimit(3) + storage.getSlotLimit(4));
            assertTrue(storage.getStackInSlot(4).isEmpty() && storage.extract(99, 1, tx).isEmpty());
            assertTrue(storage.extract(3, 1, tx).isEmpty() && storage.extract(4, 1, tx).isEmpty());
            assertEquals(2, storage.insert(4, new ItemStack(Items.COAL, 2), tx).getCount());
        }
    }

    @Test
    void standardFullDrawerZeroCapFailedReplacementExtractAndDisabledPrevWork() {
        FakeStandardDrawer full = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 10, 10, false, false);
        FakeStandardDrawer fullVoid = new FakeStandardDrawer(new ItemStack(Items.COAL), 10, 10, false, true);
        FakeIDrawer zeroCap = mockEmpty(FakeIDrawer.class, 0);
        FakeStandardDrawer emptyAfterDisabled = new FakeStandardDrawer(ItemStack.EMPTY, 0, 64, false, false);
        FakeIDrawerGroup group = groupOf(new FakeIDrawer[] { zeroCap, full, fullVoid, Mockito.mock(FakeIDrawer.class), emptyAfterDisabled }, new int[] { 0, 1, 2, 3, 4 });
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(group), group, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.insert(1, new ItemStack(Items.DIAMOND, 2), tx).getCount());
            assertEquals(3, storage.insert(2, new ItemStack(Items.IRON_INGOT, 3), tx).getCount());
            assertTrue(storage.insert(3, new ItemStack(Items.COAL, 5), tx).isEmpty());
            assertTrue(storage.insert(5, new ItemStack(Items.GOLD_INGOT, 4), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(4, emptyAfterDisabled.count);

        FakeIDrawer stuckExtract = mockDrawer(FakeIDrawer.class, new ItemStack(Items.IRON_INGOT), 0, false, false);
        when(stuckExtract.adjustStoredItemCount(anyInt())).thenReturn(4);
        FakeIDrawerGroup stuckGroup = groupOf(new FakeIDrawer[] { stuckExtract }, new int[] { 0 });
        StorageDrawersTransactionalStorage stuckStorage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(stuckGroup), stuckGroup, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(10, stuckStorage.extract(1, 10, tx).getCount());
            assertTrue(stuckStorage.insert(1, new ItemStack(Items.GOLD_INGOT, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
    }

    @Test
    void initiallyEmptyPoolHandlesDisabledRejectedZeroCapPartialAndEmptyCommit() {
        FakeIFractionalDrawer zeroCap = mockEmpty(FakeIFractionalDrawer.class, 0);
        FakeIFractionalDrawer finite = mockEmpty(FakeIFractionalDrawer.class, 10);
        FakeIDrawerGroup group = groupOf(
                new FakeIDrawer[] { zeroCap, Mockito.mock(FakeIFractionalDrawer.class), finite },
                new int[] { 0, 1, 2 });
        StorageDrawersTransactionalStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.insert(1, new ItemStack(Items.IRON_INGOT, 2), tx).getCount());
            assertEquals(2, storage.insert(2, new ItemStack(Items.IRON_INGOT, 2), tx).getCount());
            assertTrue(storage.insert(3, new ItemStack(Items.IRON_INGOT, 6), tx).isEmpty());
            assertEquals(0, storage.getSlotLimit(2));
            assertEquals(10, storage.getSlotLimit(3));
            assertEquals(2, storage.insert(1, new ItemStack(Items.IRON_INGOT, 2), tx).getCount());
            assertTrue(storage.extract(1, 1, tx).isEmpty());
            try (Transaction inner = tx.openNested()) {
                assertEquals(2, storage.insert(3, new ItemStack(Items.IRON_INGOT, 6), inner).getCount());
                assertEquals(10, storage.getStackInSlot(3).getCount());
                inner.abort();
            }
            assertEquals(6, storage.extract(3, 6, tx).getCount());
            assertTrue(tx.tryCommit());
        }
    }

    @Test
    void nonTrivialGcdPoolSelectsSmallestBaseUnitAndIgnoresDisabledMember() {
        int[] deltaRecorded = { 0 };
        FakeIFractionalDrawer rate12 = mockDrawer(FakeIFractionalDrawer.class, new ItemStack(Items.IRON_INGOT), 12, false, false);
        FakeIFractionalDrawer rate8 = mockDrawer(FakeIFractionalDrawer.class, new ItemStack(Items.IRON_NUGGET), 8, false, false);
        when(rate12.adjustStoredItemCount(anyInt())).thenAnswer(inv -> { deltaRecorded[0] = inv.getArgument(0); return 0; });
        FakeIDrawerGroup gcdGroup = groupOf(
                new FakeIDrawer[] { rate8, rate12, Mockito.mock(FakeIFractionalDrawer.class) }, new int[] { 0, 1, 2 });
        StorageDrawersTransactionalStorage gcdStorage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(gcdGroup), gcdGroup, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, gcdStorage.extract(2, 1, tx).getCount());
            assertEquals(0, gcdStorage.getSlotLimit(3));
            assertTrue(gcdStorage.getStackInSlot(3).isEmpty() && gcdStorage.extract(3, 1, tx).isEmpty());
            assertEquals(1, gcdStorage.insert(3, new ItemStack(Items.COAL, 1), tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(-1, deltaRecorded[0]);
    }

    @Test
    void mixedVendingPoolCommitsAndFailingPoolAbortsCleanly() {
        FakeIFractionalDrawer vending = mockDrawer(FakeIFractionalDrawer.class, new ItemStack(Items.DIAMOND), 1, true, true);
        FakeStandardDrawer normal = new FakeStandardDrawer(new ItemStack(Items.COAL), 4, 64, false, false);
        FakeIDrawerGroup mixed = groupOf(new FakeIDrawer[] { vending, normal }, new int[] { 0, 1 });
        StorageDrawersTransactionalStorage mixedStorage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(mixed), mixed, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, mixedStorage.extract(2, 1, tx).getCount());
            assertEquals(Integer.MAX_VALUE, mixedStorage.getStackInSlot(1).getCount());
            assertTrue(tx.tryCommit());
        }
        FakeIFractionalDrawer failPool = mockDrawer(FakeIFractionalDrawer.class, new ItemStack(Items.GOLD_INGOT), 1, true, false);
        when(failPool.adjustStoredItemCount(anyInt())).thenReturn(2);
        FakeIDrawerGroup failGroup = groupOf(new FakeIDrawer[] { failPool }, new int[] { 0 });
        StorageDrawersTransactionalStorage failStorage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(failGroup), failGroup, reflector);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(3, failStorage.extract(1, 3, tx).getCount());
            assertFalse(tx.tryCommit());
        }
    }

    private static FakeIDrawerGroup groupOf(FakeIDrawer[] drawers, int[] order) {
        return new FakeIDrawerGroup() {
            @Override public int getDrawerCount() { return drawers.length; }
            @Override public FakeIDrawer getDrawer(int slot) { return drawers[slot]; }
            @NotNull @Override public int[] getAccessibleDrawerSlots() { return order; }
        };
    }

    private static <T extends FakeIDrawer> T mockEmpty(Class<T> type, int cap) {
        T d = Mockito.mock(type);
        when(d.isEnabled()).thenReturn(true);
        when(d.isEmpty()).thenReturn(true);
        when(d.getStoredItemPrototype()).thenReturn(ItemStack.EMPTY);
        when(d.canItemBeStored(any())).thenReturn(true);
        when(d.getMaxCapacity(any())).thenReturn(cap);
        when(d.getAcceptingMaxCapacity(any())).thenReturn(cap);
        return d;
    }

    private static <T extends FakeIDrawer> T mockDrawer(Class<T> type, ItemStack proto, int rate,
                                                        boolean smallest, boolean vending) {
        T d = Mockito.mock(type);
        int cap = vending ? Integer.MAX_VALUE : 64;
        when(d.isEnabled()).thenReturn(true);
        when(d.getStoredItemPrototype()).thenReturn(proto);
        when(d.getStoredItemCount()).thenReturn(vending ? Integer.MAX_VALUE : 10);
        when(d.getMaxCapacity()).thenReturn(cap);
        when(d.getMaxCapacity(any())).thenReturn(cap);
        when(d.getAcceptingMaxCapacity(any())).thenReturn(cap);
        when(d.getRemainingCapacity()).thenReturn(vending ? Integer.MAX_VALUE : 54);
        when(d.getAcceptingRemainingCapacity()).thenReturn(vending ? Integer.MAX_VALUE : 54);
        when(d.canItemBeStored(any())).thenReturn(true);
        if (d instanceof FakeIFractionalDrawer frac) {
            when(frac.getConversionRate()).thenReturn(rate);
            when(frac.isSmallestUnit()).thenReturn(smallest);
        }
        return d;
    }
}
