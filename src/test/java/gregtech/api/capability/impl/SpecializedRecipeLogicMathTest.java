package gregtech.api.capability.impl;

import org.junit.jupiter.api.Test;

import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.addTankCapacity;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.canApplyHeatDelta;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.clampHeatBonusTier;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.clampRecipeHeat;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.computeFluidDrillYield;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.computeFuelFluidRate;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.safeFacingIndex;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.safeParallelDivide;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.saturatedBurnEnergy;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.saturatedProgressAdd;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.saturatedSteamCost;
import static gregtech.api.capability.impl.SpecializedRecipeLogicMath.shouldTickCleanroom;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpecializedRecipeLogicMathTest {

    @Test
    void addTankCapacityHandlesNegativesZerosAndSaturation() {
        assertEquals(0, addTankCapacity(0, 0));
        assertEquals(0, addTankCapacity(-10, -5));
        assertEquals(64000, addTankCapacity(64000, -5));
        assertEquals(128000, addTankCapacity(64000, 64000));
        assertEquals(Integer.MAX_VALUE, addTankCapacity(Integer.MAX_VALUE, 1));
        assertEquals(Integer.MAX_VALUE, addTankCapacity(1_500_000_000, 1_500_000_000));
        assertEquals(Integer.MAX_VALUE, addTankCapacity(Integer.MAX_VALUE, 0));
        assertEquals(100, addTankCapacity(0, 100));
    }

    @Test
    void saturatedBurnEnergyAndProgressAddRejectInvalidAndSaturate() {
        assertEquals(0L, saturatedBurnEnergy(0, 100));
        assertEquals(0L, saturatedBurnEnergy(100, -5));
        assertEquals(0L, saturatedBurnEnergy(-10, 10));
        long expectedBurn = (long) Integer.MAX_VALUE * (long) Integer.MAX_VALUE;
        assertEquals(expectedBurn, saturatedBurnEnergy(Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertEquals(3_200_000_000L, saturatedBurnEnergy(2_000_000, 1600));
        assertEquals(0, saturatedProgressAdd(5, -10));
        assertEquals(0, saturatedProgressAdd(Integer.MIN_VALUE, 10));
        assertEquals(Integer.MAX_VALUE, saturatedProgressAdd(Integer.MAX_VALUE, 1));
        assertEquals(Integer.MAX_VALUE, saturatedProgressAdd(2_000_000_000, 2_000_000_000));
        assertEquals(15, saturatedProgressAdd(10, 5));
    }

    @Test
    void shouldTickCleanroomAndClampHeatHelpersHandleBoundaries() {
        assertFalse(shouldTickCleanroom(0L, 0));
        assertFalse(shouldTickCleanroom(0L, -10));
        assertTrue(shouldTickCleanroom(0L, 100));
        assertTrue(shouldTickCleanroom(200L, 100));
        assertFalse(shouldTickCleanroom(150L, 100));
        assertEquals(0, clampHeatBonusTier(Integer.MIN_VALUE, 14));
        assertEquals(0, clampHeatBonusTier(472, 14));
        assertEquals(0, clampHeatBonusTier(473, 14));
        assertEquals(0, clampHeatBonusTier(672, 14));
        assertEquals(1, clampHeatBonusTier(673, 14));
        assertEquals(14, clampHeatBonusTier(3472, 14));
        assertEquals(14, clampHeatBonusTier(3473, 14));
        assertEquals(0, clampHeatBonusTier(1000, 0));
    }

    @Test
    void clampRecipeHeatAndCanApplyHeatDeltaProtectOverflow() {
        assertEquals(7, clampRecipeHeat(Long.MIN_VALUE));
        assertEquals(7, clampRecipeHeat(0L));
        assertEquals(7, clampRecipeHeat(7L));
        assertEquals(128, clampRecipeHeat(128L));
        assertEquals(Integer.MAX_VALUE, clampRecipeHeat(2_147_483_648L));
        assertEquals(Integer.MAX_VALUE, clampRecipeHeat(Long.MAX_VALUE));
        assertTrue(canApplyHeatDelta(100L, 500L, -100L));
        assertFalse(canApplyHeatDelta(99L, 500L, -100L));
        assertTrue(canApplyHeatDelta(100L, 500L, 400L));
        assertFalse(canApplyHeatDelta(100L, 500L, 401L));
        assertFalse(canApplyHeatDelta(Long.MAX_VALUE, Long.MAX_VALUE, Long.MIN_VALUE));
        assertFalse(canApplyHeatDelta(-1L, 500L, 10L));
        assertFalse(canApplyHeatDelta(600L, 500L, 0L));
        assertFalse(canApplyHeatDelta(0L, -1L, 0L));
    }

    @Test
    void fluidDrillYieldAndFuelFluidRateAvoidOverflowAndDivZero() {
        assertEquals(0, computeFluidDrillYield(100, 50, 0));
        assertEquals(0, computeFluidDrillYield(0, 50, 100));
        assertEquals(0, computeFluidDrillYield(100, -1, 100));
        assertEquals(30000, computeFluidDrillYield(30000, 100_000, 100_000));
        assertEquals(Integer.MAX_VALUE, computeFluidDrillYield(Integer.MAX_VALUE, 100_000, 1));
        assertEquals(150, computeFluidDrillYield(300, 50_000, 100_000));
        assertEquals(0, computeFuelFluidRate(10, 4, 0L, 100));
        assertEquals(0, computeFuelFluidRate(0, 4, 32L, 100));
        assertEquals(0, computeFuelFluidRate(10, 0, 32L, 100));
        assertEquals(0, computeFuelFluidRate(10, 4, 32L, 0));
        assertEquals(32, computeFuelFluidRate(10, 4, 32L, 125));
        assertEquals(Integer.MAX_VALUE, computeFuelFluidRate(Integer.MAX_VALUE, 10, 32L, 100));
    }

    @Test
    void safeFacingIndexParallelDivideAndSteamCostHandleEdges() {
        assertEquals(0, safeFacingIndex(0));
        assertEquals(5, safeFacingIndex(5));
        assertEquals(3, safeFacingIndex(-1));
        assertEquals(3, safeFacingIndex(6));
        assertEquals(3, safeFacingIndex(Integer.MIN_VALUE));
        assertEquals(0, safeParallelDivide(0, 4));
        assertEquals(0, safeParallelDivide(-10, 4));
        assertEquals(100, safeParallelDivide(100, 0));
        assertEquals(100, safeParallelDivide(100, -3));
        assertEquals(25, safeParallelDivide(100, 4));
        assertEquals(0L, saturatedSteamCost(-16L, 20, 0.5D));
        assertEquals(0L, saturatedSteamCost(16L, 0, 0.5D));
        assertEquals(Long.MAX_VALUE, saturatedSteamCost(16L, 20, 0.0D));
        assertEquals(Long.MAX_VALUE, saturatedSteamCost(16L, 20, Double.NaN));
        assertEquals(1280L, saturatedSteamCost(32L, 20, 0.5D));
        assertEquals(Long.MAX_VALUE, saturatedSteamCost(Long.MAX_VALUE, 10, 0.5D));
    }
}
