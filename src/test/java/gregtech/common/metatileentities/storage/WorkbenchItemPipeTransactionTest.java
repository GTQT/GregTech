package gregtech.common.metatileentities.storage;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchItemPipeTransactionTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void initCapabilities() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void restoreCapabilities() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    @Test
    void bareAndDelegatePipeRejectTransactionalInsertWhilePreservingManualInsert() {
        RecordingPipeNetHandler bare = new RecordingPipeNetHandler();
        RecordingPipeNetHandler delegated = new RecordingPipeNetHandler();
        IItemHandler bareView = QuantumWorkbenchInventory.combine(Collections.singletonList(bare));
        IItemHandler delView = QuantumWorkbenchInventory.combine(
                Collections.singletonList(new ItemHandlerDelegate(delegated)));

        assertEquals(4, insertTransactionally(bareView, 0, new ItemStack(Items.STICK, 4)).getCount());
        assertEquals(0, bare.simCalls.get());
        assertEquals(0, bare.realCalls.get());
        assertTrue(bareView.insertItem(0, new ItemStack(Items.STICK, 3), false).isEmpty());
        assertEquals(3, bare.realInserted.get());

        assertEquals(2, insertTransactionally(delView, 0, new ItemStack(Items.BUCKET, 2)).getCount());
        assertEquals(0, delegated.simCalls.get());
        assertEquals(0, delegated.realCalls.get());
        assertTrue(delView.insertItem(0, new ItemStack(Items.BUCKET, 1), false).isEmpty());
        assertEquals(1, delegated.realInserted.get());
    }

    @Test
    void coverFilterConveyorAndMultiLayerWrappersRejectTransactionAndHonorManualRules() {
        RecordingPipeNetHandler filterPipe = new RecordingPipeNetHandler();
        IItemHandler filtered = ItemHandlerTestSupport.wrapWithFilterCover(
                filterPipe, ItemFilterMode.FILTER_INSERT, Items.DIAMOND);
        IItemHandler filterView = QuantumWorkbenchInventory.combine(Collections.singletonList(filtered));
        assertEquals(2, insertTransactionally(filterView, 0, new ItemStack(Items.DIAMOND, 2)).getCount());
        assertEquals(0, filterPipe.simCalls.get() + filterPipe.realCalls.get());
        assertEquals(2, filterView.insertItem(0, new ItemStack(Items.COAL, 2), false).getCount());
        assertTrue(filterView.insertItem(0, new ItemStack(Items.DIAMOND, 2), false).isEmpty());
        assertEquals(2, filterPipe.realInserted.get());

        RecordingPipeNetHandler conveyorPipe = new RecordingPipeNetHandler();
        IItemHandler conveyor = ItemHandlerTestSupport.wrapWithConveyorCover(
                conveyorPipe, ConveyorMode.EXPORT, ManualImportExportMode.FILTERED, Items.GOLD_INGOT);
        IItemHandler conveyorView = QuantumWorkbenchInventory.combine(Collections.singletonList(conveyor));
        assertEquals(2, insertTransactionally(conveyorView, 0, new ItemStack(Items.GOLD_INGOT, 2)).getCount());
        assertEquals(0, conveyorPipe.simCalls.get() + conveyorPipe.realCalls.get());
        assertEquals(2, conveyorView.insertItem(0, new ItemStack(Items.COAL, 2), false).getCount());
        assertTrue(conveyorView.insertItem(0, new ItemStack(Items.GOLD_INGOT, 2), false).isEmpty());
        assertEquals(2, conveyorPipe.realInserted.get());

        RecordingPipeNetHandler layeredPipe = new RecordingPipeNetHandler();
        IItemHandler layered = ItemHandlerTestSupport.wrapWithFilterCover(
                ItemHandlerTestSupport.wrapWithConveyorCover(
                        new ItemHandlerDelegate(layeredPipe),
                        ConveyorMode.EXPORT, ManualImportExportMode.FILTERED, Items.EMERALD),
                ItemFilterMode.FILTER_INSERT, Items.EMERALD);
        IItemHandler layeredView = QuantumWorkbenchInventory.combine(Collections.singletonList(layered));
        assertEquals(3, insertTransactionally(layeredView, 0, new ItemStack(Items.EMERALD, 3)).getCount());
        assertEquals(0, layeredPipe.simCalls.get() + layeredPipe.realCalls.get());
        assertEquals(1, layeredView.insertItem(0, new ItemStack(Items.DIAMOND, 1), false).getCount());
        assertTrue(layeredView.insertItem(0, new ItemStack(Items.EMERALD, 3), false).isEmpty());
        assertEquals(3, layeredPipe.realInserted.get());
    }

    @Test
    void nestedItemHandlerListPreservesOffsetsAndIsolatesPipeFromSafeStorage() {
        ItemStackHandler internal = new ItemStackHandler(2);
        RecordingPipeNetHandler pipe = new RecordingPipeNetHandler();
        ItemStackHandler safeChest = new ItemStackHandler(3);
        ItemHandlerList connected = QuantumWorkbenchInventory.combine(Arrays.asList(pipe, safeChest));
        ItemHandlerList combined = new ItemHandlerList(Arrays.asList(internal, connected));

        assertEquals(0, combined.getIndexOffset(internal));
        assertEquals(2, combined.getIndexOffset(connected));
        assertEquals(1, connected.getIndexOffset(safeChest));
        assertEquals(6, combined.getSlots());

        TransactionalItemStorage storage = TransactionalItemStorage.of(combined);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.insert(2, new ItemStack(Items.STICK, 4), tx).getCount());
            assertTrue(storage.insert(3, new ItemStack(Items.STICK, 4), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(0, pipe.simCalls.get() + pipe.realCalls.get());
        assertEquals(4, safeChest.getStackInSlot(0).getCount());
    }

    @Test
    void laterParticipantCommitFailureRollsBackSafeStorageWithZeroPipeWrites() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        RecordingPipeNetHandler pipe = new RecordingPipeNetHandler();
        ItemStackHandler safeDest = new ItemStackHandler(1);
        ItemStackHandler contestedDest = new ItemStackHandler(1);
        contestedDest.setStackInSlot(0, new ItemStack(Items.COAL, 62));

        ItemHandlerList connected = QuantumWorkbenchInventory.combine(Arrays.asList(pipe, safeDest));
        TransactionalItemStorage srcStorage = TransactionalItemStorage.of(source);
        TransactionalItemStorage connStorage = TransactionalItemStorage.of(connected);
        TransactionalItemStorage contestedStorage = TransactionalItemStorage.of(contestedDest);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, srcStorage.extract(0, 2, tx).getCount());
            assertEquals(2, connStorage.insert(0, new ItemStack(Items.STICK, 2), tx).getCount());
            assertTrue(connStorage.insert(1, new ItemStack(Items.STICK, 2), tx).isEmpty());
            assertTrue(contestedStorage.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertTrue(contestedDest.insertItem(0, new ItemStack(Items.COAL, 1), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(0, pipe.simCalls.get() + pipe.realCalls.get());
        assertEquals(4, source.getStackInSlot(0).getCount());
        assertTrue(safeDest.getStackInSlot(0).isEmpty());
        assertEquals(63, contestedDest.getStackInSlot(0).getCount());
    }

    @Test
    void closedTransactionThrowsOnPipeStorageInsert() {
        RecordingPipeNetHandler pipe = new RecordingPipeNetHandler();
        TransactionalItemStorage storage = TransactionalItemStorage.of(
                QuantumWorkbenchInventory.combine(Collections.singletonList(pipe)));
        Transaction closed = Transaction.openOuter();
        closed.close();
        assertThrows(IllegalStateException.class,
                () -> storage.insert(0, new ItemStack(Items.STICK, 1), closed));
        assertEquals(0, pipe.simCalls.get() + pipe.realCalls.get());
    }

    private static ItemStack insertTransactionally(IItemHandler view, int slot, ItemStack stack) {
        TransactionalItemStorage storage = TransactionalItemStorage.of(view);
        try (Transaction tx = Transaction.openOuter()) {
            ItemStack rem = storage.insert(slot, stack, tx);
            if (rem.isEmpty()) tx.tryCommit();
            return rem;
        }
    }

    private static final class RecordingPipeNetHandler extends ItemNetHandler {

        final AtomicInteger simCalls = new AtomicInteger();
        final AtomicInteger realCalls = new AtomicInteger();
        final AtomicInteger realInserted = new AtomicInteger();

        RecordingPipeNetHandler() {
            super(null, null, EnumFacing.WEST);
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (simulate) {
                simCalls.incrementAndGet();
            } else {
                realCalls.incrementAndGet();
                realInserted.addAndGet(stack.getCount());
            }
            return ItemStack.EMPTY;
        }
    }
}
