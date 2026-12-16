package gregtech.api.transfer.item;

import gregtech.api.transfer.transaction.Transaction;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverlayInsertExtractEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void accessorsBoundsAndClosedTransactionValidationWork() {
        ItemStackHandler backing = new ItemStackHandler(2) {
            @Override public int getSlotLimit(int slot) { return slot == 0 ? 16 : 64; }
        };
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 16));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);
        assertSame(backing, storage.getBacking());
        assertEquals(0, storage.getSlotLimit(-1));
        assertEquals(0, storage.getSlotLimit(2));
        assertEquals(16, storage.getSlotLimit(0));
        assertTrue(storage.getStackInSlot(-1).isEmpty() && storage.getStackInSlot(2).isEmpty());
        assertTrue(storage.getStackInSlot(1).isEmpty());

        Transaction closed = Transaction.openOuter();
        closed.abort();
        assertThrows(IllegalStateException.class, () -> storage.extract(0, 0, closed));
        assertThrows(IllegalStateException.class, () -> storage.insert(0, ItemStack.EMPTY, closed));
    }

    @Test
    void invalidSlotsEmptyStacksFullSlotsAndIsItemValidAreRejected() {
        ItemStackHandler backing = new ItemStackHandler(2) {
            @Override public int getSlotLimit(int slot) { return slot == 0 ? 16 : 64; }
            @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return stack.getItem() != Items.COAL;
            }
        };
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 16));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.extract(-1, 1, tx).isEmpty() && storage.extract(2, 1, tx).isEmpty());
            assertTrue(storage.extract(0, 0, tx).isEmpty() && storage.extract(1, 1, tx).isEmpty());
            assertTrue(storage.insert(0, ItemStack.EMPTY, tx).isEmpty());
            assertEquals(2, storage.insert(-1, new ItemStack(Items.DIAMOND, 2), tx).getCount());
            assertEquals(2, storage.insert(2, new ItemStack(Items.DIAMOND, 2), tx).getCount());
            assertEquals(2, storage.insert(1, new ItemStack(Items.COAL, 2), tx).getCount());
            assertEquals(2, storage.insert(0, new ItemStack(Items.IRON_INGOT, 2), tx).getCount());
            assertEquals(16, storage.extract(0, 16, tx).getCount());
            assertEquals(16, storage.getSlotLimit(0));
            assertTrue(storage.getStackInSlot(0).isEmpty() && storage.extract(0, 1, tx).isEmpty());
        }
    }

    @Test
    void extractHandlesLargeStackReserveCapsAndVirtualBonus() {
        OverlayItemHandlerStorage blocked = new OverlayItemHandlerStorage(largeStackHandler(100, 0));
        OverlayItemHandlerStorage capped = new OverlayItemHandlerStorage(largeStackHandler(100, 30));
        OverlayItemHandlerStorage full = new OverlayItemHandlerStorage(largeStackHandler(100, 64));
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(blocked.extract(0, 80, tx).isEmpty());
            assertEquals(30, capped.extract(0, 70, tx).getCount());
            assertTrue(capped.extract(0, 70, tx).isEmpty());
            assertEquals(64, full.extract(0, 64, tx).getCount());
            assertEquals(36, full.extract(0, 70, tx).getCount());
            assertTrue(full.extract(0, 1, tx).isEmpty());
        }
    }

    @Test
    void extractDrawsFromVirtualBonusBeforeProbingRestrictedBacking() {
        ItemStackHandler backing = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                return super.extractItem(s, Math.min(a, 2), sim);
            }
        };
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, new ItemStack(Items.IRON_INGOT, 3), tx).isEmpty());
            assertEquals(2, storage.extract(0, 2, tx).getCount());
            assertEquals(3, storage.extract(0, 4, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(2, backing.getStackInSlot(0).getCount());
    }

    @Test
    void insertHandlesPartialSimCapExtraGrowthAndReplacementCap() {
        ItemStackHandler backing = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (s == 0 && st.getCount() > 5) {
                    ItemStack rem = super.insertItem(s, new ItemStack(st.getItem(), 5), sim);
                    return new ItemStack(st.getItem(), st.getCount() - 5 + rem.getCount());
                }
                return super.insertItem(s, st, sim);
            }
        };
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        backing.setStackInSlot(1, new ItemStack(Items.DIAMOND, 4));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.extract(0, 4, tx).getCount());
            assertEquals(1, storage.insert(0, new ItemStack(Items.IRON_INGOT, 10), tx).getCount());
            assertEquals(4, storage.extract(1, 4, tx).getCount());
            assertTrue(storage.insert(1, new ItemStack(Items.EMERALD, 30), tx).isEmpty());
            assertEquals(6, storage.insert(1, new ItemStack(Items.EMERALD, 40), tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(15, backing.getStackInSlot(0).getCount());
        assertEquals(64, backing.getStackInSlot(1).getCount());
    }

    @Test
    void refillChecksInsertPermissionBelowNormalCapAndHonorsValidateReturnedStock() {
        ItemStackHandler noInsert = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
        };
        noInsert.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        noInsert.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 64));
        AtomicInteger borrowedArg = new AtomicInteger();
        boolean[] allowReturned = { false };
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(noInsert) {
            @Override protected boolean validateReturnedStock(int slot, @NotNull ItemStack orig, int amount) {
                borrowedArg.set(amount); return allowReturned[0];
            }
        };
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.extract(0, 4, tx).getCount());
            assertEquals(2, storage.insert(0, new ItemStack(Items.IRON_INGOT, 2), tx).getCount());
            assertEquals(10, storage.extract(1, 10, tx).getCount());
            assertTrue(storage.insert(1, new ItemStack(Items.IRON_INGOT, 10), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(10, borrowedArg.get());
        allowReturned[0] = true;
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(5, storage.extract(1, 5, tx).getCount());
            assertTrue(storage.insert(1, new ItemStack(Items.IRON_INGOT, 2), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(5, borrowedArg.get());
        assertEquals(61, noInsert.getStackInSlot(1).getCount());
    }

    private static IItemHandler largeStackHandler(int count, int simExtractCap) {
        return new IItemHandler() {
            @Override public int getSlots() { return 1; }
            @NotNull @Override public ItemStack getStackInSlot(int s) { return new ItemStack(Items.IRON_INGOT, count); }
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
            @Override public int getSlotLimit(int s) { return 200; }
            @NotNull @Override public ItemStack extractItem(int s, int amount, boolean sim) {
                int take = Math.min(amount, simExtractCap);
                return take <= 0 ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, take);
            }
        };
    }
}
