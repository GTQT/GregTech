package gregtech.api.recipes.alloyblast;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AlloyBlastRecipeHelperTest {

    @Test
    void computeBaseDurationAndEUtRespectOverridesAndFloor() {
        assertEquals(1, AlloyBlastRecipeHelper.computeBaseDuration(-1, 0L, 1000));
        assertEquals(1, AlloyBlastRecipeHelper.computeBaseDuration(-1, 1L, 50));
        assertEquals(200, AlloyBlastRecipeHelper.computeBaseDuration(-1, 10L, 2000));
        assertEquals(0, AlloyBlastRecipeHelper.computeBaseDuration(0, 10L, 2000));
        assertEquals(77, AlloyBlastRecipeHelper.computeBaseDuration(77, 10L, 2000));

        assertEquals(120, AlloyBlastRecipeHelper.computeBaseEUt(-1, 120));
        assertEquals(0, AlloyBlastRecipeHelper.computeBaseEUt(0, 120));
        assertEquals(480, AlloyBlastRecipeHelper.computeBaseEUt(480, 120));
    }

    @Test
    void computeTotalGasAndVacuumDurationsAndEUtMatchFormulas() {
        assertEquals(150, AlloyBlastRecipeHelper.computeTotalDuration(100, 2));
        assertEquals(112, AlloyBlastRecipeHelper.computeGasDuration(150, 0));
        assertEquals(100, AlloyBlastRecipeHelper.computeGasDuration(150, 1));
        assertEquals(1, AlloyBlastRecipeHelper.computeGasDuration(1, 10));

        assertEquals(90, AlloyBlastRecipeHelper.computeVacuumDuration(-1, 30L));
        assertEquals(42, AlloyBlastRecipeHelper.computeVacuumDuration(42, 30L));
        assertEquals(120, AlloyBlastRecipeHelper.computeVacuumEUt(-1, 120));
        assertEquals(500, AlloyBlastRecipeHelper.computeVacuumEUt(500, 120));
        assertEquals(72, AlloyBlastRecipeHelper.computeFluidFreezerDuration(90));
    }

    @Test
    void selectFreezerCoolantChoosesHeliumAt5000BeforeNitrogenAt2000() {
        assertEquals(AlloyBlastRecipeHelper.COOLANT_NONE, AlloyBlastRecipeHelper.selectFreezerCoolant(0));
        assertEquals(AlloyBlastRecipeHelper.COOLANT_NONE, AlloyBlastRecipeHelper.selectFreezerCoolant(1999));
        assertEquals(AlloyBlastRecipeHelper.COOLANT_NITROGEN, AlloyBlastRecipeHelper.selectFreezerCoolant(2000));
        assertEquals(AlloyBlastRecipeHelper.COOLANT_NITROGEN, AlloyBlastRecipeHelper.selectFreezerCoolant(4999));
        assertEquals(AlloyBlastRecipeHelper.COOLANT_HELIUM, AlloyBlastRecipeHelper.selectFreezerCoolant(5000));
        assertEquals(AlloyBlastRecipeHelper.COOLANT_HELIUM, AlloyBlastRecipeHelper.selectFreezerCoolant(9001));
    }
}
