package gregtech.common.metatileentities.multi.electric.generator;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.testutil.HeadlessRecipeTestExtension;
import gregtech.testutil.LargeTurbineFixture;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidTank;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.testutil.LargeTurbineFixture.water;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessRecipeTestExtension.class)
class LargeTurbineSteamBudgetTest {

    @Test
    void neutroniumAndCreonCannotStretchTenPaidTicksIntoEleven() {
        for (int holder : new int[] { GTValues.UV, GTValues.MAX }) {
            checkMaintenance(holder, GTValues.HV, RecipeMaps.STEAM_TURBINE_FUELS,
                    "steam_exhaust", 800, 8);
            checkMaintenance(holder, GTValues.HV, RecipeMaps.STEAM_TURBINE_FUELS,
                    "steam", 640, 32);
            checkMaintenance(holder, GTValues.IV, RecipeMaps.HIGH_PRESSURE_STEAM_TURBINE_FUELS,
                    "high_pressure_steam", 320, 2048);
            checkMaintenance(holder, GTValues.LuV, RecipeMaps.SUPERCRITICAL_STEAM_TURBINE_FUELS,
                    "supercritical_steam", 160, 32768);
        }
    }

    private void checkMaintenance(int holder, int tier, RecipeMap<?> map, String name, int liters, int eut) {
        LargeTurbineFixture t = new LargeTurbineFixture(map, tier, holder, name);
        t.tank.fill(water(Integer.MAX_VALUE), true);
        assertTrue(t.rotor.getTotalEfficiency() > 250);
        assertEquals(250, t.logic.displayedEfficiency(t.rotor));
        assertTrue(t.logic.prepareRecipe(t.fuel(liters, eut, 10)));
        int used = Integer.MAX_VALUE - t.tank.getFluidAmount();
        assertTrue(used > 0);
        assertEquals(0, used % liters);
        assertEquals(11, t.logic.getMaxProgress());
        assertEquals(250, t.logic.displayedEfficiency(t.rotor));
        assertEquals(11, t.logic.getPreviousRecipeDuration());
        long expected = t.logic.getMaxVoltage() * 10;
        t.finish();
        assertEquals(expected, t.eu());
        assertTrue(t.eu() <= (long) (used / liters) * eut * 25);
    }

    @Test
    void colorChannelCannotBorrowFuelFromTheCombinedTank() {
        LargeTurbineFixture t = new LargeTurbineFixture(RecipeMaps.STEAM_TURBINE_FUELS, GTValues.HV, GTValues.HV, "steam");
        Recipe fuel = t.fuel(640, 32, 10);
        t.tank.fill(water(640 * 100), true);
        FluidTank channel = new FluidTank(640 * 52);
        channel.fill(water(640), true);
        FluidTankList tanks = new FluidTankList(false, channel);
        assertFalse(t.logic.prepareRecipe(fuel, t.getInputInventory(), tanks));
        assertEquals(640, channel.getFluidAmount());
        channel.fill(water(640 * 51), true);
        assertTrue(t.logic.prepareRecipe(fuel, t.getInputInventory(), tanks));
        assertEquals(0, channel.getFluidAmount());
        assertEquals(640 * 100, t.tank.getFluidAmount());
        t.finish();
        assertEquals(40960L, t.eu());
    }

    @Test
    void swappingRotorAndReloadingCannotRefillSpentSteamBudget() {
        LargeTurbineFixture t = new LargeTurbineFixture(RecipeMaps.STEAM_TURBINE_FUELS, GTValues.HV, GTValues.HV, "steam");
        t.tank.fill(water(640 * 52), true);
        assertTrue(t.logic.prepareRecipe(t.fuel(640, 32, 10)));
        assertEquals(0, t.tank.getFluidAmount());
        assertTrue(t.logic.drawEnergy(Long.MAX_VALUE, true));
        assertEquals(0L, t.eu());
        for (int i = 0; i < 4; i++) t.logic.updateRecipeProgress();
        assertEquals(16384L, t.eu());
        LargeTurbineFixture loaded = new LargeTurbineFixture(RecipeMaps.STEAM_TURBINE_FUELS, GTValues.HV, GTValues.HV, "steam");
        loaded.installRotor(576, 64);
        loaded.logic.deserializeNBT(t.logic.serializeNBT());
        loaded.logic.setEnergyEfficiency(1.5D);
        loaded.logic.updateRecipeProgress();
        assertEquals(24576L, loaded.eu());
        loaded.logic.deserializeNBT(loaded.logic.serializeNBT());
        loaded.finish();
        assertEquals(40960L, t.eu() + loaded.eu());
        assertEquals(640L, loaded.logic.serializeNBT().getLong("SteamExcessEU"));
        loaded.logic.invalidate();
        assertFalse(loaded.logic.serializeNBT().hasKey("SteamExcessEU"));
    }

    @Test
    void legacySteamCanCompleteWithoutAnUnprovenCredit() {
        LargeTurbineFixture loaded = new LargeTurbineFixture(RecipeMaps.STEAM_TURBINE_FUELS, GTValues.HV, GTValues.HV, "steam");
        NBTTagCompound old = new NBTTagCompound();
        old.setInteger("Progress", 2);
        old.setInteger("MaxProgress", 10);
        old.setLong("RecipeEUt", 4096L);
        old.setBoolean("CanRecipeProgress", true);
        long before = loaded.eu();
        loaded.logic.deserializeNBT(old);
        assertEquals(2, loaded.logic.getProgress());
        loaded.finish();
        assertEquals(before, loaded.eu());
    }

    @Test
    void naturalGasKeepsTheFullUvHolderEfficiency() {
        LargeTurbineFixture t = new LargeTurbineFixture(RecipeMaps.GAS_TURBINE_FUELS, GTValues.EV, GTValues.UV, "natural_gas");
        t.tank.fill(water(2341 * 8), true);
        assertEquals(350, t.rotor.getTotalEfficiency());
        assertEquals(350, t.logic.displayedEfficiency(t.rotor));
        assertEquals(262144L, t.logic.getMaxVoltage());
        assertTrue(t.logic.prepareRecipe(t.fuel(8, 32, 5)));
        assertEquals(350, t.logic.displayedEfficiency(t.rotor));
        assertEquals(0, t.tank.getFluidAmount());
        assertEquals(6, t.logic.getMaxProgress());
        t.finish();
        assertEquals(262144L * 6, t.eu());
    }
}
