package gregtech.api.capability.impl;

import gregtech.api.transfer.item.CompositeTransactionalItemStorage;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.item.TransactionalItemStorageRegistry;
import gregtech.api.transfer.transaction.Transaction;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamicItemHandlerListAndTransactionTest {

    @BeforeAll
    static void initializeItems() {
        Bootstrap.register();
    }

    @Test
    void shrinkBeforeFirstSlotAccessKeepsFollowingChestAtItsOriginalOffset() {
        SlotLimitedHandler dynamic = new SlotLimitedHandler();
        ItemStackHandler chest = chestWithCoal(5);
        ItemHandlerList handlers = new ItemHandlerList(dynamic, chest);
        dynamic.visibleSlots = 0;

        assertEquals(3, handlers.getSlots());
        assertEquals(2, handlers.getSlotCount(dynamic));
        assertEquals(0, handlers.getSlotCount(new ItemStackHandler()));
        assertTrue(handlers.getStackInSlot(0).isEmpty());
        assertEquals(0, handlers.getSlotLimit(1));
        ItemStack coal = new ItemStack(Items.COAL);
        handlers.setStackInSlot(0, coal);
        assertSame(coal, handlers.insertItem(1, coal, false));
        assertTrue(handlers.extractItem(0, 1, false).isEmpty());
        assertEquals(5, handlers.getStackInSlot(2).getCount());

        TransactionalItemStorage storage = CompositeTransactionalItemStorage.fromItemHandlerList(handlers);
        assertEquals(3, storage.getSlots());
        assertTrue(storage.getStackInSlot(1).isEmpty());
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.extract(0, 1, tx).isEmpty());
            assertEquals(2, storage.extract(2, 2, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(3, chest.getStackInSlot(0).getCount());
    }

    @Test
    void growthWithinTwoNestedListsDoesNotOverlapFollowingChests() {
        SlotLimitedHandler dynamic = new SlotLimitedHandler();
        dynamic.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 4));
        ItemStackHandler innerChest = chestWithCoal(5);
        ItemStackHandler outerChest = chestWithCoal(6);
        ItemHandlerList inner = new ItemHandlerList(dynamic, innerChest);
        ItemHandlerList outer = new ItemHandlerList(inner, outerChest);
        dynamic.visibleSlots = 4;
        dynamic.setStackInSlot(2, new ItemStack(Items.GOLD_INGOT, 7));
        dynamic.setStackInSlot(3, new ItemStack(Items.GOLD_INGOT, 8));

        TransactionalItemStorage storage = CompositeTransactionalItemStorage.fromItemHandlerList(outer);
        assertEquals(4, storage.getSlots());
        try (Transaction tx = Transaction.openOuter()) {
            for (int slot = 1; slot < outer.getSlots(); slot++) {
                ItemStack expected = outer.getStackInSlot(slot);
                assertTrue(ItemStack.areItemStacksEqual(expected, storage.getStackInSlot(slot)));
                assertTrue(ItemStack.areItemStacksEqual(expected, storage.extract(slot, expected.getCount(), tx)));
            }
            assertTrue(tx.tryCommit());
        }
        assertTrue(dynamic.getStackInSlot(1).isEmpty());
        assertTrue(innerChest.getStackInSlot(0).isEmpty());
        assertTrue(outerChest.getStackInSlot(0).isEmpty());
        assertEquals(7, dynamic.getStackInSlot(2).getCount());
        assertEquals(8, dynamic.getStackInSlot(3).getCount());
    }

    @Test
    void flattenedAdapterKeepsOnlySegmentsAndSlotsWithinItsAllocation() {
        SlotLimitedHandler dynamic = new SlotLimitedHandler();
        ItemHandlerList outer = new ItemHandlerList(dynamic, chestWithCoal(5));
        dynamic.visibleSlots = 4;
        ItemStackHandler firstSegment = chestWithCoal(1);
        ItemStackHandler clippedSegment = new ItemStackHandler(2);
        clippedSegment.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 6));
        CompositeTransactionalItemStorage adapted = CompositeTransactionalItemStorage.fromItemHandlerList(
                new ItemHandlerList(firstSegment, clippedSegment, chestWithCoal(4)));
        Function<IItemHandler, TransactionalItemStorage> adapter = handler -> handler == dynamic ? adapted : null;
        TransactionalItemStorageRegistry.register(adapter);
        try {
            TransactionalItemStorage storage = CompositeTransactionalItemStorage.fromItemHandlerList(outer);
            try (Transaction tx = Transaction.openOuter()) {
                ItemStack extracted = storage.extract(2, 2, tx);
                assertSame(Items.COAL, extracted.getItem());
                assertEquals(2, extracted.getCount());
                assertTrue(tx.tryCommit());
            }
            assertEquals(3, outer.getStackInSlot(2).getCount());
            assertEquals(6, clippedSegment.getStackInSlot(1).getCount());
        } finally {
            TransactionalItemStorageRegistry.unregister(adapter);
        }
    }

    @Test
    void shrinkAfterSimulatedExtractionAbortsAndRestoresAnEarlierExtraction() {
        SlotLimitedHandler dynamic = new SlotLimitedHandler();
        dynamic.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 4));
        ItemStackHandler chest = chestWithCoal(5);
        TransactionalItemStorage storage = TransactionalItemStorage.of(new ItemHandlerList(chest, dynamic));

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(0, 2, tx).getCount());
            assertEquals(3, storage.extract(2, 3, tx).getCount());
            dynamic.visibleSlots = 0;
            assertFalse(tx.tryCommit());
            assertTrue(tx.wasAborted());
        }
        dynamic.visibleSlots = 2;
        assertEquals(5, chest.getStackInSlot(0).getCount());
        assertEquals(4, dynamic.getStackInSlot(1).getCount());
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void shrinkAfterSimulatedInsertionAbortsAndReturnsItemsToTheirSource(boolean shrinkDuringCommit) {
        SlotLimitedHandler dynamic = new SlotLimitedHandler();
        ItemStackHandler chest = new ItemStackHandler(1) {

            @Override
            protected void onContentsChanged(int slot) {
                if (shrinkDuringCommit && getStackInSlot(slot).getCount() < 5) dynamic.visibleSlots = 0;
            }
        };
        chest.setStackInSlot(0, new ItemStack(Items.COAL, 5));
        TransactionalItemStorage storage = TransactionalItemStorage.of(new ItemHandlerList(chest, dynamic));

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(1, new ItemStack(Items.COAL, 3), tx).isEmpty());
            assertEquals(3, storage.extract(0, 3, tx).getCount());
            if (!shrinkDuringCommit) dynamic.visibleSlots = 0;
            assertFalse(tx.tryCommit());
            assertTrue(tx.wasAborted());
        }
        assertEquals(0, dynamic.getSlots());
        dynamic.visibleSlots = 2;
        assertEquals(5, chest.getStackInSlot(0).getCount());
        assertTrue(dynamic.getStackInSlot(0).isEmpty());
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }

    private static ItemStackHandler chestWithCoal(int count) {
        ItemStackHandler chest = new ItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(Items.COAL, count));
        return chest;
    }

    private static final class SlotLimitedHandler extends ItemStackHandler {

        private int visibleSlots = 2;

        private SlotLimitedHandler() {
            super(4);
        }

        @Override
        public int getSlots() {
            return visibleSlots;
        }

        @Override
        protected void validateSlotIndex(int slot) {
            if (slot < 0 || slot >= visibleSlots) {
                throw new IndexOutOfBoundsException("Slot " + slot + " outside live range " + visibleSlots);
            }
        }
    }
}
