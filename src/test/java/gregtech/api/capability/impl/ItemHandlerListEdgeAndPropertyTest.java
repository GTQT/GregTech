package gregtech.api.capability.impl;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ItemHandlerListEdgeAndPropertyTest {

    static {
        Bootstrap.register();
    }

    @Property(tries = 80)
    void globalSlotMappingIsBijectiveAcrossArbitrarySlotCounts(
            @ForAll @IntRange(min = 0, max = 6) int a,
            @ForAll @IntRange(min = 0, max = 6) int b,
            @ForAll @IntRange(min = 0, max = 6) int c) {
        ItemStackHandler ha = new ItemStackHandler(a);
        ItemStackHandler hb = new ItemStackHandler(b);
        ItemStackHandler hc = new ItemStackHandler(c);
        ItemHandlerList list = new ItemHandlerList(ha, hb, hc);

        assertEquals(a + b + c, list.getSlots());
        assertEquals(0, list.getIndexOffset(ha));
        assertEquals(a, list.getIndexOffset(hb));
        assertEquals(a + b, list.getIndexOffset(hc));
        for (int i = 0; i < a; i++) ha.setStackInSlot(i, new ItemStack(Items.COAL, i + 1));
        for (int i = 0; i < b; i++) hb.setStackInSlot(i, new ItemStack(Items.COAL, a + i + 1));
        for (int i = 0; i < c; i++) hc.setStackInSlot(i, new ItemStack(Items.COAL, a + b + i + 1));
        for (int i = 0; i < list.getSlots(); i++) {
            assertEquals(i + 1, list.getStackInSlot(i).getCount());
            assertTrue(list.insertItem(i, new ItemStack(Items.COAL, 1), true).isEmpty());
            assertEquals(i + 1, list.getStackInSlot(i).getCount());
            assertTrue(list.isSlotModifiable(i));
            assertTrue(list.isSlotInsertReversible(i));
        }
    }

    @Test
    void constructorRejectsSlotSumOverflowAndTracksNotifiers() {
        IItemHandler hugeA = mock(IItemHandler.class);
        IItemHandler hugeB = mock(IItemHandler.class);
        when(hugeA.getSlots()).thenReturn(Integer.MAX_VALUE);
        when(hugeB.getSlots()).thenReturn(1);
        assertThrows(ArithmeticException.class, () -> new ItemHandlerList(hugeA, hugeB));

        NotifiableItemStackHandler notif = new NotifiableItemStackHandler(null, 1, null, false);
        ItemHandlerList list = new ItemHandlerList(notif);
        assertEquals(1, list.getBackingNotifiers().size());
        assertSame(notif, list.getBackingNotifiers().iterator().next());
        assertTrue(list.getStackInSlot(-1).isEmpty());
        assertEquals(0, list.getSlotLimit(-1));
        assertFalse(list.isItemValid(-1, ItemStack.EMPTY));
        assertFalse(list.isSlotInsertReversible(-1));
        assertFalse(ItemHandlerList.isSlotInsertReversible(null, 0));
    }

    @Test
    void filteredItemHandlerEvaluatesPredicateAndDelegateUnwrapHandlesCycles() {
        FilteredItemHandler filtered = new FilteredItemHandler(null, 1,
                stack -> stack.getItem() == Items.IRON_INGOT);
        assertTrue(filtered.isItemValid(0, new ItemStack(Items.IRON_INGOT)));
        assertFalse(filtered.isItemValid(0, new ItemStack(Items.GOLD_INGOT)));
        filtered.setFillPredicate(null);
        assertTrue(filtered.isItemValid(0, new ItemStack(Items.GOLD_INGOT)));

        ItemStackHandler leaf = new ItemStackHandler(1);
        ItemHandlerDelegate wrapped = new ItemHandlerDelegate(leaf);
        assertSame(leaf, ItemHandlerDelegate.unwrapTransparent(wrapped));

        IItemHandler newLeaf = new ItemStackHandler(2);
        IItemHandler rebound = ItemHandlerDelegate.rebindTransparent(wrapped, newLeaf);
        assertEquals(2, rebound.getSlots());

        ItemHandlerDelegate cyclic = new ItemHandlerDelegate(null);
        assertNull(ItemHandlerDelegate.unwrapTransparent(cyclic));
        assertNull(ItemHandlerDelegate.rebindTransparent(cyclic, newLeaf));
    }

    @Test
    void deepTransparentChainBeyondLimitReturnsNull() {
        IItemHandler current = new ItemStackHandler(1);
        List<ItemHandlerDelegate> chain = new ArrayList<>();
        for (int i = 0; i < 18; i++) {
            ItemHandlerDelegate next = new ItemHandlerDelegate(current);
            chain.add(next);
            current = next;
        }
        assertNull(ItemHandlerDelegate.unwrapTransparent(current));
        assertNull(ItemHandlerDelegate.rebindTransparent(current, new ItemStackHandler(1)));
        IItemHandler readOnly = mock(IItemHandler.class);
        when(readOnly.getSlots()).thenReturn(1);
        assertFalse(ItemHandlerList.isSlotModifiable(readOnly, 0));
    }

    @Test
    void itemHandlerDelegateRebindAndSlotLimitCoverAllWrapperForms() {
        ItemStackHandler leaf = new ItemStackHandler(1);
        ItemStackHandler nextLeaf = new ItemStackHandler(3);
        ItemHandlerDelegate delegate = new ItemHandlerDelegate(leaf);
        assertEquals(64, delegate.getSlotLimit(0));

        IItemHandler nonTransparent = mock(IItemHandler.class,
                org.mockito.Mockito.withSettings().extraInterfaces(ItemHandlerDelegate.SlotPreservingFilter.class));
        assertNull(ItemHandlerDelegate.rebindTransparent(nonTransparent, nextLeaf));

        RebindableDelegate rebindable = new RebindableDelegate(leaf);
        IItemHandler rebound = ItemHandlerDelegate.rebindTransparent(rebindable, nextLeaf);
        assertEquals(3, rebound.getSlots());
        assertNull(ItemHandlerDelegate.rebindTransparent(new RebindableDelegate(new ItemHandlerDelegate(null)), nextLeaf));
        assertNull(ItemHandlerDelegate.rebindTransparent(new OpaqueFilter(leaf), nextLeaf));
        ItemHandlerDelegate customSubclass = new ItemHandlerDelegate(leaf) {};
        assertSame(customSubclass, ItemHandlerDelegate.unwrapTransparent(customSubclass));
    }

    @Test
    void itemHandlerListHandlesInvalidSlotsAndLargeHandlerLookup() {
        List<IItemHandler> handlers = new ArrayList<>();
        for (int i = 0; i < 18; i++) {
            handlers.add(new ItemStackHandler(1));
        }
        ItemHandlerList large = new ItemHandlerList(handlers);
        ItemStack stick = new ItemStack(Items.STICK, 2);

        assertEquals(17, large.getIndexOffset(handlers.get(17)));
        assertEquals(1, large.getSlotCount(handlers.get(17)));
        assertEquals(0, large.getSlotCount(null));
        assertEquals(-1, large.getIndexOffset(new ItemStackHandler(1)));
        assertSame(stick, large.insertItem(-1, stick, false));
        assertTrue(large.extractItem(99, 1, false).isEmpty());
        large.setStackInSlot(-1, stick);
    }

    private static final class RebindableDelegate extends ItemHandlerDelegate
            implements ItemHandlerDelegate.RebindableFilter {
        RebindableDelegate(IItemHandler delegate) { super(delegate); }
        @Override public IItemHandler rebind(IItemHandler delegate) { return new RebindableDelegate(delegate); }
    }

    private static final class OpaqueFilter extends ItemHandlerDelegate
            implements ItemHandlerDelegate.SlotPreservingFilter {
        OpaqueFilter(IItemHandler delegate) { super(delegate); }
    }
}
