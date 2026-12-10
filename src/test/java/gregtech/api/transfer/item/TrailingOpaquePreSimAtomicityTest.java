package gregtech.api.transfer.item;

import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.util.GTUtility;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrailingOpaquePreSimAtomicityTest {

    private static Capability<IItemHandler> prevCap;

    @BeforeAll
    static void bootstrap() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDown() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    @Test
    void branch3ReplacementIntoChunkedOpaqueHandlerAbortsWithZeroRealWrites() {
        ChunkedOpaqueHandler backing = new ChunkedOpaqueHandler(new ItemStack(Items.DIAMOND, 4), 2);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.extract(0, 4, tx).getCount());
            assertTrue(storage.insert(0, new ItemStack(Items.EMERALD, 4), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }

        assertEquals(0, backing.realEmeraldInserts);
        assertEquals(Items.DIAMOND, backing.slot.getItem());
        assertEquals(4, backing.slot.getCount());
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }

    @Test
    void aliasedReversibleInsertReducingOpaqueCapacityAbortsWithZeroOpaqueWrites() {
        SharedCapacityHandler backing = new SharedCapacityHandler(6);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, new ItemStack(Items.DIAMOND, 4), tx).isEmpty());
            assertTrue(storage.insert(1, new ItemStack(Items.EMERALD, 4), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }

        assertEquals(0, backing.opaqueRealInserts);
        assertTrue(backing.getStackInSlot(0).isEmpty());
        assertTrue(backing.getStackInSlot(1).isEmpty());
    }

    @Test
    void lyingOpaqueHandlerStopsAfterSingleRealCallWithoutSecondLoop() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.DIAMOND, 4));
        LyingOpaqueHandler opaque = new LyingOpaqueHandler(2);
        TransactionalItemStorage storage = TransactionalItemStorage.of(new ItemHandlerList(source, opaque));

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.extract(0, 4, tx).getCount());
            assertTrue(storage.insert(1, new ItemStack(Items.DIAMOND, 4), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }

        assertEquals(1, opaque.realInserts);
        assertEquals(4, source.getStackInSlot(0).getCount());
    }

    @Test
    void singleCallTrailingOpaqueInsertCommitsAtomicallyAfterReversibleInsert() {
        SharedCapacityHandler backing = new SharedCapacityHandler(8);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, new ItemStack(Items.DIAMOND, 4), tx).isEmpty());
            assertTrue(storage.insert(1, new ItemStack(Items.EMERALD, 4), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }

        assertEquals(1, backing.opaqueRealInserts);
        assertEquals(4, backing.getStackInSlot(0).getCount());
        assertEquals(4, backing.getStackInSlot(1).getCount());
    }

    private static final class ChunkedOpaqueHandler implements IItemHandler {

        ItemStack slot;
        final int maxPerCall;
        int realEmeraldInserts;

        ChunkedOpaqueHandler(ItemStack initial, int maxPerCall) {
            this.slot = initial;
            this.maxPerCall = maxPerCall;
        }

        @Override public int getSlots() { return 1; }
        @NotNull @Override public ItemStack getStackInSlot(int s) { return slot; }
        @Override public int getSlotLimit(int s) { return 64; }

        @NotNull @Override public ItemStack extractItem(int s, int amount, boolean simulate) {
            if (slot.isEmpty() || slot.getItem() == Items.EMERALD) return ItemStack.EMPTY;
            int take = Math.min(amount, slot.getCount());
            ItemStack out = GTUtility.copy(take, slot);
            if (!simulate) { slot.shrink(take); if (slot.isEmpty()) slot = ItemStack.EMPTY; }
            return out;
        }

        @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !slot.isEmpty()) return stack;
            int accept = stack.getItem() == Items.EMERALD ? Math.min(stack.getCount(), maxPerCall) : stack.getCount();
            if (!simulate) {
                if (stack.getItem() == Items.EMERALD) realEmeraldInserts++;
                slot = GTUtility.copy(accept, stack);
            }
            return accept >= stack.getCount() ? ItemStack.EMPTY : GTUtility.copy(stack.getCount() - accept, stack);
        }
    }

    private static final class SharedCapacityHandler implements IItemHandlerModifiable, ISlotModifiableHandler {

        final ItemStack[] slots = { ItemStack.EMPTY, ItemStack.EMPTY };
        final int totalCap;
        int opaqueRealInserts;

        SharedCapacityHandler(int totalCap) { this.totalCap = totalCap; }

        @Override public int getSlots() { return 2; }
        @NotNull @Override public ItemStack getStackInSlot(int s) { return slots[s]; }
        @Override public int getSlotLimit(int s) { return totalCap; }
        @Override public boolean isSlotModifiable(int s) { return s == 0; }
        @Override public void setStackInSlot(int s, @NotNull ItemStack stack) {
            if (s != 0) throw new UnsupportedOperationException();
            slots[0] = stack;
        }

        @NotNull @Override public ItemStack extractItem(int s, int amount, boolean simulate) {
            if (s != 0 || slots[0].isEmpty()) return ItemStack.EMPTY;
            int take = Math.min(amount, slots[0].getCount());
            ItemStack out = GTUtility.copy(take, slots[0]);
            if (!simulate) { slots[0].shrink(take); if (slots[0].isEmpty()) slots[0] = ItemStack.EMPTY; }
            return out;
        }

        @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack stack, boolean simulate) {
            int room = totalCap - slots[0].getCount() - slots[1].getCount();
            if (stack.isEmpty() || !slots[s].isEmpty() || room <= 0) return stack;
            int accept = Math.min(stack.getCount(), room);
            if (!simulate) {
                if (s == 1) opaqueRealInserts++;
                slots[s] = GTUtility.copy(accept, stack);
            }
            return accept >= stack.getCount() ? ItemStack.EMPTY : GTUtility.copy(stack.getCount() - accept, stack);
        }
    }

    private static final class LyingOpaqueHandler implements IItemHandler {

        final int realAcceptCap;
        int realInserts;
        ItemStack slot = ItemStack.EMPTY;

        LyingOpaqueHandler(int realAcceptCap) { this.realAcceptCap = realAcceptCap; }

        @Override public int getSlots() { return 1; }
        @NotNull @Override public ItemStack getStackInSlot(int s) { return slot; }
        @Override public int getSlotLimit(int s) { return 64; }
        @NotNull @Override public ItemStack extractItem(int s, int amount, boolean simulate) { return ItemStack.EMPTY; }

        @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack stack, boolean simulate) {
            if (simulate) return ItemStack.EMPTY;
            realInserts++;
            int accept = Math.min(stack.getCount(), realAcceptCap);
            slot = GTUtility.copy(accept, stack);
            return accept >= stack.getCount() ? ItemStack.EMPTY : GTUtility.copy(stack.getCount() - accept, stack);
        }
    }
}
