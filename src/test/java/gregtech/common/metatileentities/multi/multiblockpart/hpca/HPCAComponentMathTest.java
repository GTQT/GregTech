package gregtech.common.metatileentities.multi.multiblockpart.hpca;

import gregtech.api.GTValues;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HPCAComponentMathTest {

    @Test
    void advancedCoolerCoversAllSuperAndUltimateCombinations() {
        assertFalse(HPCAComponentMath.coolerIsAdvanced(false, false));
        assertTrue(HPCAComponentMath.coolerIsAdvanced(true, false));
        assertTrue(HPCAComponentMath.coolerIsAdvanced(false, true));
        assertTrue(HPCAComponentMath.coolerIsAdvanced(true, true));
        assertEquals(GTValues.LuV, HPCAComponentMath.coolerUpkeepTier(false, false));
        assertEquals(GTValues.ZPM, HPCAComponentMath.coolerUpkeepTier(true, false));
        assertEquals(GTValues.UV, HPCAComponentMath.coolerUpkeepTier(false, true));
        assertEquals(GTValues.UV, HPCAComponentMath.coolerUpkeepTier(true, true));
        assertEquals(8, HPCAComponentMath.coolerAmount(false, false));
        assertEquals(32, HPCAComponentMath.coolerAmount(true, false));
        assertEquals(128, HPCAComponentMath.coolerAmount(false, true));
        assertEquals(128, HPCAComponentMath.coolerAmount(true, true));
        assertEquals(256, HPCAComponentMath.coolerMaxCoolant(false, false));
        assertEquals(1024, HPCAComponentMath.coolerMaxCoolant(true, false));
        assertEquals(4096, HPCAComponentMath.coolerMaxCoolant(false, true));
        assertEquals(4096, HPCAComponentMath.coolerMaxCoolant(true, true));
    }

    @Test
    void basicCoolerCoversPassiveAndActiveStates() {
        assertEquals(-1, HPCAComponentMath.basicCoolerUpkeepTier(false));
        assertEquals(GTValues.IV, HPCAComponentMath.basicCoolerUpkeepTier(true));
        assertEquals(1, HPCAComponentMath.basicCoolerAmount(false));
        assertEquals(2, HPCAComponentMath.basicCoolerAmount(true));
        assertEquals(0, HPCAComponentMath.basicCoolerMaxCoolant(false));
        assertEquals(8, HPCAComponentMath.basicCoolerMaxCoolant(true));
        assertTrue(HPCAComponentMath.basicCoolerAmount(true) > HPCAComponentMath.basicCoolerAmount(false));
        assertTrue(HPCAComponentMath.basicCoolerMaxCoolant(true) > HPCAComponentMath.basicCoolerMaxCoolant(false));
    }

    @Test
    void computationCoversStandardAndAdvancedHealthyStates() {
        assertEquals(GTValues.EV, HPCAComponentMath.computationUpkeepTier(false, false));
        assertEquals(GTValues.IV, HPCAComponentMath.computationUpkeepTier(true, false));
        assertEquals(GTValues.LuV, HPCAComponentMath.computationMaxTier(false, false));
        assertEquals(GTValues.ZPM, HPCAComponentMath.computationMaxTier(true, false));
        assertEquals(GTValues.IV, HPCAComponentMath.computationCwuTier(false, false));
        assertEquals(GTValues.LuV, HPCAComponentMath.computationCwuTier(true, false));
        assertEquals(2, HPCAComponentMath.computationCooling(false, false));
        assertEquals(4, HPCAComponentMath.computationCooling(true, false));
    }

    @Test
    void computationCoversStandardAndAdvancedDamagedStates() {
        assertEquals(GTValues.EV, HPCAComponentMath.computationUpkeepTier(false, true));
        assertEquals(GTValues.IV, HPCAComponentMath.computationUpkeepTier(true, true));
        assertEquals(GTValues.LuV, HPCAComponentMath.computationMaxTier(false, true));
        assertEquals(GTValues.ZPM, HPCAComponentMath.computationMaxTier(true, true));
        assertEquals(-1, HPCAComponentMath.computationCwuTier(false, true));
        assertEquals(-1, HPCAComponentMath.computationCwuTier(true, true));
        assertEquals(2, HPCAComponentMath.computationCooling(false, true));
        assertEquals(4, HPCAComponentMath.computationCooling(true, true));
    }

    @Test
    void advancedComputationCoversSuperAndUltimateStates() {
        assertEquals(GTValues.LuV, HPCAComponentMath.advancedComputationUpkeepTier(false));
        assertEquals(GTValues.UV, HPCAComponentMath.advancedComputationUpkeepTier(true));
        assertEquals(GTValues.LuV, HPCAComponentMath.advancedComputationMaxTier(false));
        assertEquals(GTValues.UHV, HPCAComponentMath.advancedComputationMaxTier(true));
        assertEquals(GTValues.ZPM, HPCAComponentMath.advancedComputationCwuTier(false));
        assertEquals(GTValues.UV, HPCAComponentMath.advancedComputationCwuTier(true));
        assertEquals(16, HPCAComponentMath.advancedComputationCooling(false));
        assertEquals(64, HPCAComponentMath.advancedComputationCooling(true));
    }
}
