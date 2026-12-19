package gregtech.api.capability.impl;

import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidTankListPropertyTest {

    private static final Fluid WATER;
    private static final Fluid OIL;

    static {
        Bootstrap.register();
        WATER = RecipeUnitTestFixtures.testFluid("tank_list_prop_water");
        OIL = RecipeUnitTestFixtures.testFluid("tank_list_prop_oil");
    }

    @Property(tries = 120)
    void fillAndDrainConserveFluidAndSimulationIsPure(
            @ForAll @IntRange(min = 100, max = 2000) int cap,
            @ForAll @IntRange(min = 0, max = 4000) int fillAmount,
            @ForAll @IntRange(min = 0, max = 4000) int drainAmount,
            @ForAll boolean allowSame) {
        FluidTank t1 = new FluidTank(cap);
        FluidTank t2 = new FluidTank(cap);
        FluidTankList list = new FluidTankList(allowSame, t1, t2);
        FluidStack req = new FluidStack(WATER, fillAmount);

        int simFill = list.fill(req, false);
        assertEquals(0, t1.getFluidAmount() + t2.getFluidAmount());
        int realFill = list.fill(req, true);
        assertEquals(simFill, realFill);
        assertEquals(fillAmount, req.amount);
        assertEquals(realFill, t1.getFluidAmount() + t2.getFluidAmount());

        FluidStack simDrain = list.drain(drainAmount, false);
        assertEquals(realFill, t1.getFluidAmount() + t2.getFluidAmount());
        FluidStack realDrain = list.drain(drainAmount, true);
        int drainedAmt = realDrain == null ? 0 : realDrain.amount;
        assertEquals(simDrain == null ? 0 : simDrain.amount, drainedAmt);
        assertEquals(realFill - drainedAmt, t1.getFluidAmount() + t2.getFluidAmount());
    }

    @Property(tries = 100)
    void distinctFillStoresSameFluidInAtMostOneTank(
            @ForAll @IntRange(min = 100, max = 1000) int cap,
            @ForAll @IntRange(min = 1, max = 3000) int amount) {
        FluidTank t1 = new FluidTank(cap);
        FluidTank t2 = new FluidTank(cap);
        FluidTank t3 = new FluidTank(cap);
        FluidTankList distinct = new FluidTankList(false, t1, t2, t3);

        int inserted = distinct.fill(new FluidStack(WATER, amount), true);
        int occupied = (t1.getFluidAmount() > 0 ? 1 : 0) +
                (t2.getFluidAmount() > 0 ? 1 : 0) + (t3.getFluidAmount() > 0 ? 1 : 0);
        assertTrue(occupied <= 1);
        assertEquals(Math.min(cap, amount), inserted);
    }

    @Property(tries = 80)
    void drainByFluidNeverDrainsDifferentFluid(
            @ForAll @IntRange(min = 1, max = 1000) int waterAmt,
            @ForAll @IntRange(min = 1, max = 1000) int oilAmt,
            @ForAll @IntRange(min = 1, max = 2000) int req) {
        FluidTank t1 = new FluidTank(new FluidStack(OIL, oilAmt), 2000);
        FluidTank t2 = new FluidTank(new FluidStack(WATER, waterAmt), 2000);
        FluidTankList list = new FluidTankList(false, t1, t2);

        FluidStack drained = list.drain(new FluidStack(WATER, req), true);
        assertEquals(Math.min(waterAmt, req), drained.amount);
        assertEquals(WATER, drained.getFluid());
        assertEquals(oilAmt, t1.getFluidAmount());
    }
}
