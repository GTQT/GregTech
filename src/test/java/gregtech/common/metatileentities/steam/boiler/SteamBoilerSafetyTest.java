package gregtech.common.metatileentities.steam.boiler;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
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

    private static final class TestBoiler extends SteamBoiler {

        private final Fluid steam = RecipeUnitTestFixtures.testFluid("gt_unit_boiler_steam");
        private int explosions;

        TestBoiler(int temperature) {
            super(new ResourceLocation("gregtech", "unit_test_steam_boiler"), false, null);
            NBTTagCompound data = new NBTTagCompound();
            data.setInteger("CurrentTemperature", temperature);
            readFromNBT(data);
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
