package gregtech.api.recipes.chance;

import gregtech.api.GTValues;
import gregtech.api.recipes.chance.boost.BoostableChanceEntry;
import gregtech.api.recipes.chance.boost.ChanceBoostFunction;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.jetbrains.annotations.NotNull;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChanceBoostPropertyTest {

    private static BoostableChanceEntry<String> entry(int chance, int boost) {
        return new BoostableChanceEntry<String>() {
            @Override
            public int getChanceBoost() {
                return boost;
            }

            @Override
            public @NotNull String getIngredient() {
                return "x";
            }

            @Override
            public int getChance() {
                return chance;
            }

            @Override
            public @NotNull BoostableChanceEntry<String> copy() {
                return entry(chance, boost);
            }
        };
    }

    @Property
    void noneNeverChangesChance(
            @ForAll @IntRange(min = 0, max = 10_000) int chance,
            @ForAll @IntRange(min = 0, max = 2_000) int boost,
            @ForAll @IntRange(min = 0, max = 14) int recipeTier,
            @ForAll @IntRange(min = 0, max = 14) int machineTier) {
        BoostableChanceEntry<String> e = entry(chance, boost);
        assertEquals(chance, ChanceBoostFunction.NONE.getBoostedChance(e, recipeTier, machineTier));
    }

    @Property
    void overclockDoesNotBoostWhenMachineTierAtMostRecipeTier(
            @ForAll @IntRange(min = 0, max = 10_000) int chance,
            @ForAll @IntRange(min = 0, max = 2_000) int boost,
            @ForAll @IntRange(min = 0, max = 14) int recipeTier,
            @ForAll @IntRange(min = 0, max = 14) int drop) {
        int machineTier = recipeTier - drop;
        BoostableChanceEntry<String> e = entry(chance, boost);
        assertEquals(chance, ChanceBoostFunction.OVERCLOCK.getBoostedChance(e, recipeTier, machineTier));
    }

    @Property
    void overclockMatchesExactFormulaAndIsMonotonicInMachineTier(
            @ForAll @IntRange(min = 0, max = 10_000) int chance,
            @ForAll @IntRange(min = 0, max = 2_000) int boost,
            @ForAll @IntRange(min = 0, max = 10) int recipeTier,
            @ForAll @IntRange(min = 1, max = 4) int diff) {
        BoostableChanceEntry<String> e = entry(chance, boost);
        int machineLow = recipeTier + diff - 1;
        int machineHigh = recipeTier + diff;
        int low = ChanceBoostFunction.OVERCLOCK.getBoostedChance(e, recipeTier, machineLow);
        int high = ChanceBoostFunction.OVERCLOCK.getBoostedChance(e, recipeTier, machineHigh);

        int expectedDiff = recipeTier == GTValues.ULV ? diff - 1 : diff;
        assertEquals(chance + boost * expectedDiff, high);
        assertTrue(high >= low);
    }

    @Property
    void lvDoesNotBoostOverUlv(
            @ForAll @IntRange(min = 0, max = 10_000) int chance,
            @ForAll @IntRange(min = 1, max = 2_000) int boost) {
        BoostableChanceEntry<String> e = entry(chance, boost);
        assertEquals(chance, ChanceBoostFunction.OVERCLOCK.getBoostedChance(e, GTValues.ULV, GTValues.LV));
        assertEquals(chance + boost, ChanceBoostFunction.OVERCLOCK.getBoostedChance(e, GTValues.ULV, GTValues.MV));
    }
}
