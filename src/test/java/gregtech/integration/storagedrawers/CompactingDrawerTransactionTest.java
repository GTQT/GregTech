package gregtech.integration.storagedrawers;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeControllerGroup;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeDrawerItemHandler;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawerGroup;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompactingDrawerTransactionTest {

    private static StorageDrawersReflector reflector;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        reflector = FakeDrawerApi.reflector();
    }

    private static FakeCompactingGroup twoTierIron(int ingots) {
        ItemStack[] protos = new ItemStack[] {
                new ItemStack(Blocks.IRON_BLOCK), new ItemStack(Items.IRON_INGOT), ItemStack.EMPTY
        };
        return new FakeCompactingGroup(protos, new int[] { 9, 1, 0 }, ingots, 900, false);
    }

    private static FakeCompactingGroup threeTierIron(int nuggets) {
        ItemStack[] protos = new ItemStack[] {
                new ItemStack(Blocks.IRON_BLOCK), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_NUGGET)
        };
        return new FakeCompactingGroup(protos, new int[] { 81, 9, 1 }, nuggets, 8100, false);
    }

    private static TransactionalItemStorage adapt(FakeIDrawerGroup group) {
        return new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(group), group, reflector);
    }

    @Test
    void nineIngotsFailsBlockPlusIngotInSimulationWithZeroRealMutation() {
        FakeCompactingGroup group = twoTierIron(9);
        TransactionalItemStorage storage = adapt(group);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, storage.extract(1, 1, tx).getCount());
            assertTrue(storage.getStackInSlot(1).isEmpty());
            assertTrue(storage.getStackInSlot(2).isEmpty());
            assertTrue(storage.extract(2, 1, tx).isEmpty());
            tx.abort();
        }

        assertEquals(0, group.storage.mutationCount);
        assertEquals(9, group.storage.pooledCount);
        assertEquals(1, storage.getStackInSlot(1).getCount());
        assertEquals(9, storage.getStackInSlot(2).getCount());
    }

    @Test
    void tenIngotsCommitsBlockPlusIngotLeavingZero() {
        FakeCompactingGroup group = twoTierIron(10);
        TransactionalItemStorage storage = adapt(group);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, storage.extract(1, 1, tx).getCount());
            assertEquals(1, storage.getStackInSlot(2).getCount());
            assertEquals(1, storage.extract(2, 1, tx).getCount());
            assertTrue(storage.getStackInSlot(2).isEmpty());
            assertEquals(0, group.storage.mutationCount);
            assertTrue(tx.tryCommit());
        }

        assertEquals(0, group.storage.pooledCount);
        assertTrue(storage.getStackInSlot(1).isEmpty());
        assertTrue(storage.getStackInSlot(2).isEmpty());
    }

    @Test
    void elevenIngotsCommitsBlockPlusIngotLeavingOneIngot() {
        FakeCompactingGroup group = twoTierIron(11);
        TransactionalItemStorage storage = adapt(group);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, storage.extract(1, 1, tx).getCount());
            assertEquals(1, storage.extract(2, 1, tx).getCount());
            assertTrue(tx.tryCommit());
        }

        assertEquals(1, group.storage.pooledCount);
        assertTrue(storage.getStackInSlot(1).isEmpty());
        assertEquals(1, storage.getStackInSlot(2).getCount());
    }

    @Test
    void nestedRollbackRestoresThreeTierPooledBaseCountAccurately() {
        FakeCompactingGroup group = threeTierIron(90); // 10 ingots = 1 block + 1 ingot
        TransactionalItemStorage storage = adapt(group);

        try (Transaction outer = Transaction.openOuter()) {
            assertEquals(1, storage.extract(1, 1, outer).getCount()); // -81 nuggets -> 9 left
            try (Transaction nested = outer.openNested()) {
                assertEquals(1, storage.extract(2, 1, nested).getCount()); // -9 nuggets -> 0 left
                assertTrue(storage.extract(3, 1, nested).isEmpty());
                nested.abort();
            }
            assertEquals(1, storage.getStackInSlot(2).getCount());
            assertEquals(9, storage.getStackInSlot(3).getCount());
            assertEquals(5, storage.extract(3, 5, outer).getCount()); // -5 nuggets -> 4 left
            assertTrue(outer.tryCommit());
        }

        assertEquals(4, group.storage.pooledCount);
        assertEquals(4, storage.getStackInSlot(3).getCount());
    }

    @Test
    void nestedCommitFollowedByOuterAbortLeavesRealDrawerUntouched() {
        FakeCompactingGroup group = threeTierIron(90);
        TransactionalItemStorage storage = adapt(group);

        try (Transaction outer = Transaction.openOuter()) {
            try (Transaction nested = outer.openNested()) {
                assertEquals(1, storage.extract(1, 1, nested).getCount());
                assertTrue(nested.tryCommit());
            }
            assertEquals(9, storage.getStackInSlot(3).getCount());
            outer.abort();
        }

        assertEquals(0, group.storage.mutationCount);
        assertEquals(90, group.storage.pooledCount);
    }

    @Test
    void controllerKeepsMultipleCompactingDrawerPoolsIndependent() {
        FakeCompactingGroup iron = twoTierIron(9);
        ItemStack[] goldProtos = new ItemStack[] {
                new ItemStack(Blocks.GOLD_BLOCK), new ItemStack(Items.GOLD_INGOT), ItemStack.EMPTY
        };
        FakeCompactingGroup gold = new FakeCompactingGroup(goldProtos, new int[] { 9, 1, 0 }, 9, 900, false);
        FakeControllerGroup controller = new FakeControllerGroup(iron, gold);
        TransactionalItemStorage storage = adapt(controller);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, storage.extract(1, 1, tx).getCount()); // iron block (slot 1)
            assertTrue(storage.extract(2, 1, tx).isEmpty());       // iron ingot depleted (slot 2)
            assertEquals(1, storage.extract(4, 1, tx).getCount()); // gold block unaffected (slot 4)
            assertTrue(storage.extract(5, 1, tx).isEmpty());       // gold ingot now depleted (slot 5)
            assertTrue(tx.tryCommit());
        }

        assertEquals(0, iron.storage.pooledCount);
        assertEquals(0, gold.storage.pooledCount);
    }
    @Property(tries = 150)
    void extractingBlocksAndIngotsPreservesTheSharedPool(
            @ForAll @IntRange(min = 0, max = 500) int ingots,
            @ForAll @IntRange(min = 0, max = 64) int requestedBlocks,
            @ForAll @IntRange(min = 0, max = 64) int requestedIngots,
            @ForAll boolean commit) {
        init();
        FakeCompactingGroup group = twoTierIron(ingots);
        TransactionalItemStorage storage = adapt(group);
        int blocks = Math.min(ingots / 9, requestedBlocks);
        int looseIngots = Math.min(ingots - 9 * blocks, requestedIngots);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(blocks, storage.extract(1, requestedBlocks, tx).getCount());
            assertEquals(looseIngots, storage.extract(2, requestedIngots, tx).getCount());
            assertEquals(ingots, group.storage.pooledCount);
            if (commit) assertTrue(tx.tryCommit());
        }
        assertEquals(ingots - (commit ? 9 * blocks + looseIngots : 0), group.storage.pooledCount);
    }

}
