package gregtech.common.covers;

import gregtech.api.capability.impl.FluidHandlerProxy;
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
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverFluidRegulatorEdgeCasesTest {

    private static IModuleManager previousModuleManager;
    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_reg_edge_water");
        lava = RecipeUnitTestFixtures.testFluid("gt_unit_reg_edge_lava");
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static CoverFluidRegulator createRegulator() {
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_fluid_regulator_edge"),
                (d, v, s) -> new CoverFluidRegulator(d, v, s, 1, 1280),
                ItemStack.EMPTY);
        return new CoverFluidRegulator(def, Mockito.mock(CoverableView.class), EnumFacing.NORTH, 1, 1280);
    }

    @Test
    void doTransferExactContinuesToTankBAfterTankASimDeclined() {
        CoverFluidRegulator regulator = createRegulator();
        FluidTank tankA = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank tankB = new FluidTank(new FluidStack(lava, 1000), 4000);
        FluidTankList source = new FluidTankList(true, tankA, tankB);
        FluidTank dest = new FluidTank(4000) {
            @Override public boolean canFillFluidType(FluidStack f) {
                return f != null && f.getFluid() == lava;
            }
        };

        int moved = regulator.doTransferExact(1280, source, dest, f -> true, 1000);

        assertEquals(1000, moved);
        assertEquals(1000, tankA.getFluidAmount());
        assertEquals(0, tankB.getFluidAmount());
        assertEquals(1000, dest.getFluidAmount());
    }

    @Test
    void doTransferExactStopsBeforeTankBAfterTankAPostDrainZeroFill() {
        CoverFluidRegulator regulator = createRegulator();
        FluidTank tankA = new FluidTank(new FluidStack(water, 1000), 4000);
        tankA.setCanFill(false);
        FluidTank tankB = new FluidTank(new FluidStack(lava, 1000), 4000);
        tankB.setCanFill(false);
        FluidHandlerProxy source = new FluidHandlerProxy(new FluidTankList(false),
                new FluidTankList(true, tankA, tankB));
        FluidTank dest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                return doFill ? 0 : super.fill(r, false);
            }
        };

        int moved = regulator.doTransferExact(1280, source, dest, f -> true, 1000);

        assertEquals(0, moved);
        assertEquals(0, tankA.getFluidAmount());
        assertEquals(1000, tankB.getFluidAmount());
        assertEquals(0, dest.getFluidAmount());
    }

    @Test
    void collectDistinctFluidsAndDoKeepExactHandleNullAndThrowingTankProperties() {
        CoverFluidRegulator regulator = createRegulator();
        IFluidHandler nullPropsHandler = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() { return null; }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) { return null; }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
        IFluidHandler throwingPropsHandler = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                throw new IllegalStateException("broken external properties");
            }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) { return null; }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
        FluidTank source = new FluidTank(new FluidStack(water, 1000), 4000);

        assertTrue(CoverFluidRegulator.collectDistinctFluids(
                nullPropsHandler, IFluidTankProperties::canDrain, f -> true).isEmpty());
        assertEquals(0, regulator.doKeepExact(1000, source, throwingPropsHandler, f -> true, 500, true));
        assertEquals(1000, source.getFluidAmount());
    }

    @Test
    void doKeepExactRealFillThrowingDoesNotCrashOrBlindlyRollBackSource() {
        CoverFluidRegulator regulator = createRegulator();
        int[] rollbackCalls = { 0 };
        FluidTank source = new FluidTank(new FluidStack(water, 1000), 4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (doFill) rollbackCalls[0]++;
                return super.fill(r, doFill);
            }
        };
        FluidTank dest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (doFill) throw new UnsupportedOperationException("broken external dest fill");
                return super.fill(r, false);
            }
        };

        int moved = regulator.doKeepExact(1000, source, dest, f -> true, 500, true);

        assertEquals(0, moved);
        assertEquals(0, rollbackCalls[0]);
        assertEquals(500, source.getFluidAmount());
    }

    @Test
    void doTransferExactThrowingExternalSourceDoesNotCrash() {
        CoverFluidRegulator regulator = createRegulator();
        IFluidHandler throwingSource = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                throw new UnsupportedOperationException("broken external props");
            }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) { return null; }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };

        assertEquals(0, regulator.doTransferExact(1000, throwingSource, new FluidTank(4000), f -> true, 500));
    }
}
