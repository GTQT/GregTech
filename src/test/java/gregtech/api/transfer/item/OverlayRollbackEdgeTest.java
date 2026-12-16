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
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class OverlayRollbackEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void commitExtractsManyModifiedSlotsInAscendingOrder() {
        List<Integer> order = new ArrayList<>();
        ItemStackHandler multi = new ItemStackHandler(16) {
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                if (!sim) order.add(s);
                return super.extractItem(s, a, sim);
            }
        };
        int[] slots = { 15, 7, 2, 1, 0 };
        for (int idx : slots) multi.setStackInSlot(idx, new ItemStack(Items.COAL, 2));
        OverlayItemHandlerStorage sorted = new OverlayItemHandlerStorage(multi);
        try (Transaction tx = Transaction.openOuter()) {
            for (int idx : slots) assertEquals(1, sorted.extract(idx, 1, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(Arrays.asList(0, 1, 2, 7, 15), order);
    }

    @Test
    void overExtractAbortsAndAccumulatesMultipleRollbackOverflowRecords() {
        ItemStackHandler overExt = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                return (!sim && s == 1) ? new ItemStack(Items.IRON_INGOT, 3) : super.extractItem(s, a, sim);
            }
        };
        overExt.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 2));
        overExt.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 3));
        OverlayItemHandlerStorage ov = new OverlayItemHandlerStorage(overExt);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, ov.extract(0, 2, tx).getCount());
            assertEquals(1, ov.extract(1, 1, tx).getCount());
            assertFalse(tx.tryCommit());
        }
        assertEquals(2, ov.drainRollbackOverflow().size());
    }

    @Test
    void rollbackExtractLoopsAcrossMultiCallAndReinsertsOverExtractExcess() {
        ItemStackHandler multiPull = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                return super.extractItem(s, Math.min(a, 2), sim);
            }
        };
        multiPull.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        ItemStackHandler overPull = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                return sim ? super.extractItem(s, a, true) : super.extractItem(s, a + 2, false);
            }
        };
        overPull.setStackInSlot(0, new ItemStack(Items.COAL, 3));
        OverlayItemHandlerStorage a = new OverlayItemHandlerStorage(multiPull);
        OverlayItemHandlerStorage b = new OverlayItemHandlerStorage(overPull);
        OverlayItemHandlerStorage fail = new OverlayItemHandlerStorage(failRealInsertHandler());
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(a.insert(0, new ItemStack(Items.IRON_INGOT, 4), tx).isEmpty());
            assertTrue(b.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertTrue(fail.insert(0, new ItemStack(Items.DIAMOND, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(3, multiPull.getStackInSlot(0).getCount());
        assertEquals(3, overPull.getStackInSlot(0).getCount());
    }

    @Test
    void modifiableFallbackRestoresPartialTargetWhenExternalAddedExtraItems() {
        ItemStackHandler modPartial = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) { return ItemStack.EMPTY; }
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                ItemStack rem = super.insertItem(s, st, sim);
                if (!sim) setStackInSlot(s, new ItemStack(st.getItem(), 9));
                return rem;
            }
        };
        modPartial.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 2));
        OverlayItemHandlerStorage c = new OverlayItemHandlerStorage(modPartial);
        OverlayItemHandlerStorage fail = new OverlayItemHandlerStorage(failRealInsertHandler());
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(c.insert(0, new ItemStack(Items.GOLD_INGOT, 4), tx).isEmpty());
            assertTrue(fail.insert(0, new ItemStack(Items.DIAMOND, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(5, modPartial.getStackInSlot(0).getCount());
    }

    @Test
    void rollbackExtractBreaksOnEmptiedMutatedAndShrunkSlots() {
        ItemStackHandler emptied = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (!sim) setStackInSlot(s, s == 0 ? ItemStack.EMPTY : new ItemStack(Items.COAL, 5));
                return ItemStack.EMPTY;
            }
        };
        ItemStackHandler shrunk = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return ItemStack.EMPTY; }
        };
        shrunk.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        OverlayItemHandlerStorage s1 = new OverlayItemHandlerStorage(emptied);
        OverlayItemHandlerStorage s2 = new OverlayItemHandlerStorage(shrunk);
        OverlayItemHandlerStorage fail = new OverlayItemHandlerStorage(failRealInsertHandler());
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(s1.insert(0, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(s1.insert(1, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(s2.insert(0, new ItemStack(Items.IRON_INGOT, 2), tx).isEmpty());
            assertTrue(fail.insert(0, new ItemStack(Items.GOLD_INGOT, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(4, shrunk.getStackInSlot(0).getCount());
    }

    @Test
    void rollbackExtractBreaksWhenNonModifiableReturnsEmptyExtract() {
        int[] coalCount = { 6 };
        IItemHandler nonMod = Mockito.mock(IItemHandler.class);
        when(nonMod.getSlots()).thenReturn(1);
        when(nonMod.getSlotLimit(0)).thenReturn(64);
        when(nonMod.isItemValid(anyInt(), any())).thenReturn(true);
        when(nonMod.getStackInSlot(0)).thenAnswer(inv -> new ItemStack(Items.COAL, coalCount[0]));
        when(nonMod.extractItem(anyInt(), anyInt(), anyBoolean())).thenAnswer(inv ->
                (Boolean) inv.getArgument(2) ? new ItemStack(Items.COAL, 1) : ItemStack.EMPTY);
        when(nonMod.insertItem(anyInt(), any(), anyBoolean())).thenAnswer(inv -> {
            if (!(Boolean) inv.getArgument(2)) coalCount[0] += ((ItemStack) inv.getArgument(1)).getCount();
            return ItemStack.EMPTY;
        });
        OverlayItemHandlerStorage s = new OverlayItemHandlerStorage(nonMod);
        OverlayItemHandlerStorage fail = new OverlayItemHandlerStorage(failRealInsertHandler());
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(s.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertTrue(fail.insert(0, new ItemStack(Items.GOLD_INGOT, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(8, coalCount[0]);
    }

    private static IItemHandler failRealInsertHandler() {
        return new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                return sim ? ItemStack.EMPTY : st;
            }
        };
    }
}
