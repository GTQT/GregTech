package gregtech.loaders.recipe;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.stack.MaterialStack;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecyclingOutputPrioritizationTest {

    private static Material mat(String name) {
        return new Material(new ResourceLocation("test", name)) {};
    }

    @Test
    void filterAndSortRecyclableDropsNullSmallAndDustlessEntries() {
        Material iron = mat("rec_iron");
        Material copper = mat("rec_copper");
        Material gas = mat("rec_gas");
        assertTrue(RecyclingRecipeHelper.filterAndSortRecyclable(null, 10L, m -> true).isEmpty());
        assertTrue(RecyclingRecipeHelper.filterAndSortRecyclable(Collections.emptyList(), 10L, m -> true).isEmpty());

        List<MaterialStack> input = Arrays.asList(
                null,
                new MaterialStack(null, 50L),
                new MaterialStack(iron, 9L),
                new MaterialStack(gas, 100L),
                new MaterialStack(copper, 10L),
                new MaterialStack(iron, 40L));
        List<MaterialStack> out = RecyclingRecipeHelper.filterAndSortRecyclable(input, 10L, m -> m != gas);

        assertEquals(2, out.size());
        assertSame(iron, out.get(0).material);
        assertEquals(40L, out.get(0).amount);
        assertSame(copper, out.get(1).material);
        assertEquals(10L, out.get(1).amount);
    }

    @Test
    void combineMaterialAmountsMergesDuplicatesPreservesOrderAndClamps() {
        Material iron = mat("comb_iron");
        Material tin = mat("comb_tin");
        assertTrue(RecyclingRecipeHelper.combineMaterialAmounts(null).isEmpty());
        assertTrue(RecyclingRecipeHelper.combineMaterialAmounts(Collections.emptyList()).isEmpty());

        List<MaterialStack> raw = Arrays.asList(
                null,
                new MaterialStack(null, 5L),
                new MaterialStack(iron, 0L),
                new MaterialStack(iron, Long.MAX_VALUE - 5L),
                new MaterialStack(tin, 12L),
                new MaterialStack(iron, 10L),
                new MaterialStack(tin, 8L));
        List<MaterialStack> merged = RecyclingRecipeHelper.combineMaterialAmounts(raw);

        assertEquals(2, merged.size());
        assertSame(iron, merged.get(0).material);
        assertEquals(Long.MAX_VALUE, merged.get(0).amount);
        assertSame(tin, merged.get(1).material);
        assertEquals(20L, merged.get(1).amount);
    }

    @Test
    void prioritizeAndLimitOutputsHandlesNullEmptyAndNonPositiveLimit() {
        Material steel = mat("prio_guard_steel");
        Material ash = mat("prio_guard_ash");
        List<MaterialStack> single = Collections.singletonList(new MaterialStack(steel, 64L));

        assertTrue(RecyclingRecipeHelper.<MaterialStack>prioritizeAndLimitOutputs(
                null, ms -> ms.material, ms -> ms.amount, m -> m == ash, 4).isEmpty());
        assertTrue(RecyclingRecipeHelper.<MaterialStack>prioritizeAndLimitOutputs(
                Collections.emptyList(), ms -> ms.material, ms -> ms.amount, m -> m == ash, 4).isEmpty());
        assertTrue(RecyclingRecipeHelper.prioritizeAndLimitOutputs(
                single, ms -> ms.material, ms -> ms.amount, m -> m == ash, 0).isEmpty());
        assertTrue(RecyclingRecipeHelper.prioritizeAndLimitOutputs(
                single, ms -> ms.material, ms -> ms.amount, m -> m == ash, -1).isEmpty());
    }

    @Test
    void prioritizeAndLimitOutputsPreservesSplitStacksAndOrdersDuplicatesAndAshLast() {
        Material steel = mat("prio_steel");
        Material copper = mat("prio_copper");
        Material ash = mat("prio_ash");
        List<MaterialStack> entries = Arrays.asList(
                new MaterialStack(steel, 12L),
                new MaterialStack(copper, 30L),
                new MaterialStack(ash, 1000L),
                new MaterialStack(steel, 64L),
                new MaterialStack(steel, 64L));

        List<MaterialStack> ordered = RecyclingRecipeHelper.prioritizeAndLimitOutputs(
                entries, ms -> ms.material, ms -> ms.amount, m -> m == ash, 4);

        assertEquals(4, ordered.size());
        assertSame(steel, ordered.get(0).material);
        assertEquals(64L, ordered.get(0).amount);
        assertSame(copper, ordered.get(1).material);
        assertEquals(30L, ordered.get(1).amount);
        assertSame(steel, ordered.get(2).material);
        assertEquals(64L, ordered.get(2).amount);
        assertSame(steel, ordered.get(3).material);
        assertEquals(12L, ordered.get(3).amount);
    }

    @Test
    void prioritizeAndLimitOutputsIncludesAshWhenSlotsRemain() {
        Material iron = mat("prio_iron_2");
        Material ash = mat("prio_ash_2");
        List<MaterialStack> entries = Arrays.asList(
                new MaterialStack(ash, 500L),
                new MaterialStack(iron, 20L),
                new MaterialStack(iron, 10L));

        List<MaterialStack> ordered = RecyclingRecipeHelper.prioritizeAndLimitOutputs(
                entries, ms -> ms.material, ms -> ms.amount, m -> m == ash, 5);

        assertEquals(3, ordered.size());
        assertSame(iron, ordered.get(0).material);
        assertEquals(20L, ordered.get(0).amount);
        assertSame(iron, ordered.get(1).material);
        assertEquals(10L, ordered.get(1).amount);
        assertSame(ash, ordered.get(2).material);
        assertEquals(500L, ordered.get(2).amount);
    }
}
