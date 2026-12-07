package gregtech.api.transfer.item;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.transfer.transaction.Transaction;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TwoPhaseCommitRollbackTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void extractPhaseFailurePreventsInsertionIntoInsertOnlyProxy() {
        ItemStackHandler importBacking = new ItemStackHandler(1);
        ItemHandlerProxy machineProxy = new ItemHandlerProxy(importBacking, new ItemStackHandler(0));
        TransferTestDoubles.ShortExtractingHandler flaky = new TransferTestDoubles.ShortExtractingHandler(true);
        TransactionalItemStorage storage = TransactionalItemStorage.of(new ItemHandlerList(machineProxy, flaky));

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, new ItemStack(Items.IRON_INGOT, 4), tx).isEmpty());
            assertEquals(2, storage.extract(1, 2, tx).getCount());
            assertFalse(tx.tryCommit());
            assertTrue(tx.wasAborted());
        }

        assertTrue(importBacking.getStackInSlot(0).isEmpty());
        assertEquals(2, flaky.realCount);
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }

    @Test
    void modifiableInsertOnlyHandlerRestoresPreInsertStackWhenLaterInsertFails() {
        ItemStackHandler insertOnlyModifiable = new ItemStackHandler(1) {

            @NotNull
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }
        };
        insertOnlyModifiable.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        IItemHandler failingInsert = new FailingRealInsertHandler();
        TransactionalItemStorage storage = TransactionalItemStorage.of(
                new ItemHandlerList(insertOnlyModifiable, failingInsert));

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, new ItemStack(Items.IRON_INGOT, 4), tx).isEmpty());
            assertTrue(storage.insert(1, new ItemStack(Items.GOLD_INGOT, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
            assertTrue(tx.wasAborted());
        }

        assertEquals(2, insertOnlyModifiable.getStackInSlot(0).getCount());
        assertEquals(Items.IRON_INGOT, insertOnlyModifiable.getStackInSlot(0).getItem());
    }

    private static final class FailingRealInsertHandler implements IItemHandler {

        @Override
        public int getSlots() { return 1; }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return simulate ? ItemStack.EMPTY : stack;
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }

        @Override
        public int getSlotLimit(int slot) { return 64; }
    }
}
