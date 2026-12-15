package gregtech.common.covers;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoverFluidRegulatorBoundaryTest {

    private static IModuleManager previousModuleManager;
    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_reg_boundary_water");
        lava = RecipeUnitTestFixtures.testFluid("gt_unit_reg_boundary_lava");
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static CoverFluidRegulator createRegulator() {
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_fluid_regulator_boundary"),
                (d, v, s) -> new CoverFluidRegulator(d, v, s, 1, 1000),
                ItemStack.EMPTY);
        return new CoverFluidRegulator(def, Mockito.mock(CoverableView.class), EnumFacing.NORTH, 1, 1000);
    }

    @Test
    void doTransferExactDeductsActualPartialDeliveryAndStopsCleanly() {
        CoverFluidRegulator regulator = createRegulator();
        FluidTank tankA = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank tankB = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTankList source = new FluidTankList(true, tankA, tankB);
        int[] fillCalls = { 0 };
        FluidTank dest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (!doFill) return super.fill(r, false);
                fillCalls[0]++;
                return super.fill(new FluidStack(r, Math.min(r.amount, 300)), true);
            }
        };

        int moved = regulator.doTransferExact(1000, source, dest, f -> true, 500);

        assertEquals(300, moved);
        assertEquals(1, fillCalls[0]);
        assertEquals(1700, tankA.getFluidAmount() + tankB.getFluidAmount());
        assertEquals(300, dest.getFluidAmount());
    }

    @Test
    void doKeepExactNullRealDrainTerminatesSafelyWithoutCrash() {
        CoverFluidRegulator regulator = createRegulator();
        IFluidHandler source = stubSource(new FluidStack(water, 1000), null, new int[1]);
        FluidTank dest = new FluidTank(4000);

        int moved = regulator.doKeepExact(1000, source, dest, f -> true, 500, true);

        assertEquals(0, moved);
        assertEquals(0, dest.getFluidAmount());
    }

    @Test
    void doKeepExactWrongFluidRealDrainRollsBackWithoutFillingDest() {
        CoverFluidRegulator regulator = createRegulator();
        int[] rolledBack = { 0 };
        IFluidHandler source = stubSource(new FluidStack(water, 1000), new FluidStack(lava, 500), rolledBack);
        FluidTank dest = new FluidTank(4000);

        int moved = regulator.doKeepExact(1000, source, dest, f -> true, 500, true);

        assertEquals(0, moved);
        assertEquals(0, dest.getFluidAmount());
        assertEquals(500, rolledBack[0]);
    }

    @Test
    void doKeepExactOverDrainSettlesLimitAndRollsBackExcessWithoutCrash() {
        CoverFluidRegulator regulator = createRegulator();
        int[] rolledBack = { 0 };
        IFluidHandler overSource = stubSource(new FluidStack(water, 1000), new FluidStack(water, 800), rolledBack);
        FluidTank dest = new FluidTank(4000);

        int moved = regulator.doKeepExact(1000, overSource, dest, f -> true, 500, true);

        assertEquals(500, moved);
        assertEquals(500, dest.getFluidAmount());
        assertEquals(300, rolledBack[0]);
    }

    @Test
    void doKeepExactUnderDrainSettlesActualAmountWithoutCrash() {
        CoverFluidRegulator regulator = createRegulator();
        IFluidHandler underSource = stubSource(new FluidStack(water, 1000), new FluidStack(water, 300), new int[1]);
        FluidTank dest = new FluidTank(4000);

        int moved = regulator.doKeepExact(1000, underSource, dest, f -> true, 500, true);

        assertEquals(300, moved);
        assertEquals(300, dest.getFluidAmount());
    }

    @Test
    void doKeepExactPartialRealFillRollsBackUnfilledWithoutCrash() {
        CoverFluidRegulator regulator = createRegulator();
        FluidTank source = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank dest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                return doFill ? super.fill(new FluidStack(r, Math.min(r.amount, 200)), true) : super.fill(r, false);
            }
        };

        int moved = regulator.doKeepExact(1000, source, dest, f -> true, 500, true);

        assertEquals(200, moved);
        assertEquals(800, source.getFluidAmount());
        assertEquals(200, dest.getFluidAmount());
    }

    @Test
    void doKeepExactNormalKeepAndRetainStillWork() {
        CoverFluidRegulator regulator = createRegulator();
        FluidTank source = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank dest = new FluidTank(new FluidStack(water, 200), 4000);

        int kept = regulator.doKeepExact(1000, source, dest, f -> true, 500, true);
        int retained = regulator.doKeepExact(1000, source, dest, f -> true, 400, false);

        assertEquals(300, kept);
        assertEquals(300, retained);
        assertEquals(400, source.getFluidAmount());
        assertEquals(800, dest.getFluidAmount());
    }

    private static IFluidHandler stubSource(FluidStack initial, FluidStack realDrain, int[] rolledBack) {
        return new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                return new IFluidTankProperties[] { new FluidTankProperties(initial.copy(), 4000) };
            }
            @Override public int fill(FluidStack r, boolean doFill) {
                if (doFill && r != null) { rolledBack[0] += r.amount; return r.amount; }
                return 0;
            }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) {
                return doDrain ? (realDrain == null ? null : realDrain.copy()) :
                        new FluidStack(initial, Math.min(initial.amount, r.amount));
            }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
    }
}
