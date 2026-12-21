package gregtech.loaders.recipe.handlers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolRecipeHelperTest {

    @Test
    void voltageThresholdAndBuzzsawDurationEnforceBoundaries() {
        assertEquals(7L, ToolRecipeHelper.getVoltageMultiplier(2800, 7L, 30L));
        assertEquals(30L, ToolRecipeHelper.getVoltageMultiplier(2801, 7L, 30L));

        assertEquals(1, ToolRecipeHelper.computeBuzzsawLatheDuration(0L));
        assertEquals(1, ToolRecipeHelper.computeBuzzsawLatheDuration(-8L));
        assertEquals(224, ToolRecipeHelper.computeBuzzsawLatheDuration(56L));
        assertEquals((Integer.MAX_VALUE / 4) * 4, ToolRecipeHelper.computeBuzzsawLatheDuration(Integer.MAX_VALUE / 4L));
        assertEquals(Integer.MAX_VALUE, ToolRecipeHelper.computeBuzzsawLatheDuration(Integer.MAX_VALUE / 4L + 1L));
    }

    @Test
    void toolGenerationPredicatesVerifyEveryMaterialFlagCombination() {
        assertTrue(ToolRecipeHelper.shouldGeneratePocketMultitool(true, true, true, true));
        assertFalse(ToolRecipeHelper.shouldGeneratePocketMultitool(false, true, true, true));
        assertFalse(ToolRecipeHelper.shouldGeneratePocketMultitool(true, false, true, true));
        assertFalse(ToolRecipeHelper.shouldGeneratePocketMultitool(true, true, false, true));
        assertFalse(ToolRecipeHelper.shouldGeneratePocketMultitool(true, true, true, false));

        assertTrue(ToolRecipeHelper.shouldGenerateBoltScrewRodTools(true, true, true));
        assertFalse(ToolRecipeHelper.shouldGenerateBoltScrewRodTools(false, true, true));
        assertFalse(ToolRecipeHelper.shouldGenerateBoltScrewRodTools(true, false, true));
        assertFalse(ToolRecipeHelper.shouldGenerateBoltScrewRodTools(true, true, false));

        assertTrue(ToolRecipeHelper.shouldGenerateToolbelt(true, true, true));
        assertFalse(ToolRecipeHelper.shouldGenerateToolbelt(false, true, true));
        assertFalse(ToolRecipeHelper.shouldGenerateToolbelt(true, false, true));
        assertFalse(ToolRecipeHelper.shouldGenerateToolbelt(true, true, false));
    }

    @Test
    void secondaryPredicatesPowerUnitChecksAndNamingWork() {
        assertTrue(ToolRecipeHelper.shouldGeneratePincers(true, true));
        assertFalse(ToolRecipeHelper.shouldGeneratePincers(false, true));
        assertFalse(ToolRecipeHelper.shouldGeneratePincers(true, false));

        assertTrue(ToolRecipeHelper.shouldGenerateUniversalSpade(true, true));
        assertFalse(ToolRecipeHelper.shouldGenerateUniversalSpade(false, true));
        assertFalse(ToolRecipeHelper.shouldGenerateUniversalSpade(true, false));

        assertTrue(ToolRecipeHelper.shouldGenerateFlintAndSteel(true, true, false));
        assertFalse(ToolRecipeHelper.shouldGenerateFlintAndSteel(false, true, false));
        assertFalse(ToolRecipeHelper.shouldGenerateFlintAndSteel(true, false, false));
        assertFalse(ToolRecipeHelper.shouldGenerateFlintAndSteel(true, true, true));

        assertTrue(ToolRecipeHelper.hasValidPowerUnitData(true, true, true, true));
        assertFalse(ToolRecipeHelper.hasValidPowerUnitData(false, true, true, true));
        assertFalse(ToolRecipeHelper.hasValidPowerUnitData(true, false, true, true));
        assertFalse(ToolRecipeHelper.hasValidPowerUnitData(true, true, false, true));
        assertFalse(ToolRecipeHelper.hasValidPowerUnitData(true, true, true, false));

        assertEquals("drill_lv_steel", ToolRecipeHelper.formatToolRecipeName("drill_lv", "steel"));
        assertEquals("power_unit_lv_battery_lv", ToolRecipeHelper.formatPowerUnitRecipeName("power_unit_lv", "battery_lv"));
    }
}
