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

class CoverFluidRegulatorUpdateWindowTest {

    private static IModuleManager previousModuleManager;
    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_reg_window_water");
        lava = RecipeUnitTestFixtures.testFluid("gt_unit_reg_window_lava");
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static CoverFluidRegulator createTickingRegulator(long[] timer, int rate, TransferMode mode, int size,
                                                              IFluidHandler myHandler, IFluidHandler neighborHandler) {
        CoverableView view = Mockito.mock(CoverableView.class);
        Mockito.when(view.getOffsetTimer()).thenAnswer(inv -> timer[0]);
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_fluid_regulator_window"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverFluidRegulator regulator = new CoverFluidRegulator(def, view, EnumFacing.NORTH, 1, rate) {
            @Override protected int doTransferFluids(int transferLimit) {
                return doTransferFluidsInternal(myHandler, neighborHandler, transferLimit);
            }
        };
        regulator.setTransferMode(mode);
        if (size > 0) regulator.getFluidFilterContainer().setTransferSize(size);
        return regulator;
    }

    private static FluidTank drainOnlyTank(Fluid fluid, int amount) {
        FluidTank tank = new FluidTank(new FluidStack(fluid, amount), 4000);
        tank.setCanFill(false);
        return tank;
    }

    private static void tickAt(long[] timer, CoverFluidRegulator regulator, long tick) {
        timer[0] = tick;
        regulator.update();
    }

    @Test
    void updateHaltsWindowAfterZeroFillAbortSoTickTwoLeavesTankBUntouched() {
        long[] timer = { 1L };
        FluidTank tankA = drainOnlyTank(water, 1000);
        FluidTank tankB = drainOnlyTank(lava, 1000);
        FluidHandlerProxy source = new FluidHandlerProxy(new FluidTankList(false),
                new FluidTankList(true, tankA, tankB));
        boolean[] failDest = { true };
        FluidTank dest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                return (doFill && failDest[0]) ? 0 : super.fill(r, doFill);
            }
        };
        CoverFluidRegulator regulator = createTickingRegulator(
                timer, 1280, TransferMode.TRANSFER_EXACT, 1000, source, dest);

        tickAt(timer, regulator, 1L);
        tickAt(timer, regulator, 2L);
        assertEquals(0, tankA.getFluidAmount());
        assertEquals(1000, tankB.getFluidAmount());
        assertEquals(0, dest.getFluidAmount());

        failDest[0] = false;
        tickAt(timer, regulator, 20L);
        tickAt(timer, regulator, 21L);
        assertEquals(0, tankB.getFluidAmount());
        assertEquals(1000, dest.getFluidAmount());
    }

    @Test
    void updateHaltsWindowAfterDestFillThrowAndSettersCannotBypassReset() {
        long[] timer = { 1L };
        FluidTank source = new FluidTank(new FluidStack(water, 3000), 4000);
        boolean[] throwOnRealFill = { true };
        FluidTank dest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                int filled = super.fill(r, doFill);
                if (doFill && throwOnRealFill[0]) throw new IllegalArgumentException("post-fill error");
                return filled;
            }
        };
        CoverFluidRegulator regulator = createTickingRegulator(
                timer, 2000, TransferMode.TRANSFER_EXACT, 1000, source, dest);

        tickAt(timer, regulator, 1L);
        regulator.setTransferRate(regulator.getTransferRate());
        regulator.setPumpMode(regulator.getPumpMode());
        tickAt(timer, regulator, 2L);
        assertEquals(1000, dest.getFluidAmount());
        assertEquals(2000, source.getFluidAmount());

        throwOnRealFill[0] = false;
        tickAt(timer, regulator, 20L);
        tickAt(timer, regulator, 21L);
        assertEquals(2000, dest.getFluidAmount());
        assertEquals(1000, source.getFluidAmount());
    }

    @Test
    void keepExactNullPropertyElementAbortsWithoutOverfillingAcrossTicks() {
        long[] timer = { 1L };
        FluidTank source = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank dest = new FluidTank(new FluidStack(water, 500), 4000) {
            @Override public IFluidTankProperties[] getTankProperties() {
                return new IFluidTankProperties[] { null };
            }
        };
        CoverFluidRegulator regulator = createTickingRegulator(
                timer, 1000, TransferMode.KEEP_EXACT, 500, source, dest);

        tickAt(timer, regulator, 1L);
        tickAt(timer, regulator, 2L);

        assertEquals(1000, source.getFluidAmount());
        assertEquals(500, dest.getFluidAmount());
    }

    @Test
    void rollbackThrowingIndexOutOfBoundsCaughtCleanlyInsideUpdate() {
        long[] timer = { 1L };
        FluidTank source = new FluidTank(new FluidStack(water, 1000), 4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (doFill) throw new IndexOutOfBoundsException("broken rollback");
                return super.fill(r, false);
            }
        };
        FluidTank dest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                return doFill ? super.fill(new FluidStack(r, Math.min(r.amount, 200)), true) : super.fill(r, false);
            }
        };
        CoverFluidRegulator regulator = createTickingRegulator(
                timer, 1000, TransferMode.TRANSFER_ANY, 0, source, dest);

        tickAt(timer, regulator, 1L);
        tickAt(timer, regulator, 2L);

        assertEquals(200, dest.getFluidAmount());
        assertEquals(0, source.getFluidAmount());
    }
}
