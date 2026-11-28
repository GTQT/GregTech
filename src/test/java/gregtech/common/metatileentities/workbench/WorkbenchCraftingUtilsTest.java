package gregtech.common.metatileentities.workbench;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchCraftingUtilsTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void missingItemsMap_mergesDistinctStackInstancesAndIsolatesStoredKeys() {
        Object2IntLinkedOpenCustomHashMap<ItemStack> map = CraftingChainSolver.createMissingItemsMap();
        ItemStack ironA = new ItemStack(Items.IRON_INGOT, 4);
        ItemStack ironB = new ItemStack(Items.IRON_INGOT, 2);
        ItemStack dyeMeta1 = new ItemStack(Items.DYE, 1, 1);
        ItemStack dyeMeta2 = new ItemStack(Items.DYE, 1, 2);

        CraftingChainSolver.addMissing(map, ironA, 3);
        ironA.setCount(64);
        CraftingChainSolver.addMissing(map, ironB, 5);
        CraftingChainSolver.addMissing(map, dyeMeta1, 2);
        CraftingChainSolver.addMissing(map, dyeMeta2, 7);

        assertEquals(3, map.size());
        assertEquals(8, map.getInt(new ItemStack(Items.IRON_INGOT)));
        assertEquals(2, map.getInt(new ItemStack(Items.DYE, 1, 1)));
        assertEquals(7, map.getInt(new ItemStack(Items.DYE, 1, 2)));
        assertEquals(1, map.keySet().iterator().next().getCount());
    }

    @Test
    void missingMapsEqual_comparesByItemAndMetadataIgnoringInsertionOrder() {
        Object2IntLinkedOpenCustomHashMap<ItemStack> a = CraftingChainSolver.createMissingItemsMap();
        CraftingChainSolver.addMissing(a, new ItemStack(Items.IRON_INGOT), 3);
        CraftingChainSolver.addMissing(a, new ItemStack(Items.GOLD_INGOT), 5);

        Object2IntLinkedOpenCustomHashMap<ItemStack> b = CraftingChainSolver.createMissingItemsMap();
        CraftingChainSolver.addMissing(b, new ItemStack(Items.GOLD_INGOT), 5);
        CraftingChainSolver.addMissing(b, new ItemStack(Items.IRON_INGOT), 3);

        assertTrue(CraftingChainSolver.missingMapsEqual(a, b));
        assertTrue(CraftingChainSolver.missingMapsEqual(Collections.emptyMap(),
                CraftingChainSolver.createMissingItemsMap()));

        Map<ItemStack, Integer> plain = new LinkedHashMap<>();
        plain.put(new ItemStack(Items.IRON_INGOT), 3);
        plain.put(new ItemStack(Items.GOLD_INGOT), 5);
        assertTrue(CraftingChainSolver.missingMapsEqual(a, plain));

        CraftingChainSolver.addMissing(b, new ItemStack(Items.IRON_INGOT), 1);
        assertFalse(CraftingChainSolver.missingMapsEqual(a, b));
    }

    @Test
    void scanTickOffset_alwaysInRangeIncludingIntegerMinValue() {
        int interval = 20;
        int[] hashes = { Integer.MIN_VALUE, -1001, -20, -1, 0, 1, 19, 20, Integer.MAX_VALUE };
        for (int hash : hashes) {
            int offset = IWorkbenchHolder.scanTickOffset(hash, interval);
            assertTrue(offset >= 0 && offset < interval,
                    "Offset out of range for hash " + hash + ": " + offset);
        }
        assertEquals(12, IWorkbenchHolder.scanTickOffset(Integer.MIN_VALUE, interval));
    }
}
