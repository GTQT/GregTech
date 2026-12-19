package gregtech.common.metatileentities.multi.electric;

import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BatteryAccumulatorTransferTest {

    private static Fluid uncharged;
    private static Fluid charged;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        uncharged = RecipeUnitTestFixtures.testFluid("ba_transfer_uncharged");
        charged = RecipeUnitTestFixtures.testFluid("ba_transfer_charged");
    }

    @Test
    void convertChargeFluidRejectsNullsZeroAmountAndFullOutputWithoutLoss() {
        AtomicInteger inLvl = new AtomicInteger(10);
        AtomicInteger outFull = new AtomicInteger(10);
        FluidStack unch = new FluidStack(uncharged, 5);
        FluidStack chg = new FluidStack(charged, 5);

        assertFalse(BatteryAccumulatorMath.convertChargeFluid(null, tank(charged, outFull, 10), unch, chg, 5));
        assertFalse(BatteryAccumulatorMath.convertChargeFluid(tank(uncharged, inLvl, 20), null, unch, chg, 5));
        assertFalse(BatteryAccumulatorMath.convertChargeFluid(
                tank(uncharged, inLvl, 20), tank(charged, outFull, 10), null, chg, 5));
        assertFalse(BatteryAccumulatorMath.convertChargeFluid(
                tank(uncharged, inLvl, 20), tank(charged, outFull, 10), unch, null, 5));
        assertFalse(BatteryAccumulatorMath.convertChargeFluid(
                tank(uncharged, inLvl, 20), tank(charged, outFull, 10), unch, chg, 0));
        assertFalse(BatteryAccumulatorMath.convertChargeFluid(
                tank(uncharged, inLvl, 20), tank(charged, outFull, 10), unch, chg, 5));
        assertEquals(10, inLvl.get());
        assertEquals(10, outFull.get());
    }

    @Test
    void convertChargeFluidHandlesEmptyShortAndSuccessfulTransfers() {
        AtomicInteger inLvl = new AtomicInteger(0);
        AtomicInteger outLvl = new AtomicInteger(0);
        FluidStack unch = new FluidStack(uncharged, 5);
        FluidStack chg = new FluidStack(charged, 5);

        assertFalse(BatteryAccumulatorMath.convertChargeFluid(
                tank(uncharged, inLvl, 10), tank(charged, outLvl, 10), unch, chg, 5));
        inLvl.set(3);
        assertFalse(BatteryAccumulatorMath.convertChargeFluid(
                tank(uncharged, inLvl, 10), tank(charged, outLvl, 10), unch, chg, 5));
        assertEquals(3, inLvl.get());
        assertEquals(0, outLvl.get());

        inLvl.set(8);
        assertTrue(BatteryAccumulatorMath.convertChargeFluid(
                tank(uncharged, inLvl, 10), tank(charged, outLvl, 10), unch, chg, 5));
        assertEquals(3, inLvl.get());
        assertEquals(5, outLvl.get());
    }

    @Test
    void convertChargeFluidRejectsInconsistentRealDrainOrFill() {
        AtomicInteger inLvl = new AtomicInteger(8);
        AtomicInteger outLvl = new AtomicInteger(5);
        FluidStack unch = new FluidStack(uncharged, 5);
        FluidStack chg = new FluidStack(charged, 5);

        IFluidHandler brokenDrain = mock(IFluidHandler.class);
        when(brokenDrain.drain(unch, false)).thenReturn(new FluidStack(uncharged, 5));
        when(brokenDrain.drain(unch, true)).thenReturn(new FluidStack(uncharged, 4), (FluidStack) null);
        assertFalse(BatteryAccumulatorMath.convertChargeFluid(brokenDrain, tank(charged, outLvl, 10), unch, chg, 5));
        assertFalse(BatteryAccumulatorMath.convertChargeFluid(brokenDrain, tank(charged, outLvl, 10), unch, chg, 5));
        assertEquals(5, outLvl.get());

        IFluidHandler brokenFill = mock(IFluidHandler.class);
        when(brokenFill.fill(chg, false)).thenReturn(5);
        when(brokenFill.fill(chg, true)).thenReturn(4);
        assertFalse(BatteryAccumulatorMath.convertChargeFluid(tank(uncharged, inLvl, 10), brokenFill, unch, chg, 5));
        assertEquals(3, inLvl.get());
    }

    private static IFluidHandler tank(Fluid fluid, AtomicInteger level, int cap) {
        IFluidHandler handler = mock(IFluidHandler.class);
        when(handler.drain(any(FluidStack.class), anyBoolean())).thenAnswer(inv -> {
            FluidStack req = inv.getArgument(0);
            boolean doDrain = inv.getArgument(1);
            int taken = Math.min(level.get(), req.amount);
            if (taken <= 0) return null;
            if (doDrain) level.addAndGet(-taken);
            return new FluidStack(fluid, taken);
        });
        when(handler.fill(any(FluidStack.class), anyBoolean())).thenAnswer(inv -> {
            FluidStack req = inv.getArgument(0);
            boolean doFill = inv.getArgument(1);
            int accepted = Math.min(cap - level.get(), req.amount);
            if (accepted > 0 && doFill) level.addAndGet(accepted);
            return Math.max(0, accepted);
        });
        return handler;
    }
}
