package gregtech.integration.forestry;

import gregtech.integration.forestry.bees.GTDropType;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForestryAlleleHelperTest {

    @Test
    void alleleUidBuildersFormatAllModPrefixesAccurately() {
        assertEquals("extrabees.effect.acid", ForestryAlleleHelper.effectAlleleUid("ExtraBees", "acid"));
        assertEquals("magicbees.effectCrumbling", ForestryAlleleHelper.effectAlleleUid("MagicBees", "Crumbling"));
        assertEquals("gregtech.effect.rad", ForestryAlleleHelper.effectAlleleUid("GregTech", "rad"));
        assertEquals("forestry.effectNone", ForestryAlleleHelper.effectAlleleUid("Forestry", "None"));
        assertEquals("forestry.effectNone", ForestryAlleleHelper.effectAlleleUid(null, "None"));

        assertEquals("extrabees.flower.water", ForestryAlleleHelper.flowersAlleleUid("ExtraBees", "water"));
        assertEquals("magicbees.flowerBooks", ForestryAlleleHelper.flowersAlleleUid("MagicBees", "Books"));
        assertEquals("gregtech.flower.ore", ForestryAlleleHelper.flowersAlleleUid("GregTech", "ore"));
        assertEquals("forestry.flowersVanilla", ForestryAlleleHelper.flowersAlleleUid("Forestry", "Vanilla"));

        assertEquals("extrabees.species.rock", ForestryAlleleHelper.speciesAlleleUid("ExtraBees", "rock"));
        assertEquals("magicbees.speciesBatty", ForestryAlleleHelper.speciesAlleleUid("MagicBees", "Batty"));
        assertEquals("gregtech.species.iron", ForestryAlleleHelper.speciesAlleleUid("GregTech", "iron"));
        assertEquals("forestry.speciesForest", ForestryAlleleHelper.speciesAlleleUid("Forestry", "Forest"));
    }

    @Test
    void alleleChanceValidationRejectsZeroNegativeOverOneNanAndInfinity() {
        assertTrue(ForestryAlleleHelper.isValidAlleleChance(0.01f));
        assertTrue(ForestryAlleleHelper.isValidAlleleChance(1.0f));
        assertFalse(ForestryAlleleHelper.isValidAlleleChance(0.0f));
        assertFalse(ForestryAlleleHelper.isValidAlleleChance(-0.2f));
        assertFalse(ForestryAlleleHelper.isValidAlleleChance(1.01f));
        assertFalse(ForestryAlleleHelper.isValidAlleleChance(Float.NaN));
        assertFalse(ForestryAlleleHelper.isValidAlleleChance(Float.POSITIVE_INFINITY));

        assertEquals(0.35f, ForestryAlleleHelper.sanitizeAlleleChance(0.35f), 1e-6f);
        assertEquals(0.1f, ForestryAlleleHelper.sanitizeAlleleChance(Float.NaN), 1e-6f);
        assertEquals(0.1f, ForestryAlleleHelper.sanitizeAlleleChance(0.0f), 1e-6f);
    }

    @Test
    void speciesKeysAndCombDropTintColorsResolveProperly() {
        assertEquals("gregtech.bee.speciesRedstone", ForestryAlleleHelper.speciesUid("REDSTONE"));
        assertEquals("for.bees.species.redstone", ForestryAlleleHelper.speciesLangKey("REDSTONE"));
        assertEquals("for.bees.description.redstone", ForestryAlleleHelper.speciesDescriptionKey("REDSTONE"));

        int[] combPalette = { 0x525252, 0x666666 };
        assertEquals(0x525252, ForestryAlleleHelper.combColor(combPalette, 0));
        assertEquals(0x525252, ForestryAlleleHelper.combColor(combPalette, -1));
        assertEquals(0x666666, ForestryAlleleHelper.combColor(combPalette, 1));
        assertEquals(0x666666, ForestryAlleleHelper.combColor(combPalette, 2));

        assertEquals(GTDropType.OIL.color[0], ForestryAlleleHelper.dropColor(GTDropType.OIL.color, 0));
        assertEquals(GTDropType.OIL.color[1], ForestryAlleleHelper.dropColor(GTDropType.OIL.color, 1));
        assertEquals(GTDropType.OIL.color[1], ForestryAlleleHelper.dropColor(GTDropType.OIL.color, -1));

        assertEquals(0, ForestryAlleleHelper.resolveMetaIndex(-1, 5));
        assertEquals(4, ForestryAlleleHelper.resolveMetaIndex(4, 5));
        assertEquals(0, ForestryAlleleHelper.resolveMetaIndex(5, 5));
        assertThrows(IllegalArgumentException.class, () -> ForestryAlleleHelper.resolveMetaIndex(0, 0));
    }

    @Test
    void applyFrameWearDamagesClampsNegativeWearAndBreaksAtMax() {
        assertEquals(15, ForestryAlleleHelper.applyFrameWear(10, 100, 5));
        assertEquals(10, ForestryAlleleHelper.applyFrameWear(10, 100, -5));
        assertEquals(-1, ForestryAlleleHelper.applyFrameWear(95, 100, 5));
        assertEquals(-1, ForestryAlleleHelper.applyFrameWear(95, 100, 20));
        assertEquals(99, ForestryAlleleHelper.applyFrameWear(98, 100, 1));
    }
}
