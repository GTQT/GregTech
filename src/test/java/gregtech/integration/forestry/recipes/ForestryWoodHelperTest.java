package gregtech.integration.forestry.recipes;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ForestryWoodHelperTest {

    @Test
    void blockAndMetaIndicesMatchRolloverBoundaries() {
        assertEquals(0, ForestryWoodHelper.plankBlockIndex(15));
        assertEquals(15, ForestryWoodHelper.plankMeta(15));
        assertEquals(1, ForestryWoodHelper.plankBlockIndex(16));
        assertEquals(0, ForestryWoodHelper.plankMeta(16));

        assertEquals(0, ForestryWoodHelper.logBlockIndex(3));
        assertEquals(3, ForestryWoodHelper.logMeta(3));
        assertEquals(1, ForestryWoodHelper.logBlockIndex(4));
        assertEquals(0, ForestryWoodHelper.logMeta(4));

        assertEquals(0, ForestryWoodHelper.slabBlockIndex(7));
        assertEquals(7, ForestryWoodHelper.slabMeta(7));
        assertEquals(1, ForestryWoodHelper.slabBlockIndex(8));
        assertEquals(0, ForestryWoodHelper.slabMeta(8));
    }

    @Test
    void negativeOrdinalThrowsAcrossAllIndexHelpers() {
        assertThrows(IllegalArgumentException.class, () -> ForestryWoodHelper.plankBlockIndex(-1));
        assertThrows(IllegalArgumentException.class, () -> ForestryWoodHelper.plankMeta(-1));
        assertThrows(IllegalArgumentException.class, () -> ForestryWoodHelper.logBlockIndex(-1));
        assertThrows(IllegalArgumentException.class, () -> ForestryWoodHelper.logMeta(-1));
        assertThrows(IllegalArgumentException.class, () -> ForestryWoodHelper.slabBlockIndex(-1));
        assertThrows(IllegalArgumentException.class, () -> ForestryWoodHelper.slabMeta(-1));
    }

    @Test
    void woodNameNormalizationUsesRootLocaleAndFormatsRemovalKeys() {
        Locale prev = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            assertEquals("pine", ForestryWoodHelper.normalizeWoodName("PINE"));
        } finally {
            Locale.setDefault(prev);
        }
        assertEquals("planks_pine", ForestryWoodHelper.removalRecipeName("", "planks_", "pine"));
        assertEquals("fireproof_slabs_pine", ForestryWoodHelper.removalRecipeName("fireproof_", "slabs_", "pine"));
    }

    @Property
    void blockIndexAndMetaReconstructExactOrdinal(@ForAll @IntRange(min = 0, max = 512) int ordinal) {
        assertEquals(ordinal, ForestryWoodHelper.plankBlockIndex(ordinal) * 16 +
                ForestryWoodHelper.plankMeta(ordinal));
        assertEquals(ordinal, ForestryWoodHelper.logBlockIndex(ordinal) * 4 +
                ForestryWoodHelper.logMeta(ordinal));
        assertEquals(ordinal, ForestryWoodHelper.slabBlockIndex(ordinal) * 8 +
                ForestryWoodHelper.slabMeta(ordinal));
    }
}
