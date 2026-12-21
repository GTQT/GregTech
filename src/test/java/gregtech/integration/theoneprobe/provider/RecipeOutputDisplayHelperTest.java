package gregtech.integration.theoneprobe.provider;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeOutputDisplayHelperTest {

    @Test
    void formatsChanceDeterministicallyAcrossBoundaries() {
        assertEquals("0%", RecipeOutputDisplayHelper.formatChance(0));
        assertEquals("14%", RecipeOutputDisplayHelper.formatChance(1400));
        assertEquals("14.5%", RecipeOutputDisplayHelper.formatChance(1450));
        assertEquals("11.1%", RecipeOutputDisplayHelper.formatChance(1111));
        assertEquals("100%", RecipeOutputDisplayHelper.formatChance(10000));
        assertEquals("14%", RecipeOutputInfoProvider.formatChance(1400));
    }

    @Test
    void evaluatesDetailLimitCondenseSliceAndRowLimits() {
        assertTrue(RecipeOutputDisplayHelper.shouldShowDetailed(2, 2, 4, false));
        assertFalse(RecipeOutputDisplayHelper.shouldShowDetailed(3, 2, 4, false));
        assertFalse(RecipeOutputDisplayHelper.shouldShowDetailed(1, 1, 4, true));
        // Overflow-safe sum check: MAX_VALUE + 1 must not wrap negative and look <= detailLimit
        assertFalse(RecipeOutputDisplayHelper.shouldShowDetailed(Integer.MAX_VALUE, 1, 4, false));

        assertTrue(RecipeOutputDisplayHelper.shouldCondense(1, 1));
        assertFalse(RecipeOutputDisplayHelper.shouldCondense(2, 1));
        assertFalse(RecipeOutputDisplayHelper.shouldCondense(1, 0));

        assertEquals(0, RecipeOutputDisplayHelper.safeNonChancedCount(0, 3));
        assertEquals(0, RecipeOutputDisplayHelper.safeNonChancedCount(3, -1));
        assertEquals(2, RecipeOutputDisplayHelper.safeNonChancedCount(5, 2));
        assertEquals(3, RecipeOutputDisplayHelper.safeNonChancedCount(3, 8));

        assertEquals(0, RecipeOutputDisplayHelper.rowDisplayLimit(0, 5));
        assertEquals(0, RecipeOutputDisplayHelper.rowDisplayLimit(5, 0));
        assertEquals(3, RecipeOutputDisplayHelper.rowDisplayLimit(3, 5));
        assertEquals(5, RecipeOutputDisplayHelper.rowDisplayLimit(9, 5));
    }

    @Test
    void saturatingAddAndAggregateUniquePreserveOrderAndPreventOverflow() {
        assertEquals(Integer.MAX_VALUE, RecipeOutputDisplayHelper.saturatingAdd(Integer.MAX_VALUE - 5, 10));
        assertEquals(0, RecipeOutputDisplayHelper.saturatingAdd(5, -10));
        assertEquals(15, RecipeOutputDisplayHelper.saturatingAdd(5, 10));

        assertTrue(RecipeOutputDisplayHelper.aggregateUnique(null, String::isEmpty, s -> s, String::length).isEmpty());
        assertTrue(RecipeOutputDisplayHelper.aggregateUnique(
                Collections.emptyList(), String::isEmpty, s -> s, String::length).isEmpty());

        List<String> entries = Arrays.asList("iron:10", null, "", "copper:5", "iron:20", "gold:2147483640", "gold:100");
        Map<String, Integer> result = RecipeOutputDisplayHelper.aggregateUnique(
                entries,
                String::isEmpty,
                s -> s.substring(0, s.indexOf(':')),
                s -> Integer.parseInt(s.substring(s.indexOf(':') + 1)));

        assertEquals(Arrays.asList("iron", "copper", "gold"), new ArrayList<>(result.keySet()));
        assertEquals(Integer.valueOf(30), result.get("iron"));
        assertEquals(Integer.valueOf(5), result.get("copper"));
        assertEquals(Integer.valueOf(Integer.MAX_VALUE), result.get("gold"));
    }
}
