package gregtech.integration.jei.basic;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreVeinMathHelperTest {

    @Test
    void resolvesMinAndMaxHeightWithAndWithoutCubicChunks() {
        assertEquals(255, OreVeinMathHelper.resolveMaxHeight(Integer.MAX_VALUE, false));
        assertEquals(Integer.MAX_VALUE, OreVeinMathHelper.resolveMaxHeight(Integer.MAX_VALUE, true));
        assertEquals(80, OreVeinMathHelper.resolveMaxHeight(80, false));
        assertEquals(80, OreVeinMathHelper.resolveMaxHeight(80, true));

        assertEquals(0, OreVeinMathHelper.resolveMinHeight(Integer.MIN_VALUE, false));
        assertEquals(Integer.MIN_VALUE, OreVeinMathHelper.resolveMinHeight(Integer.MIN_VALUE, true));
        assertEquals(12, OreVeinMathHelper.resolveMinHeight(12, false));
        assertEquals(-40, OreVeinMathHelper.resolveMinHeight(-40, true));
    }

    @Test
    void computesWeightPercentsSafelyAcrossEdgeAndNullInputs() {
        assertEquals(0, OreVeinMathHelper.computeWeightPercent(10, 0));
        assertEquals(0, OreVeinMathHelper.computeWeightPercent(10, -5));
        assertEquals(0, OreVeinMathHelper.computeWeightPercent(0, 100));
        assertEquals(0, OreVeinMathHelper.computeWeightPercent(-1, 100));
        assertEquals(33, OreVeinMathHelper.computeWeightPercent(1, 3));
        assertEquals(67, OreVeinMathHelper.computeWeightPercent(2, 3));
        assertEquals(100, OreVeinMathHelper.computeWeightPercent(50, 50));

        assertTrue(OreVeinMathHelper.computeOreWeightPercents(null, 10, 2).isEmpty());
        assertTrue(OreVeinMathHelper.computeOreWeightPercents(Collections.emptyList(), 10, 2).isEmpty());
        assertTrue(OreVeinMathHelper.computeOreWeightPercents(Arrays.asList(1, 2), 0, 2).isEmpty());
        assertTrue(OreVeinMathHelper.computeOreWeightPercents(Arrays.asList(1, 2), 3, 0).isEmpty());

        assertEquals(Arrays.asList(25, 0),
                OreVeinMathHelper.computeOreWeightPercents(Arrays.asList(1, null, 3), 4, 2));
        assertEquals(Arrays.asList(25, 75),
                OreVeinMathHelper.computeOreWeightPercents(Arrays.asList(1, 3), 4, 5));
    }

    @Test
    void guardsSafeGetOreWeightTooltipIndexAndLayeredKeys() {
        List<Integer> weights = Arrays.asList(40, 35, 25);
        assertEquals(-1, OreVeinMathHelper.safeGetOreWeight(null, 0));
        assertEquals(-1, OreVeinMathHelper.safeGetOreWeight(weights, -1));
        assertEquals(40, OreVeinMathHelper.safeGetOreWeight(weights, 0));
        assertEquals(25, OreVeinMathHelper.safeGetOreWeight(weights, 2));
        assertEquals(-1, OreVeinMathHelper.safeGetOreWeight(weights, 3));

        assertEquals(-1, OreVeinMathHelper.computeWeightTooltipEntryIndex(1, 3));
        assertEquals(0, OreVeinMathHelper.computeWeightTooltipEntryIndex(2, 3));
        assertEquals(2, OreVeinMathHelper.computeWeightTooltipEntryIndex(4, 3));
        assertEquals(-1, OreVeinMathHelper.computeWeightTooltipEntryIndex(5, 3));
        assertEquals(-1, OreVeinMathHelper.computeWeightTooltipEntryIndex(2, 0));

        assertNull(OreVeinMathHelper.layeredTooltipHeaderKey(1));
        assertEquals("gregtech.jei.ore.primary_1", OreVeinMathHelper.layeredTooltipHeaderKey(2));
        assertEquals("gregtech.jei.ore.secondary_1", OreVeinMathHelper.layeredTooltipHeaderKey(3));
        assertEquals("gregtech.jei.ore.between_1", OreVeinMathHelper.layeredTooltipHeaderKey(4));
        assertEquals("gregtech.jei.ore.sporadic_1", OreVeinMathHelper.layeredTooltipHeaderKey(5));
        assertNull(OreVeinMathHelper.layeredTooltipHeaderKey(6));

        assertNull(OreVeinMathHelper.layeredTooltipDetailKey(1));
        assertEquals("gregtech.jei.ore.primary_2", OreVeinMathHelper.layeredTooltipDetailKey(2));
        assertEquals("gregtech.jei.ore.secondary_2", OreVeinMathHelper.layeredTooltipDetailKey(3));
        assertEquals("gregtech.jei.ore.between_2", OreVeinMathHelper.layeredTooltipDetailKey(4));
        assertEquals("gregtech.jei.ore.sporadic_2", OreVeinMathHelper.layeredTooltipDetailKey(5));
        assertNull(OreVeinMathHelper.layeredTooltipDetailKey(6));
    }

    @Test
    void groupsConsecutiveItemsAndHandlesEmptyNullAndSingleGroup() {
        assertTrue(OreVeinMathHelper.groupByConsecutiveKey(null, Object::toString, false).isEmpty());
        assertTrue(OreVeinMathHelper.groupByConsecutiveKey(Collections.emptyList(), Object::toString, false).isEmpty());

        List<String> items = Arrays.asList("fe_1", "fe_2", "cu_1", "fe_3", null, null);
        List<List<String>> single = OreVeinMathHelper.groupByConsecutiveKey(items, s -> s, true);
        assertEquals(1, single.size());
        assertEquals(items, single.get(0));

        List<List<String>> grouped = OreVeinMathHelper.groupByConsecutiveKey(
                items, s -> s == null ? null : s.substring(0, 2), false);
        assertEquals(4, grouped.size());
        assertEquals(Arrays.asList("fe_1", "fe_2"), grouped.get(0));
        assertEquals(Collections.singletonList("cu_1"), grouped.get(1));
        assertEquals(Collections.singletonList("fe_3"), grouped.get(2));
        assertEquals(Arrays.asList((String) null, null), grouped.get(3));
    }

    @Property
    void weightPercentAlwaysFallsWithinZeroToHundred(
            @ForAll @IntRange(min = 1, max = 10_000) int totalWeight,
            @ForAll @IntRange(min = 0, max = 10_000) int rawEntry) {
        int entry = Math.min(rawEntry, totalWeight);
        int pct = OreVeinMathHelper.computeWeightPercent(entry, totalWeight);
        assertTrue(pct >= 0 && pct <= 100);
        if (entry == totalWeight) {
            assertEquals(100, pct);
        }
    }

    @Property
    void consecutiveGroupingPreservesExactOrderAndElements(@ForAll List<@IntRange(min = 0, max = 3) Integer> keys) {
        List<List<Integer>> grouped = OreVeinMathHelper.groupByConsecutiveKey(keys, k -> k, false);
        List<Integer> flattened = new ArrayList<>();
        Integer previousGroupKey = null;
        for (List<Integer> group : grouped) {
            assertTrue(!group.isEmpty());
            Integer groupKey = group.get(0);
            assertTrue(!groupKey.equals(previousGroupKey));
            previousGroupKey = groupKey;
            flattened.addAll(group);
        }
        assertEquals(keys, flattened);
    }
}
