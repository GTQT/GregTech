package gregtech.api.transfer.item;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.transaction.Transaction;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompositeAndRegistryItemStorageTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void registryDispatchesCustomAdapterAndFallsBackWhenUnmatched() {
        ItemStackHandler special = new ItemStackHandler(1);
        ItemStackHandler plain = new ItemStackHandler(1);
        TransferTestDoubles.PooledFakeStorage customStorage = new TransferTestDoubles.PooledFakeStorage(9);
        Function<IItemHandler, TransactionalItemStorage> adapter = h -> h == special ? customStorage : null;

        TransactionalItemStorageRegistry.register(adapter);
        try {
            assertSame(customStorage, TransactionalItemStorage.of(special));
            assertInstanceOf(OverlayItemHandlerStorage.class, TransactionalItemStorage.of(plain));
        } finally {
            assertTrue(TransactionalItemStorageRegistry.unregister(adapter));
        }
        assertInstanceOf(OverlayItemHandlerStorage.class, TransactionalItemStorage.of(special));
    }

    @Test
    void nestedItemHandlerListAndDelegateRouteToPerChildAdapters() {
        ItemStackHandler chest = new ItemStackHandler(2);
        chest.setStackInSlot(0, new ItemStack(Items.COAL, 4));
        ItemStackHandler drawerMarker = new ItemStackHandler(2);
        TransferTestDoubles.PooledFakeStorage drawerStorage = new TransferTestDoubles.PooledFakeStorage(9);
        Function<IItemHandler, TransactionalItemStorage> adapter = h -> h == drawerMarker ? drawerStorage : null;

        ItemHandlerList inner = new ItemHandlerList(new ItemHandlerDelegate(drawerMarker));
        ItemHandlerList outer = new ItemHandlerList(chest, inner);

        TransactionalItemStorageRegistry.register(adapter);
        try {
            TransactionalItemStorage composite = TransactionalItemStorage.of(outer);
            assertEquals(4, composite.getSlots());

            try (Transaction tx = Transaction.openOuter()) {
                assertEquals(1, composite.extract(0, 1, tx).getCount());
                assertEquals(1, composite.extract(2, 1, tx).getCount());
                assertTrue(composite.extract(3, 1, tx).isEmpty());
                assertEquals(4, chest.getStackInSlot(0).getCount());
                assertEquals(9, drawerStorage.realBaseUnits);
            }
            assertEquals(9, drawerStorage.realBaseUnits);
        } finally {
            TransactionalItemStorageRegistry.unregister(adapter);
        }
    }

    @Test
    void filteredDelegateSubclassPreservesAccessControl() {
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        ItemHandlerDelegate blocked = new ItemHandlerDelegate(backing) {

            @NotNull
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }
        };

        TransactionalItemStorage storage = TransactionalItemStorage.of(blocked);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.extract(0, 1, tx).isEmpty());
        }
        assertEquals(4, backing.getStackInSlot(0).getCount());
    }

    @Test
    void multiChildCommitFailureRollsBackPriorCommittedChild() {
        ItemStackHandler chest = new ItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        TransferTestDoubles.ShortExtractingHandler failing = new TransferTestDoubles.ShortExtractingHandler(true);
        ItemHandlerList combined = new ItemHandlerList(chest, failing);
        TransactionalItemStorage storage = TransactionalItemStorage.of(combined);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(0, 2, tx).getCount());
            assertEquals(2, storage.extract(1, 2, tx).getCount());
            assertFalse(tx.tryCommit());
            assertTrue(tx.wasAborted());
        }

        assertEquals(5, chest.getStackInSlot(0).getCount());
        assertEquals(2, failing.realCount);
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }
}
