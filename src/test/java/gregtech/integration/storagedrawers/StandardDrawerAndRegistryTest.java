package gregtech.integration.storagedrawers;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.item.TransactionalItemStorageRegistry;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeDrawerItemHandler;
import gregtech.integration.storagedrawers.FakeStandardGroup.FakeStandardDrawer;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class StandardDrawerAndRegistryTest {

    private static StorageDrawersReflector reflector;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        reflector = FakeDrawerApi.reflector();
    }

    @Test
    void standardDrawerHandlesLargeStacksUnstackablesAndRemappedOrder() {
        FakeStandardDrawer empty = new FakeStandardDrawer(ItemStack.EMPTY, 0, 2048, false, false);
        FakeStandardDrawer iron = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 200, 2048, false, false);
        FakeStandardDrawer buckets = new FakeStandardDrawer(new ItemStack(Items.WATER_BUCKET), 5, 32, false, false);
        // Accessible order places populated drawers first: slot 1 -> iron, slot 2 -> buckets, slot 3 -> empty.
        FakeStandardGroup group = new FakeStandardGroup(new int[] { 1, 2, 0 }, empty, iron, buckets);
        TransactionalItemStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.getStackInSlot(0).isEmpty());
            assertTrue(storage.extract(0, 1, tx).isEmpty());
            assertEquals(150, storage.extract(1, 150, tx).getCount());
            assertEquals(1, storage.extract(2, 1, tx).getCount());
            assertEquals(1, storage.extract(2, 1, tx).getCount());
            assertTrue(storage.insert(0, new ItemStack(Items.GOLD_INGOT, 12), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }

        assertEquals(50, iron.count);
        assertEquals(3, buckets.count);
        assertEquals(12, empty.count);
    }

    @Test
    void laterEmptyDrawerUsesFullScanWhenThePrecedingDrawerIsPopulated() {
        FakeStandardDrawer populated = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 3, 64, false, false);
        FakeStandardDrawer empty = new FakeStandardDrawer(ItemStack.EMPTY, 0, 64, false, false);
        FakeStandardGroup group = new FakeStandardGroup(new int[] { 0, 1 }, populated, empty);
        TransactionalItemStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(2, new ItemStack(Items.IRON_INGOT, 5), tx).isEmpty());
            assertEquals(8, storage.getStackInSlot(1).getCount());
            assertTrue(storage.getStackInSlot(2).isEmpty());
            assertTrue(tx.tryCommit());
        }

        assertEquals(8, populated.count);
        assertTrue(empty.isEmpty());
    }

    @Test
    void standardDrawerHonorsLockedEmptyAndVoidUpgrades() {
        FakeStandardDrawer locked = new FakeStandardDrawer(ItemStack.EMPTY, 0, 128, true, false);
        FakeStandardDrawer voidDrawer = new FakeStandardDrawer(new ItemStack(Items.COAL), 95, 100, false, true);
        FakeStandardGroup group = new FakeStandardGroup(new int[] { 0, 1 }, locked, voidDrawer);
        TransactionalItemStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.insert(1, new ItemStack(Items.IRON_INGOT, 4), tx).getCount());
            assertTrue(storage.insert(2, new ItemStack(Items.COAL, 20), tx).isEmpty());
            assertEquals(100, storage.getStackInSlot(2).getCount());
            assertEquals(10, storage.extract(2, 10, tx).getCount());
            assertTrue(tx.tryCommit());
        }

        assertTrue(locked.isEmpty());
        assertEquals(90, voidDrawer.count);
    }

    @Test
    void registryDispatchesInsideItemHandlerListAndRollsBackOnSiblingCommitFailure() {
        FakeCompactingGroup comp = new FakeCompactingGroup(
                new ItemStack[] { new ItemStack(Blocks.IRON_BLOCK), new ItemStack(Items.IRON_INGOT), ItemStack.EMPTY },
                new int[] { 9, 1, 0 }, 10, 900, false);
        IItemHandler failingSibling = mockShortExtractingSibling();
        Function<IItemHandler, @Nullable TransactionalItemStorage> adapter = StorageDrawersCompat.createAdapter(
                reflector);

        TransactionalItemStorageRegistry.register(adapter);
        try {
            ItemHandlerList combined = new ItemHandlerList(new FakeDrawerItemHandler(comp), failingSibling);
            TransactionalItemStorage storage = TransactionalItemStorage.of(combined);
            int siblingSlot = comp.getDrawerCount() + 1;

            try (Transaction tx = Transaction.openOuter()) {
                assertEquals(1, storage.extract(1, 1, tx).getCount());
                assertEquals(1, storage.extract(2, 1, tx).getCount());
                assertEquals(2, storage.extract(siblingSlot, 2, tx).getCount());
                assertFalse(tx.tryCommit());
            }

            assertEquals(10, comp.storage.pooledCount);
            assertFalse(comp.getDrawer(0).isEmpty());
            assertTrue(storage.drainRollbackOverflow().isEmpty());
        } finally {
            TransactionalItemStorageRegistry.unregister(adapter);
        }
    }

    @Test
    void emptiedStandardDrawerWithLockEmptyRejectsNewPrototypeInSameTransaction() {
        FakeStandardDrawer iron = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 4, 128, true, false);
        FakeStandardGroup group = new FakeStandardGroup(new int[] { 0 }, false, true, iron);
        TransactionalItemStorage storage = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(group), group, reflector);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.extract(1, 4, tx).getCount());
            assertTrue(storage.getStackInSlot(1).isEmpty());
            assertEquals(2, storage.insert(1, new ItemStack(Items.GOLD_INGOT, 2), tx).getCount());
            assertEquals(2, storage.insert(0, new ItemStack(Items.GOLD_INGOT, 2), tx).getCount());
            assertTrue(tx.tryCommit());
        }

        assertTrue(iron.isEmpty());
        assertEquals(0, iron.count);
    }

    @Test
    void adapterIgnoresNonStorageDrawersHandlers() {
        Function<IItemHandler, @Nullable TransactionalItemStorage> adapter = StorageDrawersCompat.createAdapter(
                reflector);
        assertNull(adapter.apply(new ItemStackHandler(4)));
    }

    @NotNull
    private static IItemHandler mockShortExtractingSibling() {
        IItemHandler sibling = Mockito.mock(IItemHandler.class);
        when(sibling.getSlots()).thenReturn(1);
        when(sibling.getSlotLimit(0)).thenReturn(64);
        when(sibling.getStackInSlot(0)).thenReturn(new ItemStack(Items.DIAMOND, 2));
        when(sibling.extractItem(anyInt(), anyInt(), anyBoolean())).thenAnswer(inv -> {
            boolean simulate = inv.getArgument(2);
            int amount = inv.getArgument(1);
            return simulate ? new ItemStack(Items.DIAMOND, Math.min(amount, 2)) : ItemStack.EMPTY;
        });
        when(sibling.insertItem(anyInt(), any(ItemStack.class), anyBoolean())).thenAnswer(inv -> inv.getArgument(1));
        return sibling;
    }
}
