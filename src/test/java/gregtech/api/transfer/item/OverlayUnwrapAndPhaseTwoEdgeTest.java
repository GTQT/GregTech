package gregtech.api.transfer.item;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class OverlayUnwrapAndPhaseTwoEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void emptyModifiedSlotsDynamicOpaqueFlipAndExtractOnlyPlannedCountWork() {
        OverlayItemHandlerStorage emptySub = new OverlayItemHandlerStorage(new ItemStackHandler(1));
        try (Transaction tx = Transaction.openOuter()) {
            emptySub.updateSnapshots(tx);
            assertTrue(tx.tryCommit());
        }

        int[] revCalls = { 0 };
        OverlayItemHandlerStorage flipStorage = new OverlayItemHandlerStorage(new ItemStackHandler(1)) {
            @Override protected boolean isReversibleInsertSlot(int s, @NotNull ItemStack t, int c) {
                return ++revCalls[0] <= 2;
            }
        };
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(flipStorage.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }

        IItemHandler opaqueTwo = mockOpaque(2, new ItemStack(Items.IRON_INGOT, 5), ItemStack.EMPTY);
        OverlayItemHandlerStorage mixed = new OverlayItemHandlerStorage(opaqueTwo);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, mixed.extract(0, 2, tx).getCount());
            assertTrue(mixed.insert(1, new ItemStack(Items.GOLD_INGOT, 2), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
    }

    @Test
    void phaseTwoShrinkBetweenExtractAndInsertAbortsCleanly() {
        int[] liveSlots = { 2 };
        ItemStackHandler shrinkInPhase1 = new ItemStackHandler(2) {
            @Override public int getSlots() { return liveSlots[0]; }
            @NotNull @Override public ItemStack extractItem(int s, int a, boolean sim) {
                ItemStack out = super.extractItem(s, a, sim);
                if (!sim && s == 0) liveSlots[0] = 1;
                return out;
            }
        };
        shrinkInPhase1.setStackInSlot(0, new ItemStack(Items.COAL, 2));
        OverlayItemHandlerStorage s1 = new OverlayItemHandlerStorage(shrinkInPhase1);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, s1.extract(0, 2, tx).getCount());
            assertTrue(s1.insert(1, new ItemStack(Items.DIAMOND, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(2, shrinkInPhase1.getStackInSlot(0).getCount());
    }

    @Test
    void opaqueHandlerShrinkingDuringPreSimAbortsWithoutRealWrite() {
        int[] opSlots = { 1 };
        IItemHandler opShrink = mockOpaque(1, new ItemStack(Items.DIAMOND, 2), ItemStack.EMPTY);
        when(opShrink.getSlots()).thenAnswer(inv -> opSlots[0]);
        when(opShrink.extractItem(anyInt(), anyInt(), anyBoolean())).thenReturn(ItemStack.EMPTY);
        OverlayItemHandlerStorage sOp = new OverlayItemHandlerStorage(opShrink);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(sOp.insert(0, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            when(opShrink.insertItem(anyInt(), any(), anyBoolean())).thenAnswer(inv -> {
                if ((Boolean) inv.getArgument(2)) opSlots[0] = 0;
                return ItemStack.EMPTY;
            });
            assertFalse(tx.tryCommit());
        }
    }

    @Test
    void multiChunkReversibleShrinkAndReuseAcrossTransactionsWork() {
        int[] chunkSlots = { 1 };
        int[] calls = { 0 };
        ItemStackHandler shrinkMidLoop = new ItemStackHandler(1) {
            @Override public int getSlots() { return chunkSlots[0]; }
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (sim) return ItemStack.EMPTY;
                if (++calls[0] == 1) {
                    super.insertItem(s, new ItemStack(st.getItem(), 2), false);
                    chunkSlots[0] = 0;
                    return new ItemStack(st.getItem(), st.getCount() - 2);
                }
                return st;
            }
        };
        OverlayItemHandlerStorage s2 = new OverlayItemHandlerStorage(shrinkMidLoop);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(s2.insert(0, new ItemStack(Items.IRON_INGOT, 5), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        chunkSlots[0] = 1;
        shrinkMidLoop.setStackInSlot(0, new ItemStack(Items.COAL, 4));
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, s2.extract(0, 1, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(3, shrinkMidLoop.getStackInSlot(0).getCount());
    }

    @Test
    void unwrapOneStepTraversesDualProxyListNullDelegateAndDepthLimit() {
        ItemStackHandler leaf = new ItemStackHandler(2);
        IItemHandlerModifiable guarded = ItemHandlerTestSupport.wrapGuardedModifiable(leaf, false);
        DualHandler dual = new DualHandler(guarded, new FluidTank(1000), false);
        assertTrue(OverlayItemHandlerStorage.isHandlerSlotReversible(dual, 0, new ItemStack(Items.DIAMOND), 1));

        ItemHandlerProxy proxy = new ItemHandlerProxy(new ItemHandlerDelegate(leaf), new ItemStackHandler(0));
        assertTrue(OverlayItemHandlerStorage.isHandlerSlotReversible(proxy, 0, new ItemStack(Items.DIAMOND), 1));
        assertFalse(OverlayItemHandlerStorage.isHandlerSlotReversible(proxy, -1, new ItemStack(Items.DIAMOND), 1));

        IItemHandler listInDelegate = new ItemHandlerDelegate(new ItemHandlerList(
                mockOpaque(2, ItemStack.EMPTY, ItemStack.EMPTY), new ItemHandlerDelegate(leaf)));
        assertTrue(OverlayItemHandlerStorage.isHandlerSlotReversible(
                listInDelegate, 3, new ItemStack(Items.DIAMOND), 1));
        assertFalse(OverlayItemHandlerStorage.isHandlerSlotReversible(
                listInDelegate, 5, new ItemStack(Items.DIAMOND), 1));

        assertFalse(OverlayItemHandlerStorage.isHandlerSlotReversible(
                new ItemHandlerDelegate(null) { @Override public int getSlots() { return 0; } },
                0, new ItemStack(Items.DIAMOND), 1));
        IItemHandler chain = mockOpaque(1, ItemStack.EMPTY, ItemStack.EMPTY);
        for (int i = 0; i < 18; i++) chain = new ItemHandlerDelegate(chain);
        assertFalse(OverlayItemHandlerStorage.isHandlerSlotReversible(chain, 0, new ItemStack(Items.DIAMOND), 1));
    }

    private static IItemHandler mockOpaque(int size, ItemStack s0, ItemStack s1) {
        ItemStack[] slots = { s0, s1 };
        IItemHandler h = Mockito.mock(IItemHandler.class);
        when(h.getSlots()).thenReturn(size);
        when(h.getSlotLimit(anyInt())).thenReturn(64);
        when(h.isItemValid(anyInt(), any())).thenReturn(true);
        when(h.getStackInSlot(anyInt())).thenAnswer(inv -> slots[(Integer) inv.getArgument(0)]);
        when(h.extractItem(anyInt(), anyInt(), anyBoolean())).thenAnswer(inv -> {
            int s = inv.getArgument(0);
            int a = inv.getArgument(1);
            boolean sim = inv.getArgument(2);
            if (slots[s].isEmpty()) return ItemStack.EMPTY;
            int take = Math.min(a, slots[s].getCount());
            ItemStack out = new ItemStack(slots[s].getItem(), take);
            if (!sim) { slots[s].shrink(take); if (slots[s].isEmpty()) slots[s] = ItemStack.EMPTY; }
            return out;
        });
        when(h.insertItem(anyInt(), any(), anyBoolean())).thenReturn(ItemStack.EMPTY);
        return h;
    }
}
