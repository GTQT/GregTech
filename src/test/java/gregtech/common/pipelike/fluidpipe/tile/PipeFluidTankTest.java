package gregtech.common.pipelike.fluidpipe.tile;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeFluidTankTest {

    private static IModuleManager prevModuleManager;
    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void initFluids() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_pipe_fluid_tank_water");
        oil = RecipeUnitTestFixtures.testFluid("gt_unit_pipe_fluid_tank_oil");
    }

    @AfterAll
    static void restoreStatics() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void fillAndDrainNotifyOnlyOnPositiveExecutedMutations() {
        int[] dirty = { 0 };
        PipeFluidTank tank = new PipeFluidTank(500, () -> dirty[0]++);

        assertEquals(200, tank.fill(new FluidStack(water, 200), false));
        assertNull(tank.drain(100, true));
        tank.setFluidSilent(new FluidStack(water, 300));
        assertEquals(0, dirty[0]);

        assertEquals(200, tank.fill(new FluidStack(water, 300), true));
        assertEquals(0, tank.fill(new FluidStack(water, 100), true));
        assertEquals(1, dirty[0]);

        assertEquals(100, tank.drain(100, false).amount);
        assertEquals(100, tank.drain(100, true).amount);
        assertEquals(2, dirty[0]);

        tank.setFluidSilent(new FluidStack(water, 0));
        assertEquals(0, tank.drain(100, true).amount);
        assertEquals(2, dirty[0]);
    }

    @Test
    void setFluidAndSuppressionTrackRealContentDeltas() {
        int[] dirty = { 0 };
        PipeFluidTank tank = new PipeFluidTank(500, () -> dirty[0]++);

        tank.setFluid(null);
        tank.setFluid(new FluidStack(water, 0));
        assertEquals(0, dirty[0]);

        tank.setFluid(new FluidStack(water, 400));
        tank.setFluid(new FluidStack(water, 400));
        assertEquals(1, dirty[0]);

        tank.setFluid(new FluidStack(oil, 400));
        assertEquals(2, dirty[0]);

        assertFalse(tank.setSuppressNotification(true));
        assertTrue(tank.setSuppressNotification(true));
        tank.drain(100, true);
        tank.fill(new FluidStack(oil, 50), true);
        tank.setFluid(null);
        assertEquals(2, dirty[0]);

        assertTrue(tank.setSuppressNotification(false));
        tank.setFluid(new FluidStack(water, 50));
        assertEquals(3, dirty[0]);
    }

    @Property
    void directFillDrainNotificationMatchesPositiveExecution(
            @ForAll @IntRange(min = 1, max = 500) int capacity,
            @ForAll @IntRange(min = 1, max = 700) int fillAmount,
            @ForAll @IntRange(min = 1, max = 700) int drainAmount,
            @ForAll boolean doFill,
            @ForAll boolean doDrain) {
        initFluids();
        try {
            int[] dirty = { 0 };
            PipeFluidTank tank = new PipeFluidTank(capacity, () -> dirty[0]++);
            int filled = tank.fill(new FluidStack(water, fillAmount), doFill);
            int expected = (doFill && filled > 0) ? 1 : 0;
            FluidStack drained = tank.drain(drainAmount, doDrain);
            if (doDrain && drained != null && drained.amount > 0) expected++;
            assertEquals(expected, dirty[0]);
        } finally {
            restoreStatics();
        }
    }
}
