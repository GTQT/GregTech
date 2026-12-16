package gregtech.api.transfer.item;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.transaction.Transaction;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompositeAndRegistryEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void storageDefaultsAndRegistryIdempotenceProviderNullDelegateAndDepthLimit() {
        TransferTestDoubles.PooledFakeStorage fake = new TransferTestDoubles.PooledFakeStorage(9);
        assertEquals(64, fake.getSlotLimit(0));
        assertTrue(fake.drainRollbackOverflow().isEmpty());

        Function<IItemHandler, TransactionalItemStorage> adapter = h -> null;
        TransactionalItemStorageRegistry.register(adapter);
        TransactionalItemStorageRegistry.register(adapter);
        assertTrue(TransactionalItemStorageRegistry.unregister(adapter));
        assertFalse(TransactionalItemStorageRegistry.unregister(adapter));

        TransactionalItemStorage.Provider provider = new ProviderHandler(fake);
        assertSame(fake, TransactionalItemStorage.of(provider));
        assertInstanceOf(OverlayItemHandlerStorage.class, TransactionalItemStorage.of(new ItemHandlerDelegate(null)));

        IItemHandler okChain = nestDelegates(new ItemStackHandler(1), 16);
        assertInstanceOf(OverlayItemHandlerStorage.class, TransactionalItemStorage.of(okChain));
        IItemHandler tooDeep = nestDelegates(new ItemStackHandler(1), 17);
        assertThrows(IllegalStateException.class, () -> TransactionalItemStorage.of(tooDeep));
    }

    @Test
    void compositeConstructorFlattensNestedSkipsEmptyAndValidatesBoundsAndTx() {
        CompositeTransactionalItemStorage empty = new CompositeTransactionalItemStorage(Collections.emptyList());
        assertEquals(0, empty.getSlots());
        assertTrue(empty.getChildren().isEmpty());
        assertEquals(0, empty.getSlotLimit(0));
        assertTrue(empty.getStackInSlot(0).isEmpty());

        OverlayItemHandlerStorage zero = new OverlayItemHandlerStorage(new ItemStackHandler(0));
        OverlayItemHandlerStorage s1 = new OverlayItemHandlerStorage(sizedHandler(1, 16, Items.COAL, 3));
        OverlayItemHandlerStorage s2 = new OverlayItemHandlerStorage(sizedHandler(2, 32, Items.IRON_INGOT, 5));
        CompositeTransactionalItemStorage inner = new CompositeTransactionalItemStorage(Arrays.asList(zero, s1));
        CompositeTransactionalItemStorage outer = new CompositeTransactionalItemStorage(Arrays.asList(inner, s2));

        assertEquals(3, outer.getSlots());
        assertEquals(Arrays.asList(s1, s2), outer.getChildren());
        assertEquals(16, outer.getSlotLimit(0));
        assertEquals(32, outer.getSlotLimit(1));
        assertEquals(0, outer.getSlotLimit(-1));
        assertEquals(0, outer.getSlotLimit(3));
        assertTrue(outer.getStackInSlot(-1).isEmpty() && outer.getStackInSlot(3).isEmpty());
    }

    @Test
    void compositeExtractInsertValidateActiveHandleEmptyStackAndOutOfBounds() {
        OverlayItemHandlerStorage s1 = new OverlayItemHandlerStorage(sizedHandler(1, 64, Items.COAL, 4));
        CompositeTransactionalItemStorage comp = new CompositeTransactionalItemStorage(Collections.singletonList(s1));
        Transaction closed = Transaction.openOuter();
        closed.abort();
        assertThrows(IllegalStateException.class, () -> comp.extract(-1, 1, closed));
        assertThrows(IllegalStateException.class, () -> comp.insert(-1, ItemStack.EMPTY, closed));

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(comp.extract(-1, 1, tx).isEmpty());
            assertTrue(comp.extract(1, 1, tx).isEmpty());
            assertTrue(comp.insert(0, ItemStack.EMPTY, tx).isEmpty());
            ItemStack oob = new ItemStack(Items.DIAMOND, 2);
            assertEquals(2, comp.insert(-1, oob, tx).getCount());
            assertEquals(2, comp.insert(1, oob, tx).getCount());
            assertTrue(comp.insert(0, new ItemStack(Items.COAL, 3), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(7, s1.getStackInSlot(0).getCount());
    }

    @Test
    void fromItemHandlerListSortsOutOfOrderBackingsAndClipsNestedComposite() {
        ItemStackHandler first = sizedHandler(2, 64, Items.IRON_INGOT, 2);
        ItemStackHandler second = sizedHandler(2, 64, Items.GOLD_INGOT, 4);
        ItemHandlerList reversedList = new ItemHandlerList(first, second) {
            @NotNull @Override public Collection<IItemHandler> getBackingHandlers() {
                return Arrays.asList(second, first);
            }
        };
        CompositeTransactionalItemStorage sorted = CompositeTransactionalItemStorage.fromItemHandlerList(reversedList);
        assertEquals(Items.IRON_INGOT, sorted.getStackInSlot(0).getItem());
        assertEquals(Items.GOLD_INGOT, sorted.getStackInSlot(2).getItem());

        CompositeTransactionalItemStorage wide = new CompositeTransactionalItemStorage(Arrays.asList(
                new OverlayItemHandlerStorage(sizedHandler(2, 64, Items.COAL, 1)),
                new OverlayItemHandlerStorage(sizedHandler(2, 64, Items.DIAMOND, 2))));
        ItemHandlerList clippedList = new ItemHandlerList(new ProviderHandler(wide) {
            @Override public int getSlots() { return 1; }
        });
        CompositeTransactionalItemStorage clipped = CompositeTransactionalItemStorage.fromItemHandlerList(clippedList);
        assertEquals(1, clipped.getSlots());
        assertEquals(1, clipped.getChildren().size());
        assertEquals(Items.COAL, clipped.getStackInSlot(0).getItem());
    }

    @Test
    void compositeDrainsRollbackOverflowAcrossMultipleFailingChildren() {
        ItemStackHandler oneWay = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
        };
        oneWay.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 2));
        TransferTestDoubles.ShortExtractingHandler flaky = new TransferTestDoubles.ShortExtractingHandler(false);
        OverlayItemHandlerStorage clean = new OverlayItemHandlerStorage(new ItemStackHandler(1));
        CompositeTransactionalItemStorage comp = new CompositeTransactionalItemStorage(Arrays.asList(
                clean, new OverlayItemHandlerStorage(oneWay), new OverlayItemHandlerStorage(flaky)));
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, comp.extract(1, 2, tx).getCount());
            assertEquals(2, comp.extract(2, 2, tx).getCount());
            assertFalse(tx.tryCommit());
        }
        List<ItemStack> overflow = comp.drainRollbackOverflow();
        assertEquals(2, overflow.size());
        assertEquals(2, overflow.get(0).getCount());
        assertEquals(1, overflow.get(1).getCount());
        assertTrue(comp.drainRollbackOverflow().isEmpty());
    }

    private static IItemHandler nestDelegates(IItemHandler leaf, int depth) {
        IItemHandler current = leaf;
        for (int i = 0; i < depth; i++) current = new ItemHandlerDelegate(current);
        return current;
    }

    private static ItemStackHandler sizedHandler(int slots, int limit, Item item, int count) {
        ItemStackHandler h = new ItemStackHandler(slots) {
            @Override public int getSlotLimit(int slot) { return limit; }
        };
        if (slots > 0) h.setStackInSlot(0, new ItemStack(item, count));
        return h;
    }

    private static class ProviderHandler extends ItemStackHandler implements TransactionalItemStorage.Provider {

        private final TransactionalItemStorage storage;

        ProviderHandler(TransactionalItemStorage storage) { super(2); this.storage = storage; }
        @NotNull @Override public TransactionalItemStorage transactionalStorage() { return storage; }
    }
}
