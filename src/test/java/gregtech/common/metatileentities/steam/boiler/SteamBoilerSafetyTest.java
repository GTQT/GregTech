package gregtech.common.metatileentities.steam.boiler;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class SteamBoilerSafetyTest {

    @Test
    void refillingAHotDryBoilerResumesGenerationWithoutAnExplosion() {
        TestBoiler boiler = new TestBoiler(500);
        boiler.generateSteam();
        assertFalse(boiler.hasWater());
        assertEquals(0, boiler.steamFluidTank.getFluidAmount());

        assertEquals(2, boiler.waterFluidTank.fill(new FluidStack(FluidRegistry.WATER, 2), true));
        boiler.generateSteam();
        assertEquals(0, boiler.explosions);
        assertTrue(boiler.hasWater());
        assertEquals(1, boiler.waterFluidTank.getFluidAmount());
        assertEquals(60, boiler.steamFluidTank.getFluidAmount());
        boiler.generateSteam();
        assertFalse(boiler.hasWater());
        assertEquals(120, boiler.steamFluidTank.getFluidAmount());
    }

    @Test
    void aFullTankHoldsPressureWithoutSpendingWaterOrVentingSteam() {
        TestBoiler boiler = new TestBoiler(500);
        assertEquals(16_000, boiler.steamFluidTank.fill(boiler.getSteam(16_000), true));
        assertEquals(10, boiler.waterFluidTank.fill(new FluidStack(FluidRegistry.WATER, 10), true));

        for (int step = 0; step < 10; step++) {
            boiler.generateSteam();
            assertEquals(16_000, boiler.steamFluidTank.getFluidAmount());
            assertEquals(10, boiler.waterFluidTank.getFluidAmount());
            assertTrue(boiler.hasWater());
        }
        assertEquals(0, boiler.explosions);
    }

    @Test
    void onlyTheLastFreeMillibucketIsFilledBeforeGenerationStops() {
        TestBoiler boiler = new TestBoiler(500);
        assertEquals(15_999, boiler.steamFluidTank.fill(boiler.getSteam(15_999), true));
        assertEquals(2, boiler.waterFluidTank.fill(new FluidStack(FluidRegistry.WATER, 2), true));
        boiler.generateSteam();
        assertEquals(16_000, boiler.steamFluidTank.getFluidAmount());
        assertEquals(1, boiler.waterFluidTank.getFluidAmount());

        boiler.generateSteam();
        assertEquals(16_000, boiler.steamFluidTank.getFluidAmount());
        assertEquals(1, boiler.waterFluidTank.getFluidAmount());
        assertTrue(boiler.hasWater());
    }

    @Test
    void highPressureBurnsOddFuelDownToZeroAndHeatsOnEachInterval() {
        TestBoiler boiler = new TestBoiler(0, true, 5);
        assertEquals(36L, boiler.getTotalFuelTicks());
        for (int tick = 1; tick <= 36; tick++) {
            boiler.tickFuel();
            assertEquals(36L - tick, boiler.getRemainingFuelTicks());
            assertEquals(tick / 12, boiler.getCurrentTemperature());
        }
        assertEquals(0L, boiler.getTotalFuelTicks());
        assertEquals(0.0, boiler.getFuelLeftPercent());
    }

    @Test
    void lowPressureKeepsAlternatingHeatPulsesWithAFullTank() {
        TestBoiler boiler = new TestBoiler(0, false, 3);
        assertEquals(16_000, boiler.steamFluidTank.fill(boiler.getSteam(16_000), true));
        assertEquals(36L, boiler.getTotalFuelTicks());
        for (int tick = 1; tick <= 36; tick++) {
            boiler.tickFuel();
            assertEquals(36L - tick, boiler.getRemainingFuelTicks());
            assertEquals(tick < 24 ? 0 : 1, boiler.getCurrentTemperature());
        }
        assertEquals(0L, boiler.getTotalFuelTicks());
    }

    @Test
    void ignitionBetweenFuelPulsesOnlyShortensTheFirstInterval() {
        TestBoiler boiler = new TestBoiler(0, true, 0);
        new QueuedUnloadTestWorld().placeMte(new BlockPos(2, 64, 2), boiler);
        boiler.tickFuel();
        boiler.setFuelMaxBurnTime(5);
        boiler.tickFuel();
        assertEquals(34L, boiler.getTotalFuelTicks());
        assertEquals(34L, boiler.getRemainingFuelTicks());
        for (int i = 1; i <= 34; i++) {
            boiler.tickFuel();
            assertEquals(34L - i, boiler.getRemainingFuelTicks());
        }
        assertEquals(0L, boiler.getTotalFuelTicks());
    }

    @Test
    void standardCoalDurationScalesWithPressureWithoutOverflowingForLargeFuels() {
        TestBoiler bronze = new TestBoiler(0, false, 1600);
        TestBoiler steel = new TestBoiler(0, true, 1600);
        assertEquals(960L * 20, bronze.getTotalFuelTicks());
        assertEquals(480L * 20, steel.getTotalFuelTicks());
        assertEquals(bronze.getTotalFuelTicks(), bronze.getRemainingFuelTicks());
        assertEquals(steel.getTotalFuelTicks(), steel.getRemainingFuelTicks());
        assertEquals(25_769_803_764L, bronze.fuelDurationTicks(Integer.MAX_VALUE));
        assertEquals(12_884_901_888L, steel.fuelDurationTicks(Integer.MAX_VALUE));
    }

    private static final class TestBoiler extends SteamBoiler {

        private final Fluid steam = RecipeUnitTestFixtures.testFluid("gt_unit_boiler_steam");
        private int explosions;
        private long nextTick = 1L;

        TestBoiler(int temperature) {
            this(temperature, false, 0);
        }

        TestBoiler(int temperature, boolean highPressure, int fuel) {
            super(new ResourceLocation("gregtech", "unit_test_steam_boiler"), highPressure, null);
            NBTTagCompound data = new NBTTagCompound();
            data.setInteger("CurrentTemperature", temperature);
            data.setInteger("FuelBurnTimeLeft", fuel);
            data.setInteger("FuelMaxBurnTime", fuel);
            readFromNBT(data);
        }

        @Override
        public long getOffsetTimer() {
            return nextTick;
        }

        void tickFuel() {
            updateCurrentTemperature();
            nextTick++;
        }

        @Override
        FluidStack getSteam(int amount) {
            return new FluidStack(steam, amount);
        }

        @Override
        public void doExplosion(float power) {
            explosions++;
        }

        @Override protected int getBaseSteamOutput() { return 120; }
        @Override protected void tryConsumeNewFuel() {}
        @Override protected int getCooldownInterval() { return 45; }
        @Override protected int getCoolDownRate() { return 3; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) { return new TestBoiler(0); }
    }
}
