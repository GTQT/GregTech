package gregtech.integration.tconstruct;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TiCFormulaHelperTest {

    @Test
    void castingCooldownHandlesCryogenicStandardAndOverflowSafeTemperatures() {
        assertEquals(120, TiCFormulaHelper.calcCastingCooldown(4, 576));
        assertEquals(120, TiCFormulaHelper.calcCastingCooldown(300, 144));
        assertEquals(240, TiCFormulaHelper.calcCastingCooldown(1300, 144));
        assertEquals(Integer.MAX_VALUE, TiCFormulaHelper.calcCastingCooldown(Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> TiCFormulaHelper.calcCastingCooldown(500, -1));
    }

    @Test
    void meltingTempAndMachineTierMatchAllFourBlastTempBands() {
        assertEquals(300, TiCFormulaHelper.meltingTemperatureFromBlastTemp(0));
        assertEquals(300, TiCFormulaHelper.meltingTemperatureFromBlastTemp(999));
        assertEquals(600, TiCFormulaHelper.meltingTemperatureFromBlastTemp(1000));
        assertEquals(600, TiCFormulaHelper.meltingTemperatureFromBlastTemp(2499));
        assertEquals(900, TiCFormulaHelper.meltingTemperatureFromBlastTemp(2500));
        assertEquals(900, TiCFormulaHelper.meltingTemperatureFromBlastTemp(4999));
        assertEquals(1200, TiCFormulaHelper.meltingTemperatureFromBlastTemp(5000));

        assertEquals(0, TiCFormulaHelper.machineTierFromBlastTemp(999));
        assertEquals(1, TiCFormulaHelper.machineTierFromBlastTemp(1000));
        assertEquals(2, TiCFormulaHelper.machineTierFromBlastTemp(2500));
        assertEquals(3, TiCFormulaHelper.machineTierFromBlastTemp(5000));
    }

    @Test
    void offhandSpeedCastTagHarvestColorIndexAndElasticTiersMatchThresholds() {
        assertEquals(6.0f, TiCFormulaHelper.compensateOffhandBreakSpeed(6.0f, true), 1e-5f);
        assertEquals(20.0f, TiCFormulaHelper.compensateOffhandBreakSpeed(6.0f, false), 1e-5f);
        assertEquals("tconstruct:pick_head", TiCFormulaHelper.castPartTypeTag("pick_head"));

        assertEquals(0, TiCFormulaHelper.extraHarvestLevelColorIndex(3, 3));
        assertEquals(0, TiCFormulaHelper.extraHarvestLevelColorIndex(5, 3));
        assertEquals(1, TiCFormulaHelper.extraHarvestLevelColorIndex(6, 3));
        assertEquals(2, TiCFormulaHelper.extraHarvestLevelColorIndex(12, 3));
        assertThrows(IllegalArgumentException.class, () -> TiCFormulaHelper.extraHarvestLevelColorIndex(5, 0));

        assertEquals(0, TiCFormulaHelper.elasticBowstringTraitTier(1.04f));
        assertEquals(1, TiCFormulaHelper.elasticBowstringTraitTier(1.05f));
        assertEquals(1, TiCFormulaHelper.elasticBowstringTraitTier(1.09f));
        assertEquals(2, TiCFormulaHelper.elasticBowstringTraitTier(1.1f));
        assertFalse(TiCFormulaHelper.shouldAddElasticFletchingHeavy(1.04f));
        assertTrue(TiCFormulaHelper.shouldAddElasticFletchingHeavy(1.05f));
    }

    @Property
    void castingCooldownIsAlwaysAtLeastBaseTimeForNonNegativeAmounts(
                                                                     @ForAll @IntRange(min = 0, max = 20000) int temp,
                                                                     @ForAll @IntRange(min = 0, max = 10000) int amt) {
        assertTrue(TiCFormulaHelper.calcCastingCooldown(temp, amt) >= 120);
    }
}
