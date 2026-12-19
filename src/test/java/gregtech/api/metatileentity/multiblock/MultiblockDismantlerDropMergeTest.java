package gregtech.api.metatileentity.multiblock;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockDismantlerDropMergeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void mergeDropsHandlesEmptyListAndSkipsEmptyStacks() {
        assertTrue(MultiblockDismantler.mergeDrops(Collections.emptyList()).isEmpty());
        assertTrue(MultiblockDismantler.mergeDrops(Arrays.asList(ItemStack.EMPTY, ItemStack.EMPTY)).isEmpty());
    }

    @Test
    void mergeDropsCombinesMatchingStacksSplitsAtMaxAndPreservesOrder() {
        List<ItemStack> merged = MultiblockDismantler.mergeDrops(Arrays.asList(
                new ItemStack(Items.IRON_INGOT, 40),
                ItemStack.EMPTY,
                new ItemStack(Items.GOLD_INGOT, 5),
                new ItemStack(Items.IRON_INGOT, 34),
                new ItemStack(Items.DIAMOND_PICKAXE, 1)));

        assertEquals(4, merged.size());
        assertEquals(Items.IRON_INGOT, merged.get(0).getItem());
        assertEquals(64, merged.get(0).getCount());
        assertEquals(Items.IRON_INGOT, merged.get(1).getItem());
        assertEquals(10, merged.get(1).getCount());
        assertEquals(Items.GOLD_INGOT, merged.get(2).getItem());
        assertEquals(5, merged.get(2).getCount());
        assertEquals(Items.DIAMOND_PICKAXE, merged.get(3).getItem());
        assertEquals(1, merged.get(3).getCount());
    }
}
