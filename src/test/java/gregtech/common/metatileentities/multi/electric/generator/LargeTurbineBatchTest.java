package gregtech.common.metatileentities.multi.electric.generator;

import gregtech.api.GTValues;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMaps;
import gregtech.testutil.HeadlessRecipeTestExtension;
import gregtech.testutil.LargeTurbineFixture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.testutil.LargeTurbineFixture.water;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessRecipeTestExtension.class)
class LargeTurbineBatchTest {

    @Test
    void steamCarryRedeemsOnlyOneOrTwoTicksWithBatchModeEnabled() {
        for (int ticks : new int[] { 1, 2 }) {
            LargeTurbineFixture t = steam();
            int eut = ticks == 1 ? 1920 : 2048;
            Recipe fuel = t.fuel(320, eut, 10);
            t.tank.fill(water(320), true);
            t.logic.setBatchEnable(true);
            assertTrue(t.logic.prepareRecipe(fuel));
            assertEquals(11, t.logic.getMaxProgress());
            t.finish();
            assertEquals(40_960L, t.eu());
            assertEquals(0, t.tank.getFluidAmount());
            assertTrue(t.logic.prepareRecipe(fuel));
            assertEquals(ticks, t.logic.getMaxProgress());
            assertEquals(0, t.tank.getFluidAmount());
            t.finish();
            assertEquals(40_960L + ticks * 4096L, t.eu());
            assertEquals(eut * 25L, t.eu() + t.logic.serializeNBT().getLong("SteamExcessEU"));
            assertFalse(t.logic.prepareRecipe(fuel));
        }
    }

    @Test
    void twoPaidSteamCyclesReserveTwentyTicksAndRedeemOnlyTheSurplus() {
        LargeTurbineFixture t = steam();
        Recipe fuel = t.fuel(320, 2048, 10);
        t.logic.setBatchEnable(true);
        t.tank.fill(water(640), true);
        assertTrue(t.logic.prepareRecipe(fuel));
        assertEquals(22, t.logic.getMaxProgress());
        assertEquals(0, t.tank.getFluidAmount());
        assertEquals(81_920L, t.logic.serializeNBT().getLong("SteamRemainingEU"));
        assertEquals(20_480L, t.logic.serializeNBT().getLong("SteamExcessEU"));
        t.finish();
        assertEquals(81_920L, t.eu());
        assertTrue(t.logic.prepareRecipe(fuel));
        assertEquals(6, t.logic.getMaxProgress());
        t.finish();
        assertEquals(102_400L, t.eu());
        assertEquals(0L, t.logic.serializeNBT().getLong("SteamExcessEU"));
        assertFalse(t.logic.prepareRecipe(fuel));
    }

    @Test
    void fourGasOperationsFundExactlyOneMoreCycleWithoutFuel() {
        LargeTurbineFixture t = gas();
        Recipe fuel = t.fuel(8, 2048, 10);
        t.logic.setBatchEnable(true);
        t.tank.fill(water(32), true);
        assertTrue(t.logic.prepareRecipe(fuel));
        assertEquals(44, t.logic.getMaxProgress());
        assertEquals(0, t.tank.getFluidAmount());
        t.finish();
        assertEquals(44L * 4096, t.eu());
        assertTrue(t.logic.prepareRecipe(fuel));
        assertEquals(11, t.logic.getMaxProgress());
        assertEquals(0, t.tank.getFluidAmount());
        t.finish();
        assertEquals(55L * 4096, t.eu());
        assertFalse(t.logic.prepareRecipe(fuel));
    }

    @Test
    void aGasCycleUsingPriorCreditCannotRepeatTheSameDiscount() {
        LargeTurbineFixture t = gas();
        Recipe fuel = t.fuel(8, 32, 10);
        t.logic.setBatchEnable(true);
        t.tank.fill(water(52 * 8), true);
        assertTrue(t.logic.prepareRecipe(fuel));
        t.finish();
        assertEquals(0, t.tank.getFluidAmount());
        t.tank.fill(water(11 * 51 * 8), true);
        assertTrue(t.logic.prepareRecipe(fuel));
        assertEquals(11, t.logic.getMaxProgress());
        assertEquals(10 * 51 * 8, t.tank.getFluidAmount());
        t.finish();
        assertEquals(22L * 4096, t.eu());
    }

    private static LargeTurbineFixture steam() {
        return new LargeTurbineFixture(RecipeMaps.HIGH_PRESSURE_STEAM_TURBINE_FUELS, GTValues.HV, GTValues.HV,
                "high_pressure_steam");
    }

    private static LargeTurbineFixture gas() {
        return new LargeTurbineFixture(RecipeMaps.GAS_TURBINE_FUELS, GTValues.HV, GTValues.HV, "natural_gas");
    }
}
