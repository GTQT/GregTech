package gregtech.api.worldgen.bedrockOres;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.bedrockOres.VeinHelper.OreWeightEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VeinHelperSelectionTest {

    private static IModuleManager prevModuleManager;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void pickOresByWeightPreservesExactCountsAndDistinctMetadata() {
        List<OreWeightEntry> pool = Arrays.asList(
                new OreWeightEntry(10, new ItemStack(Blocks.WOOL, 1, 0)),
                new OreWeightEntry(10, new ItemStack(Blocks.WOOL, 1, 14)));
        List<ItemStack> picked = VeinHelper.pickOresByWeight(pool, 200, new Random(11L));
        int meta0 = 0;
        int meta14 = 0;
        for (ItemStack s : picked) {
            assertTrue(s.getCount() <= s.getMaxStackSize());
            if (s.getMetadata() == 0) meta0 += s.getCount();
            else if (s.getMetadata() == 14) meta14 += s.getCount();
        }
        assertTrue(meta0 > 0 && meta14 > 0);
        assertEquals(200, meta0 + meta14);
        assertTrue(picked.stream().anyMatch(s -> s.getCount() > 1));
    }

    @Test
    void pickOresByWeightRejectsInvalidInputsAndEmptyOrUnregisteredKeys() {
        List<OreWeightEntry> valid = Collections.singletonList(new OreWeightEntry(5, new ItemStack(Blocks.WOOL, 1, 0)));
        List<OreWeightEntry> zero = Collections.singletonList(new OreWeightEntry(0, new ItemStack(Blocks.WOOL, 1, 0)));
        List<OreWeightEntry> onlyEmpty = Collections.singletonList(new OreWeightEntry(1, ItemStack.EMPTY));
        List<OreWeightEntry> onlyUnreg = Collections.singletonList(new OreWeightEntry(1, new ItemStack(new Item())));

        assertTrue(VeinHelper.pickOresByWeight(null, 5, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickOresByWeight(Collections.emptyList(), 5, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickOresByWeight(valid, 0, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickOresByWeight(valid, -1, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickOresByWeight(zero, 5, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickOresByWeight(onlyEmpty, 3, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickOresByWeight(onlyUnreg, 3, new Random(1L)).isEmpty());
    }

    @Test
    void pickOresAndDistinctUseStrictRollBoundary() {
        List<OreWeightEntry> weighted = Arrays.asList(
                new OreWeightEntry(3, new ItemStack(Blocks.WOOL, 1, 0)),
                new OreWeightEntry(7, new ItemStack(Blocks.WOOL, 1, 14)));
        Random rollThree = new Random(0L) {
            @Override
            public int nextInt(int bound) {
                return 3;
            }
        };
        List<ItemStack> picked = VeinHelper.pickOresByWeight(weighted, 1, rollThree);
        assertEquals(1, picked.size());
        assertEquals(14, picked.get(0).getMetadata());
        assertEquals(1, picked.get(0).getCount());

        List<ItemStack> distinct = VeinHelper.pickDistinctOresByWeight(weighted, 1, rollThree);
        assertEquals(1, distinct.size());
        assertEquals(14, distinct.get(0).getMetadata());
        assertEquals(1, distinct.get(0).getCount());
    }

    @Test
    void pickDistinctOresByWeightHandlesBoundsStopsOnZeroAndCopiesStacks() {
        ItemStack srcA = new ItemStack(Blocks.WOOL, 4, 0);
        ItemStack srcB = new ItemStack(Blocks.WOOL, 4, 14);
        List<OreWeightEntry> pool = Arrays.asList(new OreWeightEntry(5, srcA), new OreWeightEntry(5, srcB));
        List<OreWeightEntry> zeroPool = Collections.singletonList(new OreWeightEntry(0, new ItemStack(Blocks.STONE)));

        assertTrue(VeinHelper.pickDistinctOresByWeight(null, 2, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickDistinctOresByWeight(Collections.emptyList(), 2, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickDistinctOresByWeight(pool, 0, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickDistinctOresByWeight(pool, -1, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.pickDistinctOresByWeight(zeroPool, 2, new Random(1L)).isEmpty());

        List<ItemStack> picked = VeinHelper.pickDistinctOresByWeight(pool, 5, new Random(3L));
        assertEquals(2, picked.size());
        assertEquals(1, picked.get(0).getCount());
        assertEquals(1, picked.get(1).getCount());
        picked.get(0).setCount(9);
        assertEquals(4, srcA.getCount());
        assertEquals(4, srcB.getCount());
    }
}
