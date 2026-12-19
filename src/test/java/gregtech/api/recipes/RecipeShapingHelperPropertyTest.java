package gregtech.api.recipes;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.StringLength;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeShapingHelperPropertyTest {

    @Property
    void padAndValidateRowAlwaysProducesLengthThree(@ForAll @StringLength(min = 0, max = 3) String row,
                                                    @ForAll @IntRange(min = 0, max = 10) int rowIndex) {
        String padded = RecipeShapingHelper.padAndValidateRow(row, rowIndex);
        assertEquals(3, padded.length());
        assertTrue(padded.startsWith(row));
        for (int i = row.length(); i < 3; i++) {
            assertEquals(' ', padded.charAt(i));
        }
    }

    @Property
    void padAndValidateRowAlwaysRejectsRowsLongerThanThree(@ForAll @StringLength(min = 4, max = 16) String row,
                                                           @ForAll @IntRange(min = 1, max = 9) int rowIndex) {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> RecipeShapingHelper.padAndValidateRow(row, rowIndex));
        assertTrue(ex.getMessage().endsWith(String.valueOf(rowIndex)));
    }

    @Property
    void countLeadingRowsStaysWithinBoundsAndStopsAtFirstNonString(@ForAll("mixedRecipe") Object[] recipe) {
        int count = RecipeShapingHelper.countLeadingRows(recipe);
        assertTrue(count >= 0 && count <= recipe.length);
        for (int i = 0; i < count; i++) {
            assertTrue(recipe[i] instanceof String);
        }
        if (count < recipe.length) {
            assertTrue(!(recipe[count] instanceof String));
        }
    }

    @Property
    void matchesSmeltingMetaAcceptsExactAndWildcard(@ForAll int candidate, @ForAll int target, @ForAll int wildcard) {
        boolean expected = candidate == wildcard || candidate == target;
        assertEquals(expected, RecipeShapingHelper.matchesSmeltingMeta(candidate, target, wildcard));
    }

    @Property
    void formatTieredRecipeNameUsesRootLocaleLowercase(@ForAll @StringLength(min = 0, max = 12) String base,
                                                       @ForAll @StringLength(min = 0, max = 8) String tier) {
        String formatted = RecipeShapingHelper.formatTieredRecipeName(base, tier);
        assertEquals(base + tier.toLowerCase(Locale.ROOT), formatted);
    }

    @Provide
    Arbitrary<Object[]> mixedRecipe() {
        Arbitrary<Object> elements = Arbitraries.oneOf(
                Arbitraries.strings().ofMinLength(0).ofMaxLength(3).map(s -> (Object) s),
                Arbitraries.chars().ascii().map(c -> (Object) c),
                Arbitraries.integers().between(0, 10).map(i -> (Object) i));
        return elements.array(Object[].class).ofMinSize(0).ofMaxSize(8);
    }
}
