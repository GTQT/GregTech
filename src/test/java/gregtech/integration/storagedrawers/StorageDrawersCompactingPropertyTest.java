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
import net.jqwik.api.constraints.Size;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageDrawersCompactingPropertyTest {

    private static final int[] THREE_RATES = { 81, 9, 1 };
    private static StorageDrawersReflector reflector;

    private static StorageDrawersReflector getReflector() {
        if (reflector == null) {
            Bootstrap.register();
            reflector = FakeDrawerApi.reflector();
        }
        return reflector;
    }

    private static FakeCompactingGroup threeTierIron(int initialUnits, int maxUnits, boolean voiding) {
        ItemStack[] protos = {
                new ItemStack(Blocks.IRON_BLOCK), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_NUGGET)
        };
        return new FakeCompactingGroup(protos, THREE_RATES, initialUnits, maxUnits, voiding);
    }

    private static TransactionalItemStorage adapt(FakeIDrawerGroup group) {
        return new StorageDrawersTransactionalStorage(new FakeDrawerItemHandler(group), group, getReflector());
    }

    @Property(tries = 120)
    void threeTierNestedExtractInsertRollbackStrictlyConservesBaseUnits(
            @ForAll @IntRange(min = 1, max = 500) int initialUnits,
            @ForAll @Size(min = 1, max = 25) List<@IntRange(min = 0, max = 35) Integer> steps,
            @ForAll boolean outerCommit) {
        int maxUnits = 810;
        FakeCompactingGroup group = threeTierIron(initialUnits, maxUnits, false);
        TransactionalItemStorage storage = adapt(group);
        ItemStack[] protos = {
                new ItemStack(Blocks.IRON_BLOCK), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_NUGGET)
        };
        int finalExpected = runCompactingModel(storage, group, protos, initialUnits, maxUnits, steps, outerCommit);
        assertEquals(finalExpected, group.storage.pooledCount);
        if (!outerCommit || finalExpected == initialUnits) {
            assertEquals(0, group.storage.mutationCount);
        }
    }

    @Property(tries = 80)
    void voidingPoolAndMultiPoolControllerIsolateAndConserveUnits(
            @ForAll @IntRange(min = 1, max = 90) int ironInit,
            @ForAll @IntRange(min = 1, max = 90) int goldInit,
            @ForAll @IntRange(min = 0, max = 12) int takeIronBlocks,
            @ForAll @IntRange(min = 0, max = 15) int addIronIngots,
            @ForAll @IntRange(min = 0, max = 12) int takeGoldIngots,
            @ForAll boolean commit) {
        FakeCompactingGroup iron = new FakeCompactingGroup(
                new ItemStack[] { new ItemStack(Blocks.IRON_BLOCK), new ItemStack(Items.IRON_INGOT), ItemStack.EMPTY },
                new int[] { 9, 1, 0 }, ironInit, 100, true);
        FakeCompactingGroup gold = new FakeCompactingGroup(
                new ItemStack[] { new ItemStack(Blocks.GOLD_BLOCK), new ItemStack(Items.GOLD_INGOT), ItemStack.EMPTY },
                new int[] { 9, 1, 0 }, goldInit, 100, false);
        TransactionalItemStorage storage = adapt(new FakeControllerGroup(iron, gold));
        int expIron = ironInit;
        int expGold = goldInit;
        try (Transaction tx = Transaction.openOuter()) {
            int takenB = storage.extract(1, takeIronBlocks, tx).getCount();
            expIron -= takenB * 9;
            assertTrue(storage.insert(2, new ItemStack(Items.IRON_INGOT, addIronIngots), tx).isEmpty());
            expIron = Math.min(100, expIron + addIronIngots);
            int takenG = storage.extract(5, takeGoldIngots, tx).getCount();
            expGold -= takenG;
            assertEquals(0, iron.storage.mutationCount + gold.storage.mutationCount);
            if (commit) assertTrue(tx.tryCommit());
        }
        assertEquals(commit ? expIron : ironInit, iron.storage.pooledCount);
        assertEquals(commit ? expGold : goldInit, gold.storage.pooledCount);
    }

    private static int runCompactingModel(TransactionalItemStorage storage, FakeCompactingGroup group,
                                          ItemStack[] protos, int initialUnits, int maxUnits,
                                          List<Integer> steps, boolean outerCommit) {
        int units = initialUnits;
        int netUnits = 0;
        Deque<Transaction> txStack = new ArrayDeque<>();
        Deque<int[]> snapStack = new ArrayDeque<>();
        txStack.push(Transaction.openOuter());
        snapStack.push(new int[] { units, netUnits });
        try {
            for (int code : steps) {
                int op = code % 6;
                int tier = (code / 6) % 3;
                int qty = 1 + (code % 7);
                if (op == 0 && txStack.size() < 4) {
                    txStack.push(txStack.peek().openNested());
                    snapStack.push(new int[] { units, netUnits });
                } else if (op == 1 && txStack.size() > 1) {
                    assertTrue(txStack.pop().tryCommit());
                    snapStack.pop();
                } else if (op == 2 && txStack.size() > 1) {
                    txStack.pop().abort();
                    int[] prev = snapStack.pop();
                    units = prev[0];
                    netUnits = prev[1];
                } else if (op == 3) {
                    int got = storage.extract(tier + 1, qty, txStack.peek()).getCount();
                    int exp = Math.min(qty, units / THREE_RATES[tier]);
                    assertEquals(exp, got);
                    units -= exp * THREE_RATES[tier];
                    netUnits -= exp * THREE_RATES[tier];
                } else {
                    int targetSlot = (op == 4) ? 0 : (tier + 1);
                    ItemStack rem = storage.insert(targetSlot, new ItemStack(protos[tier].getItem(), qty),
                            txStack.peek());
                    int expAcc = Math.min(qty, (maxUnits - units) / THREE_RATES[tier]);
                    assertEquals(qty - expAcc, rem.getCount());
                    units += expAcc * THREE_RATES[tier];
                    netUnits += expAcc * THREE_RATES[tier];
                }
                assertEquals(units / 81, storage.getStackInSlot(1).getCount());
                assertEquals(units / 9, storage.getStackInSlot(2).getCount());
                assertEquals(units, storage.getStackInSlot(3).getCount());
                assertEquals(0, group.storage.mutationCount);
            }
            while (txStack.size() > 1) {
                assertTrue(txStack.pop().tryCommit());
                snapStack.pop();
            }
            Transaction outer = txStack.pop();
            int[] root = snapStack.pop();
            if (outerCommit) assertTrue(outer.tryCommit());
            else { outer.abort(); units = root[0]; netUnits = root[1]; }
        } finally {
            while (!txStack.isEmpty()) txStack.pop().close();
        }
        assertEquals(initialUnits + netUnits, units);
        return units;
    }
}
