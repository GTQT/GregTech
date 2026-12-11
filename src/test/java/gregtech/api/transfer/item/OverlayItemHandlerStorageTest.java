package gregtech.api.transfer.item;

import gregtech.api.transfer.transaction.Transaction;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverlayItemHandlerStorageTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void abortedTransactionReflectsMirroredStateWithoutMutatingBacking() {
        ItemStackHandler backing = new ItemStackHandler(2);
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(3, storage.extract(0, 3, tx).getCount());
            assertEquals(2, storage.getStackInSlot(0).getCount());
            assertTrue(storage.insert(1, new ItemStack(Items.GOLD_INGOT, 4), tx).isEmpty());
            assertEquals(4, storage.getStackInSlot(1).getCount());
            assertEquals(5, backing.getStackInSlot(0).getCount());
            assertTrue(backing.getStackInSlot(1).isEmpty());
        }

        assertEquals(5, backing.getStackInSlot(0).getCount());
        assertTrue(backing.getStackInSlot(1).isEmpty());
        assertEquals(5, storage.getStackInSlot(0).getCount());
    }

    @Test
    void committedTransactionReplaysNetChangesAndSupportsReuse() {
        ItemStackHandler backing = new ItemStackHandler(2);
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, storage.extract(0, 4, tx).getCount());
            assertTrue(storage.insert(0, new ItemStack(Items.IRON_INGOT, 1), tx).isEmpty());
            assertTrue(storage.insert(1, new ItemStack(Items.GOLD_INGOT, 3), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }

        assertEquals(7, backing.getStackInSlot(0).getCount());
        assertEquals(3, backing.getStackInSlot(1).getCount());

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(0, 2, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(5, backing.getStackInSlot(0).getCount());
    }

    @Test
    void nestedSavepointsRollbackInnerAndCommitOuterNetExtractions() {
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);

        try (Transaction outer = Transaction.openOuter()) {
            assertEquals(2, storage.extract(0, 2, outer).getCount());
            try (Transaction innerAbort = outer.openNested()) {
                assertEquals(5, storage.extract(0, 5, innerAbort).getCount());
                assertEquals(1, storage.getStackInSlot(0).getCount());
            }
            assertEquals(6, storage.getStackInSlot(0).getCount());
            try (Transaction innerCommit = outer.openNested()) {
                assertEquals(1, storage.extract(0, 1, innerCommit).getCount());
                innerCommit.commit();
            }
            assertTrue(outer.tryCommit());
        }

        assertEquals(5, backing.getStackInSlot(0).getCount());
    }

    @Test
    void extractAllThenInsertReplacementItemCommitsCleanly() {
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.WATER_BUCKET, 1));
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(backing);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(Items.WATER_BUCKET, storage.extract(0, 1, tx).getItem());
            assertTrue(storage.insert(0, new ItemStack(Items.BUCKET, 1), tx).isEmpty());
            assertEquals(Items.BUCKET, storage.getStackInSlot(0).getItem());
            assertEquals(Items.WATER_BUCKET, backing.getStackInSlot(0).getItem());
            assertTrue(tx.tryCommit());
        }

        assertEquals(Items.BUCKET, backing.getStackInSlot(0).getItem());
        assertEquals(1, backing.getStackInSlot(0).getCount());
    }

    @Test
    void honorsReserveCapsNonExtractableAndNonInsertableSlots() {
        IItemHandler restricted = new TransferTestDoubles.RestrictedHandler();
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(restricted);

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.extract(1, 1, tx).isEmpty());
            assertEquals(2, storage.insert(1, new ItemStack(Items.DIAMOND, 2), tx).getCount());
            assertEquals(1, storage.extract(0, 1, tx).getCount());
            assertEquals(1, storage.extract(0, 1, tx).getCount());
            assertTrue(storage.extract(0, 1, tx).isEmpty());
            assertTrue(tx.tryCommit());
        }

        assertEquals(1, restricted.getStackInSlot(0).getCount());
    }

    @Test
    void extractsMultipleUnstackableItemsFromSingleLargeSlot() {
        TransferTestDoubles.UnstackableLargeHandler handler = new TransferTestDoubles.UnstackableLargeHandler(3);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(handler);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, storage.extract(0, 1, tx).getCount());
            assertEquals(1, storage.extract(0, 1, tx).getCount());
            assertEquals(1, storage.extract(0, 1, tx).getCount());
            assertTrue(storage.extract(0, 1, tx).isEmpty());
            assertEquals(3, handler.remaining);
            assertTrue(tx.tryCommit());
        }

        assertEquals(0, handler.remaining);
    }

    @Test
    void shortExtractDuringCommitRollsBackWithoutDupeOrVoid() {
        TransferTestDoubles.ShortExtractingHandler flaky = new TransferTestDoubles.ShortExtractingHandler(true);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(flaky);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(0, 2, tx).getCount());
            assertFalse(tx.tryCommit());
            assertTrue(tx.wasAborted());
        }

        assertEquals(2, flaky.realCount);
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }

    @Test
    void unreturnableRollbackItemsAreExposedViaDrainRollbackOverflow() {
        TransferTestDoubles.ShortExtractingHandler nonInsertable = new TransferTestDoubles.ShortExtractingHandler(false);
        OverlayItemHandlerStorage storage = new OverlayItemHandlerStorage(nonInsertable);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, storage.extract(0, 2, tx).getCount());
            assertFalse(tx.tryCommit());
        }

        List<ItemStack> overflow = storage.drainRollbackOverflow();
        assertEquals(1, overflow.size());
        assertEquals(1, overflow.get(0).getCount());
        assertEquals(Items.DIAMOND, overflow.get(0).getItem());
        assertTrue(storage.drainRollbackOverflow().isEmpty());
    }
    @Property(tries = 200)
    void movingItemsThroughAnOverlayConservesTheTotalOnCommitOrAbort(
            @ForAll @IntRange(min = 0, max = 64) int source,
            @ForAll @IntRange(min = 0, max = 64) int destination,
            @ForAll @IntRange(min = 0, max = 64) int request,
            @ForAll boolean commit) {
        Bootstrap.register();
        ItemStackHandler backing = new ItemStackHandler(2);
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, source));
        backing.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, destination));
        var storage = new OverlayItemHandlerStorage(backing);
        int moved = Math.min(request, Math.min(source, 64 - destination));
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(1, storage.extract(0, moved, tx), tx).isEmpty());
            assertEquals(source, backing.getStackInSlot(0).getCount());
            if (commit) assertTrue(tx.tryCommit());
        }
        assertEquals(source - (commit ? moved : 0), backing.getStackInSlot(0).getCount());
        assertEquals(destination + (commit ? moved : 0), backing.getStackInSlot(1).getCount());
    }

}
