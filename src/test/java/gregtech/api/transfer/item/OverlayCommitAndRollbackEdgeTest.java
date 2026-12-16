package gregtech.api.transfer.item;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.transfer.transaction.Transaction;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverlayCommitAndRollbackEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void nestedAbortClearsModifiedSlotsAndCommitExtractsInAscendingSlotOrder() {
        List<Integer> extractedSlots = new ArrayList<>();
        ItemStackHandler backing = new ItemStackHandler(4) {
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                if (!sim) extractedSlots.add(s);
                return super.extractItem(s, a, sim);
            }
        };
        backing.setStackInSlot(0, new ItemStack(Items.COAL, 3));
        backing.setStackInSlot(2, new ItemStack(Items.GOLD_INGOT, 3));
        backing.setStackInSlot(3, new ItemStack(Items.IRON_INGOT, 3));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);
        try (Transaction outer = Transaction.openOuter()) {
            assertEquals(1, storage.extract(3, 1, outer).getCount());
            try (Transaction inner = outer.openNested()) {
                assertEquals(1, storage.extract(2, 1, inner).getCount());
                inner.abort();
            }
            assertEquals(3, storage.getStackInSlot(2).getCount());
            assertEquals(1, storage.extract(0, 1, outer).getCount());
            assertTrue(outer.tryCommit());
        }
        assertEquals(Arrays.asList(0, 3), extractedSlots);
        assertEquals(3, backing.getStackInSlot(2).getCount());
    }

    @Test
    void prePhaseOneMultipleOpaqueInsertionsAbortBeforeAnyRealExtractionRuns() {
        AtomicInteger realExtracts = new AtomicInteger();
        ItemStackHandler source = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                if (!sim) realExtracts.incrementAndGet();
                return super.extractItem(s, a, sim);
            }
        };
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        IItemHandler opaqueMulti = opaqueHandler(2, new ItemStack(Items.DIAMOND, 2), ItemStack.EMPTY);
        OverlayItemHandlerStorage srcStorage = new OverlayItemHandlerStorage(source);
        OverlayItemHandlerStorage dstStorage = new OverlayItemHandlerStorage(opaqueMulti);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, srcStorage.extract(0, 4, tx).getCount());
            assertTrue(dstStorage.insert(0, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(dstStorage.insert(1, new ItemStack(Items.GOLD_INGOT, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(0, realExtracts.get());
        assertEquals(8, source.getStackInSlot(0).getCount());
    }

    @Test
    void wrongExtractFailsCommitAndRollbackReinsertsExtractedIntoAlternateSlot() {
        ItemStackHandler badExtract = new ItemStackHandler(4) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                return s == 0 ? st : super.insertItem(s, st, sim);
            }
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                return (!sim && s == 1) ? new ItemStack(Items.COAL, 1) : super.extractItem(s, a, sim);
            }
        };
        badExtract.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        badExtract.setStackInSlot(1, new ItemStack(Items.DIAMOND, 2));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(badExtract);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(0, 2, tx).getCount());
            assertEquals(1, storage.extract(1, 1, tx).getCount());
            assertFalse(tx.tryCommit());
        }
        assertEquals(Items.COAL, badExtract.getStackInSlot(2).getItem());
        assertEquals(Items.IRON_INGOT, badExtract.getStackInSlot(3).getItem());
        assertEquals(2, badExtract.getStackInSlot(3).getCount());
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }

    @Test
    void partialChunkInsertFailsAndRollsBackFirstChunkThroughNonZeroOffsetList() {
        int[] calls = { 0 };
        ItemStackHandler chunked = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (sim) return ItemStack.EMPTY;
                if (++calls[0] == 1) {
                    super.insertItem(s, new ItemStack(st.getItem(), 2), false);
                    return new ItemStack(st.getItem(), st.getCount() - 2);
                }
                return st;
            }
        };
        chunked.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 3));
        ItemHandlerList wrapped = new ItemHandlerList(new ItemStackHandler(2), chunked);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(wrapped);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(3, new ItemStack(Items.IRON_INGOT, 5), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(3, chunked.getStackInSlot(1).getCount());
    }

    @Test
    void handlerReversibilityUnwrapsDualProxyTransparentDelegateAndChecksLimit() {
        ItemStackHandler backing = new ItemStackHandler(1);
        ItemStack diamond = new ItemStack(Items.DIAMOND);
        DualHandler dual = new DualHandler(backing, new FluidTank(1000), false);
        assertTrue(OverlayItemHandlerStorage.isHandlerSlotReversible(dual, 0, diamond, 1));
        assertFalse(OverlayItemHandlerStorage.isHandlerSlotReversible(
                new ItemHandlerProxy(new ItemStackHandler(0), backing), 0, diamond, 1));
        assertTrue(OverlayItemHandlerStorage.isHandlerSlotReversible(new ItemHandlerDelegate(backing), 0, diamond, 1, true));
        assertTrue(OverlayItemHandlerStorage.isHandlerSlotReversible(new TransparentFilter(backing), 0, diamond, 1, true));
        assertFalse(OverlayItemHandlerStorage.isHandlerSlotReversible(new ItemHandlerDelegate(backing) {}, 0, diamond, 1, true));
        IItemHandler capped = Mockito.mock(IItemHandler.class);
        Mockito.when(capped.getSlots()).thenReturn(1);
        Mockito.when(capped.getSlotLimit(0)).thenReturn(10);
        Mockito.when(capped.getStackInSlot(0)).thenReturn(new ItemStack(Items.DIAMOND, 8));
        Mockito.when(capped.extractItem(0, 1, true)).thenReturn(diamond);
        assertTrue(OverlayItemHandlerStorage.isHandlerSlotReversible(capped, 0, diamond, 2));
        assertFalse(OverlayItemHandlerStorage.isHandlerSlotReversible(capped, 0, diamond, 3));
        Mockito.when(capped.extractItem(0, 1, true)).thenReturn(new ItemStack(Items.COAL, 1));
        assertFalse(OverlayItemHandlerStorage.isHandlerSlotReversible(capped, 0, diamond, 1));
    }

    @Test
    void rollbackExtractHandlesWrongItemOverExtractAndModifiableFallback() {
        ItemStackHandler tricky = new ItemStackHandler(1) {
            int n;
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                if (sim) return ItemStack.EMPTY;
                return (++n == 1) ? new ItemStack(Items.COAL, 1) : ItemStack.EMPTY;
            }
        };
        tricky.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        IItemHandler failing = new ItemHandlerDelegate(new ItemStackHandler(1)) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                return sim ? ItemStack.EMPTY : st;
            }
        };
        OverlayItemHandlerStorage s1 = new OverlayItemHandlerStorage(tricky);
        OverlayItemHandlerStorage s2 = new OverlayItemHandlerStorage(failing);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(s1.insert(0, new ItemStack(Items.IRON_INGOT, 4), tx).isEmpty());
            assertTrue(s2.insert(0, new ItemStack(Items.DIAMOND, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(2, tricky.getStackInSlot(0).getCount());
    }

    private static IItemHandler opaqueHandler(int size, ItemStack... initial) {
        ItemStack[] slots = new ItemStack[size];
        for (int i = 0; i < size; i++) slots[i] = i < initial.length ? initial[i] : ItemStack.EMPTY;
        IItemHandler h = Mockito.mock(IItemHandler.class);
        Mockito.when(h.getSlots()).thenReturn(size);
        Mockito.when(h.getSlotLimit(Mockito.anyInt())).thenReturn(64);
        Mockito.when(h.isItemValid(Mockito.anyInt(), Mockito.any())).thenReturn(true);
        Mockito.when(h.getStackInSlot(Mockito.anyInt())).thenAnswer(inv -> slots[(Integer) inv.getArgument(0)]);
        Mockito.when(h.extractItem(Mockito.anyInt(), Mockito.anyInt(), Mockito.anyBoolean())).thenReturn(ItemStack.EMPTY);
        Mockito.when(h.insertItem(Mockito.anyInt(), Mockito.any(), Mockito.anyBoolean())).thenReturn(ItemStack.EMPTY);
        return h;
    }

    private static final class TransparentFilter extends ItemHandlerDelegate
            implements ItemHandlerDelegate.SlotPreservingFilter, ISlotModifiableHandler {
        TransparentFilter(IItemHandler delegate) { super(delegate); }
        @Override public boolean isSlotModifiable(int slot) { return false; }
    }
}
