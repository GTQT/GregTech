package gregtech.integration.extratrees.recipes;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExtraTreesWoodHelperTest {

    @Test
    void blockAndMetaIndicesMatchRolloverBoundaries() {
        assertEquals(0, ExtraTreesWoodHelper.plankBlockIndex(0));
        assertEquals(0, ExtraTreesWoodHelper.plankMeta(0));
        assertEquals(0, ExtraTreesWoodHelper.plankBlockIndex(15));
        assertEquals(15, ExtraTreesWoodHelper.plankMeta(15));
        assertEquals(1, ExtraTreesWoodHelper.plankBlockIndex(16));
        assertEquals(0, ExtraTreesWoodHelper.plankMeta(16));

        assertEquals(0, ExtraTreesWoodHelper.logBlockIndex(3));
        assertEquals(3, ExtraTreesWoodHelper.logMeta(3));
        assertEquals(1, ExtraTreesWoodHelper.logBlockIndex(4));
        assertEquals(0, ExtraTreesWoodHelper.logMeta(4));

        assertEquals(0, ExtraTreesWoodHelper.slabBlockIndex(7));
        assertEquals(7, ExtraTreesWoodHelper.slabMeta(7));
        assertEquals(1, ExtraTreesWoodHelper.slabBlockIndex(8));
        assertEquals(0, ExtraTreesWoodHelper.slabMeta(8));
    }

    @Test
    void negativeOrdinalThrowsAcrossAllIndexHelpers() {
        assertThrows(IllegalArgumentException.class, () -> ExtraTreesWoodHelper.plankBlockIndex(-1));
        assertThrows(IllegalArgumentException.class, () -> ExtraTreesWoodHelper.plankMeta(-1));
        assertThrows(IllegalArgumentException.class, () -> ExtraTreesWoodHelper.logBlockIndex(-1));
        assertThrows(IllegalArgumentException.class, () -> ExtraTreesWoodHelper.logMeta(-1));
        assertThrows(IllegalArgumentException.class, () -> ExtraTreesWoodHelper.slabBlockIndex(-1));
        assertThrows(IllegalArgumentException.class, () -> ExtraTreesWoodHelper.slabMeta(-1));
    }

    @Test
    void woodNameNormalizationUsesRootLocaleAndFormatsRecipeKeys() {
        Locale prev = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            assertEquals("iroko", ExtraTreesWoodHelper.normalizeWoodName("IROKO"));
        } finally {
            Locale.setDefault(prev);
        }
        assertEquals("iroko_planks", ExtraTreesWoodHelper.normalRecipeName("iroko", "_planks"));
        assertEquals("iroko_fireproof_planks", ExtraTreesWoodHelper.fireproofRecipeName("iroko", "_planks"));
    }

    @Property
    void blockIndexAndMetaReconstructExactOrdinal(@ForAll @IntRange(min = 0, max = 512) int ordinal) {
        assertEquals(ordinal, ExtraTreesWoodHelper.plankBlockIndex(ordinal) * 16 +
                ExtraTreesWoodHelper.plankMeta(ordinal));
        assertEquals(ordinal, ExtraTreesWoodHelper.logBlockIndex(ordinal) * 4 +
                ExtraTreesWoodHelper.logMeta(ordinal));
        assertEquals(ordinal, ExtraTreesWoodHelper.slabBlockIndex(ordinal) * 8 +
                ExtraTreesWoodHelper.slabMeta(ordinal));
    }
}
