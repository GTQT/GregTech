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

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamicBoundsTransactionalStorageTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void compositeClipsGrowingAndShrinkingChildrenWithoutSegmentOverlap() {
        DynamicHandler first = new DynamicHandler(2);
        first.setStackInSlot(0, new ItemStack(Items.COAL, 4));
        first.setStackInSlot(1, new ItemStack(Items.COAL, 6));
        ItemStackHandler second = new ItemStackHandler(1);
        second.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 3));

        ItemHandlerList list = new ItemHandlerList(first, second);
        first.liveSlots = 5;
        CompositeTransactionalItemStorage grown = CompositeTransactionalItemStorage.fromItemHandlerList(list);
        assertEquals(3, grown.getSlots());
        assertEquals(Items.GOLD_INGOT, grown.getStackInSlot(2).getItem());

        first.liveSlots = 1;
        CompositeTransactionalItemStorage shrunk = CompositeTransactionalItemStorage.fromItemHandlerList(list);
        assertEquals(3, shrunk.getSlots());
        assertEquals(4, shrunk.getStackInSlot(0).getCount());
        assertTrue(shrunk.getStackInSlot(1).isEmpty());
        assertEquals(0, shrunk.getSlotLimit(1));
        assertEquals(Items.GOLD_INGOT, shrunk.getStackInSlot(2).getItem());
    }

    @Test
    void overlayCommitAbortsWhenBackingShrinksBeforeCommit() {
        DynamicHandler backing = new DynamicHandler(2);
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        backing.setStackInSlot(1, new ItemStack(Items.DIAMOND, 2));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(1, 2, tx).getCount());
            backing.liveSlots = 1;
            assertFalse(tx.tryCommit());
        }
        assertEquals(4, backing.getStackInSlot(0).getCount());
    }

    @Test
    void overlayCommitAbortsAndDrainsOverflowWhenBackingShrinksMidCommit() {
        DynamicHandler midShrink = new DynamicHandler(2) {
            @NotNull
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                ItemStack res = super.extractItem(slot, amount, simulate);
                if (!simulate && slot == 0) liveSlots = 0;
                return res;
            }
        };
        midShrink.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        midShrink.setStackInSlot(1, new ItemStack(Items.DIAMOND, 2));
        OverlayItemHandlerStorage midStorage = new OverlayItemHandlerStorage(midShrink);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(3, midStorage.extract(0, 3, tx).getCount());
            assertEquals(2, midStorage.extract(1, 2, tx).getCount());
            assertFalse(tx.tryCommit());
        }
        List<ItemStack> overflow = midStorage.drainRollbackOverflow();
        assertEquals(1, overflow.size());
        assertEquals(3, overflow.get(0).getCount());
    }

    @Test
    void overlayRollbackOnDirectlyWrappedMixedItemHandlerListDoesNotThrow() {
        ItemStackHandler backingA = new ItemStackHandler(1);
        ItemHandlerDelegate insertOnly = new ItemHandlerDelegate(backingA) {
            @NotNull
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }
        };
        IItemHandler failingSecond = new ItemHandlerDelegate(new ItemStackHandler(1)) {
            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return simulate ? ItemStack.EMPTY : stack;
            }
        };

        ItemHandlerList mixed = new ItemHandlerList(insertOnly, failingSecond);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(mixed);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, new ItemStack(Items.DIAMOND, 4), tx).isEmpty());
            assertTrue(storage.insert(1, new ItemStack(Items.EMERALD, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(4, backingA.getStackInSlot(0).getCount());
    }

    private static class DynamicHandler extends ItemStackHandler {

        int liveSlots;

        DynamicHandler(int initialSlots) {
            super(Math.max(initialSlots, 5));
            this.liveSlots = initialSlots;
        }

        @Override
        public int getSlots() {
            return liveSlots;
        }
    }
}
