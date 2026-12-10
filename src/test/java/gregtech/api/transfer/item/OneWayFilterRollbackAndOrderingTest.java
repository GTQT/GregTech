package gregtech.api.transfer.item;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OneWayFilterRollbackAndOrderingTest {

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
    void oneWayFilterAndConveyorRollbackUndoesOnlyNewlyInsertedItems() {
        ItemStackHandler source = singleSlot(Items.DIAMOND, 4);
        ItemStackHandler filterBacking = singleSlot(Items.DIAMOND, 10);
        IItemHandler filterCover = ItemHandlerTestSupport.wrapWithFilterCover(
                filterBacking, ItemFilterMode.FILTER_INSERT, Items.DIAMOND);
        ItemStackHandler conveyorBacking = singleSlot(Items.GOLD_INGOT, 3);
        IItemHandler conveyorCover = ItemHandlerTestSupport.wrapWithConveyorCover(
                conveyorBacking, CoverConveyor.ConveyorMode.IMPORT, ManualImportExportMode.DISABLED, null);
        GTItemStackHandler disallowSameBus = new GTItemStackHandler(null, 2);
        disallowSameBus.setAllowSameItemInsert(false);

        TransactionalItemStorage composite = TransactionalItemStorage.of(
                new ItemHandlerList(source, filterCover, conveyorCover, disallowSameBus));
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, composite.extract(0, 4, tx).getCount());
            assertTrue(composite.insert(1, new ItemStack(Items.DIAMOND, 4), tx).isEmpty());
            assertTrue(composite.insert(2, new ItemStack(Items.GOLD_INGOT, 2), tx).isEmpty());
            assertTrue(composite.insert(3, new ItemStack(Items.EMERALD, 1), tx).isEmpty());
            assertTrue(composite.insert(4, new ItemStack(Items.EMERALD, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(4, source.getStackInSlot(0).getCount());
        assertEquals(10, filterBacking.getStackInSlot(0).getCount());
        assertEquals(3, conveyorBacking.getStackInSlot(0).getCount());
        assertTrue(disallowSameBus.getStackInSlot(0).isEmpty() && disallowSameBus.getStackInSlot(1).isEmpty());
        assertTrue(composite.drainRollbackOverflow().isEmpty());
    }

    private static ItemStackHandler singleSlot(Item item, int count) {
        ItemStackHandler handler = new ItemStackHandler(1);
        handler.setStackInSlot(0, new ItemStack(item, count));
        return handler;
    }

    @Test
    void nestedDelegateAndProxyInsertSideRollbackUsesSetStackFallbackWithoutOverExtracting() {
        ItemStackHandler insertOnlyMod = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }
        };
        insertOnlyMod.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 6));
        ItemHandlerProxy proxy = new ItemHandlerProxy(insertOnlyMod, new ItemStackHandler(1));
        IItemHandler wrapped = ItemHandlerTestSupport.wrapWithFilterCover(
                proxy, ItemFilterMode.FILTER_INSERT, Items.IRON_INGOT);
        IItemHandler failingSecond = new ItemHandlerDelegate(new ItemStackHandler(1)) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return simulate ? ItemStack.EMPTY : stack;
            }
        };

        OverlayItemHandlerStorage first = new OverlayItemHandlerStorage(wrapped);
        OverlayItemHandlerStorage second = new OverlayItemHandlerStorage(failingSecond);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(first.insert(0, new ItemStack(Items.IRON_INGOT, 5), tx).isEmpty());
            assertTrue(second.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(6, insertOnlyMod.getStackInSlot(0).getCount());
        assertEquals(Items.IRON_INGOT, insertOnlyMod.getStackInSlot(0).getItem());
    }

    @Test
    void reversibleInsertRunsBeforeOpaqueHandlerSoFailureNeverMutatesOpaque() {
        OpaqueInsertOnlyHandler opaque = new OpaqueInsertOnlyHandler(1);
        GTItemStackHandler disallowSameBus = new GTItemStackHandler(null, 2);
        disallowSameBus.setAllowSameItemInsert(false);

        OverlayItemHandlerStorage opaqueStorage = new OverlayItemHandlerStorage(opaque);
        OverlayItemHandlerStorage busStorage = new OverlayItemHandlerStorage(disallowSameBus);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(opaqueStorage.insert(0, new ItemStack(Items.DIAMOND, 3), tx).isEmpty());
            assertTrue(busStorage.insert(0, new ItemStack(Items.EMERALD, 1), tx).isEmpty());
            assertTrue(busStorage.insert(1, new ItemStack(Items.EMERALD, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(0, opaque.realInserts.get());
        assertTrue(opaque.getStackInSlot(0).isEmpty());
        assertTrue(disallowSameBus.getStackInSlot(0).isEmpty());
    }

    @Test
    void multipleOpaqueWritesFailFastBeforeMutatingEitherAndSingleOpaqueCommits() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.DIAMOND, 4));
        OpaqueInsertOnlyHandler opaqueA = new OpaqueInsertOnlyHandler(1);
        OpaqueInsertOnlyHandler opaqueB = new OpaqueInsertOnlyHandler(1);
        TransactionalItemStorage storage = TransactionalItemStorage.of(
                new ItemHandlerList(source, opaqueA, opaqueB));

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.extract(0, 4, tx).getCount());
            assertTrue(storage.insert(1, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(storage.insert(2, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(4, source.getStackInSlot(0).getCount());
        assertEquals(0, opaqueA.realInserts.get() + opaqueB.realInserts.get());

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(0, 2, tx).getCount());
            assertTrue(storage.insert(1, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertEquals(2, opaqueA.getStackInSlot(0).getCount());
    }

    @Test
    void multiSlotSingleOpaqueHandlerFailsFastWithoutMutatingSlotZero() {
        OpaqueInsertOnlyHandler multiOpaque = new OpaqueInsertOnlyHandler(2);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(multiOpaque);

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(storage.insert(1, new ItemStack(Items.GOLD_INGOT, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(0, multiOpaque.realInserts.get());
        assertTrue(multiOpaque.getStackInSlot(0).isEmpty());
    }

    private static final class OpaqueInsertOnlyHandler implements IItemHandler {

        final ItemStack[] slots;
        final AtomicInteger realInserts = new AtomicInteger();

        OpaqueInsertOnlyHandler(int size) {
            this.slots = new ItemStack[size];
            for (int i = 0; i < size; i++) slots[i] = ItemStack.EMPTY;
        }

        @Override public int getSlots() { return slots.length; }
        @NotNull @Override public ItemStack getStackInSlot(int slot) { return slots[slot]; }
        @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return 64; }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !slots[slot].isEmpty()) return stack;
            if (!simulate) {
                realInserts.incrementAndGet();
                slots[slot] = stack.copy();
            }
            return ItemStack.EMPTY;
        }
    }
}
