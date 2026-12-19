package gregtech.common.worldgen;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LootTableHelperTest {

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    void fillInventoryConservesItemsAndRespectsOccupiedAndFullInventories() {
        ItemStackHandler inv = new ItemStackHandler(4);
        inv.setStackInSlot(0, new ItemStack(Items.APPLE, 1));
        List<ItemStack> loot = new ArrayList<>(Arrays.asList(new ItemStack(Items.IRON_INGOT, 16), ItemStack.EMPTY));
        LootTableHelper.fillInventory(inv, new Random(7L), loot);

        int totalIron = 0;
        int ironSlots = 0;
        for (int i = 1; i < inv.getSlots(); i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (!s.isEmpty()) {
                assertEquals(Items.IRON_INGOT, s.getItem());
                totalIron += s.getCount();
                ironSlots++;
            }
        }
        assertEquals(16, totalIron);
        assertTrue(ironSlots <= 3);
        assertEquals(Items.APPLE, inv.getStackInSlot(0).getItem());

        ItemStackHandler full = new ItemStackHandler(1);
        full.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 1));
        LootTableHelper.fillInventory(full, new Random(1L),
                new ArrayList<>(Collections.singletonList(new ItemStack(Items.DIAMOND, 2))));
        assertEquals(Items.GOLD_INGOT, full.getStackInSlot(0).getItem());
    }

    @Test
    void fillInventorySplitsAcrossNonSequentialSlotsWithFixedSeed() {
        ItemStackHandler inv = new ItemStackHandler(10);
        List<ItemStack> loot = new ArrayList<>(Collections.singletonList(new ItemStack(Items.IRON_INGOT, 32)));
        LootTableHelper.fillInventory(inv, new Random(7L), loot);

        int totalIron = 0;
        List<Integer> usedSlots = new ArrayList<>();
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (!s.isEmpty()) {
                assertEquals(Items.IRON_INGOT, s.getItem());
                totalIron += s.getCount();
                usedSlots.add(i);
            }
        }
        // Seed 7L produces counts [17, 10, 1, 3, 1] placed into popped slots [6, 2, 5, 8, 4]
        assertEquals(32, totalIron);
        assertEquals(5, usedSlots.size());
        assertFalse(usedSlots.equals(Arrays.asList(5, 6, 7, 8, 9)));
        assertEquals(17, inv.getStackInSlot(6).getCount());
    }

    @Test
    void shuffleItemsDoesNotSplitWhenBudgetIsTight() {
        List<ItemStack> stacks = new ArrayList<>(Arrays.asList(
                new ItemStack(Items.COAL, 16),
                new ItemStack(Items.IRON_INGOT, 2),
                new ItemStack(Items.GOLD_INGOT, 2)));
        LootTableHelper.shuffleItems(stacks, 3, new Random(13L));
        assertEquals(3, stacks.size());
        int coal = 0;
        int iron = 0;
        int gold = 0;
        for (ItemStack s : stacks) {
            if (s.getItem() == Items.COAL) {
                assertEquals(16, s.getCount());
                coal += s.getCount();
            }
            if (s.getItem() == Items.IRON_INGOT) iron += s.getCount();
            if (s.getItem() == Items.GOLD_INGOT) gold += s.getCount();
        }
        assertEquals(16, coal);
        assertEquals(2, iron);
        assertEquals(2, gold);
    }

    @Test
    void shuffleItemsRemovesEmptyAndRespectsCountFourThreshold() {
        List<ItemStack> withEmpty = new ArrayList<>(Arrays.asList(
                new ItemStack(Items.IRON_INGOT, 1), ItemStack.EMPTY, ItemStack.EMPTY));
        LootTableHelper.shuffleItems(withEmpty, 5, new Random(3L));
        assertEquals(1, withEmpty.size());
        assertFalse(withEmpty.get(0).isEmpty());

        List<ItemStack> four = new ArrayList<>(Collections.singletonList(new ItemStack(Items.COAL, 4)));
        LootTableHelper.shuffleItems(four, 5, new Random(3L));
        assertEquals(1, four.size());
        assertEquals(4, four.get(0).getCount());

        List<ItemStack> five = new ArrayList<>(Collections.singletonList(new ItemStack(Items.COAL, 5)));
        LootTableHelper.shuffleItems(five, 5, new Random(3L));
        assertTrue(five.size() >= 2);
        assertEquals(5, five.stream().mapToInt(ItemStack::getCount).sum());

        List<ItemStack> singleSlot = new ArrayList<>(Collections.singletonList(new ItemStack(Items.REDSTONE, 20)));
        LootTableHelper.shuffleItems(singleSlot, 1, new Random(3L));
        assertEquals(1, singleSlot.size());
        assertEquals(20, singleSlot.get(0).getCount());
    }

    @Test
    void shuffleItemsRespectsThirdToHalfSplitBoundsOnFirstSplit() {
        List<ItemStack> minSplit = new ArrayList<>(Collections.singletonList(new ItemStack(Items.EMERALD, 30)));
        LootTableHelper.shuffleItems(minSplit, 2, fixedRandom(false, true));
        assertEquals(2, minSplit.size());
        int[] minCounts = minSplit.stream().mapToInt(ItemStack::getCount).sorted().toArray();
        assertEquals(10, minCounts[0]);
        assertEquals(20, minCounts[1]);

        List<ItemStack> maxSplit = new ArrayList<>(Collections.singletonList(new ItemStack(Items.EMERALD, 30)));
        LootTableHelper.shuffleItems(maxSplit, 2, fixedRandom(true, true));
        assertEquals(2, maxSplit.size());
        int[] maxCounts = maxSplit.stream().mapToInt(ItemStack::getCount).sorted().toArray();
        assertEquals(15, maxCounts[0]);
        assertEquals(15, maxCounts[1]);
    }

    @Test
    void shuffleItemsReinsertsLargeSplitsStopsAtSlotBudgetAndShufflesOrder() {
        List<ItemStack> stacks = new ArrayList<>(Collections.singletonList(new ItemStack(Items.EMERALD, 30)));
        LootTableHelper.shuffleItems(stacks, 10, fixedRandom(false, true));
        assertEquals(10, stacks.size());
        assertEquals(30, stacks.stream().mapToInt(ItemStack::getCount).sum());
        int[] counts = stacks.stream().mapToInt(ItemStack::getCount).sorted().toArray();
        assertEquals(1, counts[0]);
        assertEquals(7, counts[9]);

        List<Item> original = Arrays.asList(
                Items.COAL, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.EMERALD);
        List<ItemStack> multi = new ArrayList<>();
        for (Item item : original) {
            multi.add(new ItemStack(item, 1));
        }
        LootTableHelper.shuffleItems(multi, 5, new Random(13L));
        List<Item> shuffled = new ArrayList<>();
        for (ItemStack s : multi) {
            shuffled.add(s.getItem());
        }
        assertFalse(original.equals(shuffled));
    }

    private static Random fixedRandom(boolean maxBound, boolean boolVal) {
        return new Random() {
            @Override
            public int nextInt(int bound) {
                return maxBound ? bound - 1 : 0;
            }

            @Override
            public boolean nextBoolean() {
                return boolVal;
            }
        };
    }
}
