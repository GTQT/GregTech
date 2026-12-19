package gregtech.api.recipes;

import it.unimi.dsi.fastutil.chars.Char2IntOpenHashMap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeShapingHelperTest {

    @Test
    void countLeadingRowsHandlesEmptyAllStringsAndMixedArrays() {
        assertEquals(0, RecipeShapingHelper.countLeadingRows(new Object[0]));
        assertEquals(0, RecipeShapingHelper.countLeadingRows(new Object[] { 'A', "ingotIron" }));
        assertEquals(2, RecipeShapingHelper.countLeadingRows(new Object[] { "AA", "BB" }));
        assertEquals(3, RecipeShapingHelper.countLeadingRows(new Object[] { "AAA", " B ", "C", 'A', 42 }));
    }

    @Test
    void padAndValidateRowPadsShortRowsKeepsLengthThreeAndRejectsOverThree() {
        assertEquals("   ", RecipeShapingHelper.padAndValidateRow("", 1));
        assertEquals("A  ", RecipeShapingHelper.padAndValidateRow("A", 1));
        assertEquals("AB ", RecipeShapingHelper.padAndValidateRow("AB", 2));
        assertEquals("ABC", RecipeShapingHelper.padAndValidateRow("ABC", 3));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> RecipeShapingHelper.padAndValidateRow("ABCD", 2));
        assertEquals("Recipe row cannot be larger than 3. Index: 2", ex.getMessage());
    }

    @Test
    void countRowSymbolsAccumulatesNonToolsAndSkipsToolSymbols() {
        Char2IntOpenHashMap counts = new Char2IntOpenHashMap();
        Object[] recipe = new Object[] { "ABh", "A h", 'A', "plateIron" };
        int rows = RecipeShapingHelper.countLeadingRows(recipe);

        RecipeShapingHelper.countRowSymbols(recipe, rows, c -> c == 'h', counts);

        assertEquals(2, counts.get('A'));
        assertEquals(1, counts.get('B'));
        assertEquals(1, counts.get(' '));
        assertFalse(counts.containsKey('h'));
    }

    @Test
    void validateRecipeArrayRejectsNullAndEmptyAndAcceptsNonEmpty() {
        assertEquals("Recipe cannot be null", RecipeShapingHelper.validateRecipeArray(null));
        assertEquals("Recipe cannot be empty", RecipeShapingHelper.validateRecipeArray(new Object[0]));
        assertNull(RecipeShapingHelper.validateRecipeArray(new Object[] { "A" }));
    }

    @Test
    void matchesSmeltingMetaAndFormatTieredRecipeNameCoverBoundaries() {
        assertTrue(RecipeShapingHelper.matchesSmeltingMeta(5, 5, 32767));
        assertTrue(RecipeShapingHelper.matchesSmeltingMeta(32767, 5, 32767));
        assertFalse(RecipeShapingHelper.matchesSmeltingMeta(4, 5, 32767));

        assertEquals("gregtech:transformer_ev", RecipeShapingHelper.formatTieredRecipeName("gregtech:transformer_", "EV"));
        assertEquals("gregtech:wire_luv", RecipeShapingHelper.formatTieredRecipeName("gregtech:wire_", "LuV"));
        assertEquals("gregtech:item_iv", RecipeShapingHelper.formatTieredRecipeName("gregtech:item_", "IV"));
    }
}
