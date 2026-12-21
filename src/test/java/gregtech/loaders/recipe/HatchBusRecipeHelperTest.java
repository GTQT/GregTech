package gregtech.loaders.recipe;

import gregtech.api.GTValues;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HatchBusRecipeHelperTest {

    @Test
    void getFluidAmountMapsEveryOffsetTierAndCapsAtSevenTwenty() {
        int[] expected = { 4, 9, 18, 36, 72, 144, 288, 432, 576, 720, 720 };
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], HatchBusRecipeHelper.getFluidAmount(i));
        }
        assertThrows(IllegalArgumentException.class, () -> HatchBusRecipeHelper.getFluidAmount(-1));
    }

    @Test
    void gluePolyethylenePtfeAndPbiAmountsRespectTierThresholds() {
        assertEquals(250, HatchBusRecipeHelper.getGlueAmount(GTValues.ULV));
        assertEquals(500, HatchBusRecipeHelper.getGlueAmount(GTValues.LV));
        assertEquals(-1, HatchBusRecipeHelper.getGlueAmount(GTValues.MV));

        assertEquals(72, HatchBusRecipeHelper.getPolyethyleneAmount(GTValues.ULV));
        assertEquals(432, HatchBusRecipeHelper.getPolyethyleneAmount(GTValues.HV));
        assertEquals(-1, HatchBusRecipeHelper.getPolyethyleneAmount(GTValues.EV));

        assertEquals(36, HatchBusRecipeHelper.getPtfeAmount(GTValues.ULV));
        assertEquals(720, HatchBusRecipeHelper.getPtfeAmount(GTValues.LuV));
        assertEquals(-1, HatchBusRecipeHelper.getPtfeAmount(GTValues.ZPM));

        assertEquals(4, HatchBusRecipeHelper.getPbiAmount(GTValues.ULV));
        assertEquals(576, HatchBusRecipeHelper.getPbiAmount(GTValues.UV));
        assertEquals(720, HatchBusRecipeHelper.getPbiAmount(GTValues.UHV));
    }

    @Test
    void pbiVoltageTierCapsAtUvAndAllHelpersRejectNegativeTier() {
        assertEquals(GTValues.ULV, HatchBusRecipeHelper.getPbiVoltageTier(GTValues.ULV));
        assertEquals(GTValues.UV, HatchBusRecipeHelper.getPbiVoltageTier(GTValues.UV));
        assertEquals(GTValues.UV, HatchBusRecipeHelper.getPbiVoltageTier(GTValues.UHV));
        assertEquals(GTValues.UV, HatchBusRecipeHelper.getPbiVoltageTier(GTValues.MAX));

        assertThrows(IllegalArgumentException.class, () -> HatchBusRecipeHelper.getGlueAmount(-1));
        assertThrows(IllegalArgumentException.class, () -> HatchBusRecipeHelper.getPolyethyleneAmount(-1));
        assertThrows(IllegalArgumentException.class, () -> HatchBusRecipeHelper.getPtfeAmount(-1));
        assertThrows(IllegalArgumentException.class, () -> HatchBusRecipeHelper.getPbiAmount(-1));
        assertThrows(IllegalArgumentException.class, () -> HatchBusRecipeHelper.getPbiVoltageTier(-1));
    }
}
