package gregtech.api.capability.impl;

import gregtech.api.recipes.SteamEnergy;

import org.junit.jupiter.api.Test;

import static gregtech.api.capability.impl.RecipeLogicMath.durationForEnergyCost;
import static gregtech.api.capability.impl.RecipeLogicMath.steamHeatingCost;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SteamHeatingMathTest {

    @Test
    void roundsFractionalEnergyOnceAcrossTheBatchAndNeverShortensSlowerRecipes() {
        assertEquals(1L, steamHeatingCost(SteamEnergy.EXHAUST, 3, 1));
        assertEquals(3L, steamHeatingCost(SteamEnergy.EXHAUST, 1, 10));
        assertEquals(4L, steamHeatingCost(SteamEnergy.EXHAUST, 1, 11));
        assertEquals(2L, steamHeatingCost(SteamEnergy.STEAM, 1, 1));
        assertEquals(3L, steamHeatingCost(SteamEnergy.STEAM, 1, 2));
        assertEquals(360L, steamHeatingCost(SteamEnergy.EXHAUST, 1200, 1));
        assertEquals(52, durationForEnergyCost(360L, 7L, 30));
        assertEquals(72, durationForEnergyCost(360L, 7L, 72));
        assertEquals(1, durationForEnergyCost(360L, Long.MAX_VALUE, 1));
        assertEquals(2, durationForEnergyCost(Long.MAX_VALUE - 1L, Long.MAX_VALUE / 2, 1));
    }

    @Test
    void rejectsFreePowerAndUnrepresentableBatchesBeforeRunning() {
        long cost = steamHeatingCost(SteamEnergy.SUPERCRITICAL, Integer.MAX_VALUE, 1);
        assertEquals(6400L * Integer.MAX_VALUE, cost);
        assertEquals(-1, durationForEnergyCost(cost, 0, 1));
        assertEquals(-1, durationForEnergyCost(cost, -1, 1));
        assertEquals(-1, durationForEnergyCost(cost, 6400, 1));
        assertEquals(Integer.MAX_VALUE - 1, durationForEnergyCost(Integer.MAX_VALUE - 1L, 1, 1));
        long oversized = steamHeatingCost(SteamEnergy.STEAM, Integer.MAX_VALUE, 2);
        assertEquals(Long.MAX_VALUE, oversized);
        assertEquals(-1, durationForEnergyCost(oversized, Long.MAX_VALUE, 1));
        assertEquals(0L, steamHeatingCost(null, Integer.MAX_VALUE, 2));
    }
}
