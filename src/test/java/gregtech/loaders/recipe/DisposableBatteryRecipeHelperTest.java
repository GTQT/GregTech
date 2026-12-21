package gregtech.loaders.recipe;

import gregtech.api.GTValues;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DisposableBatteryRecipeHelperTest {

    @Test
    void tierForMappingNameMapsAllEightBatteryChemistriesAndRejectsUnknown() {
        assertEquals(GTValues.LV, DisposableBatteryRecipeHelper.tierForMappingName("ZINC_MANGANESE"));
        assertEquals(GTValues.MV, DisposableBatteryRecipeHelper.tierForMappingName("LITHIUM_MANGANESE"));
        assertEquals(GTValues.HV, DisposableBatteryRecipeHelper.tierForMappingName("NICKEL_CADMIUM"));
        assertEquals(GTValues.EV, DisposableBatteryRecipeHelper.tierForMappingName("LEAD_ACID"));
        assertEquals(GTValues.IV, DisposableBatteryRecipeHelper.tierForMappingName("VANADIUM_FLOW"));
        assertEquals(GTValues.LuV, DisposableBatteryRecipeHelper.tierForMappingName("LFP"));
        assertEquals(GTValues.ZPM, DisposableBatteryRecipeHelper.tierForMappingName("LCO"));
        assertEquals(GTValues.UV, DisposableBatteryRecipeHelper.tierForMappingName("NMC"));
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.tierForMappingName(null));
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.tierForMappingName("UNKNOWN"));
    }

    @Test
    void chargeAndDischargeEuApplyLossRatioAndRejectInvalidInputs() {
        assertEquals(1000L, DisposableBatteryRecipeHelper.computeChargeEuCost(1000L, 0.0D));
        assertEquals(1111L, DisposableBatteryRecipeHelper.computeChargeEuCost(1000L, 0.10D));
        assertEquals(Long.MAX_VALUE, DisposableBatteryRecipeHelper.computeChargeEuCost(Long.MAX_VALUE, 0.5D));

        assertEquals(1000L, DisposableBatteryRecipeHelper.computeDischargeEuOutput(1000L, 0.0D));
        assertEquals(900L, DisposableBatteryRecipeHelper.computeDischargeEuOutput(1000L, 0.10D));

        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.computeChargeEuCost(0L, 0.1D));
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.computeChargeEuCost(-5L, 0.1D));
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.computeChargeEuCost(100L, -0.01D));
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.computeChargeEuCost(100L, 1.0D));
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.computeChargeEuCost(100L, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.computeDischargeEuOutput(0L, 0.1D));
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.computeDischargeEuOutput(100L, Double.POSITIVE_INFINITY));
    }

    @Test
    void computeDurationValidatesEutAndClampsSmallOrHugeTicks() {
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.computeDuration(1000L, 0L));
        assertThrows(IllegalArgumentException.class, () -> DisposableBatteryRecipeHelper.computeDuration(1000L, -30L));
        assertEquals(1, DisposableBatteryRecipeHelper.computeDuration(0L, 30L));
        assertEquals(1, DisposableBatteryRecipeHelper.computeDuration(-10L, 30L));
        assertEquals(1, DisposableBatteryRecipeHelper.computeDuration(10L, 30L));
        assertEquals(50, DisposableBatteryRecipeHelper.computeDuration(1500L, 30L));
        assertEquals(Integer.MAX_VALUE, DisposableBatteryRecipeHelper.computeDuration(Long.MAX_VALUE, 1L));
        assertEquals(Integer.MAX_VALUE - 1, DisposableBatteryRecipeHelper.computeDuration(Integer.MAX_VALUE - 1L, 1L));
    }
}
