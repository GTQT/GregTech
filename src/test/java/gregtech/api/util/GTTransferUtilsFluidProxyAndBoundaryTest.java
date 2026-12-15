package gregtech.api.util;

import gregtech.api.capability.impl.FilteredFluidHandler;
import gregtech.api.capability.impl.FluidHandlerProxy;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFluidProxyAndBoundaryTest {

    private static IModuleManager previousModuleManager;
    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_proxy_water");
        lava = RecipeUnitTestFixtures.testFluid("gt_unit_proxy_lava");
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void fillInternalTankProxyCanDrainFalseDoesNotDuplicateAndCanDrainTrueRollsBack() {
        FluidTank inputNoDrain = new FluidTank(4000);
        inputNoDrain.setCanDrain(false);
        FluidTank outputTank = new FluidTank(4000);
        FluidHandlerProxy proxyNoDrain = new FluidHandlerProxy(inputNoDrain, outputTank);
        ItemStackHandler invNoDrain = rejectingOutputInventory();
        invNoDrain.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(proxyNoDrain, invNoDrain, 0, 1);
        GTTransferUtils.fillInternalTankFromFluidContainer(proxyNoDrain, invNoDrain, 0, 1);

        assertEquals(1000, inputNoDrain.getFluidAmount());
        assertEquals(0, outputTank.getFluidAmount());
        assertEquals(1, invNoDrain.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(invNoDrain.getStackInSlot(0)));
        assertTrue(invNoDrain.getStackInSlot(1).isEmpty());

        FluidTank inputDrainable = new FluidTank(4000);
        FluidHandlerProxy proxyDrainable = new FluidHandlerProxy(inputDrainable, new FluidTank(4000));
        ItemStackHandler invDrainable = rejectingOutputInventory();
        invDrainable.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(proxyDrainable, invDrainable, 0, 1);

        assertEquals(0, inputDrainable.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(invDrainable.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(invDrainable.getStackInSlot(1).isEmpty());
    }

    @Test
    void fillInternalTankListCanDrainFalseNeverBypassesTankA() {
        FluidTank tankA = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 1000);
        tankA.setCanDrain(false);
        FluidTank tankB = new FluidTank(1000);
        tankB.setCanDrain(false);
        FluidTankList list = new FluidTankList(true, tankA, tankB);
        ItemStackHandler inv = rejectingOutputInventory();
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(list, inv, 0, 1);
        GTTransferUtils.fillInternalTankFromFluidContainer(list, inv, 0, 1);

        assertEquals(1000, tankA.getFluidAmount());
        assertEquals(1000, tankB.getFluidAmount());
        assertEquals(1, inv.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(0)));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    @Test
    void rollbackOnSplitFluidHandlerProxyNeverContaminatesInputTank() {
        FluidTank inputTank = new FluidTank(4000);
        FluidTank outputTank = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidHandlerProxy proxy = new FluidHandlerProxy(inputTank, outputTank);
        FluidTank dest = FluidSyncTestFixtures.partialFillTank(750);

        int moved = GTTransferUtils.transferFluids(proxy, dest, 1000);

        assertEquals(750, moved);
        assertEquals(0, inputTank.getFluidAmount());
        assertEquals(250, outputTank.getFluidAmount());
        assertEquals(750, dest.getFluidAmount());
    }

    @Test
    void rollbackNeverBypassesFilteredFluidHandlerFilter() {
        FilteredFluidHandler source = new FilteredFluidHandler(new FluidStack(water, 1000), 4000)
                .setFilter(f -> f != null && f.getFluid() == lava);
        FluidTank dest = FluidSyncTestFixtures.partialFillTank(750);

        int moved = GTTransferUtils.transferFluids(source, dest, 1000);

        assertEquals(750, moved);
        assertEquals(0, source.getFluidAmount());
        assertEquals(750, dest.getFluidAmount());
    }

    @Test
    void transferExactFluidStackWithLiveTankFluidReturnsTrueOnCompleteAndFalseOnRollback() {
        FluidTank sourceOk = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank destOk = new FluidTank(4000);

        assertTrue(GTTransferUtils.transferExactFluidStack(sourceOk, destOk, sourceOk.getFluid()));
        assertEquals(0, sourceOk.getFluidAmount());
        assertEquals(1000, destOk.getFluidAmount());

        FluidTank sourceFail = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank destZero = FluidSyncTestFixtures.partialFillTank(0);

        assertFalse(GTTransferUtils.transferExactFluidStack(sourceFail, destZero, sourceFail.getFluid()));
        assertEquals(1000, sourceFail.getFluidAmount());
        assertEquals(0, destZero.getFluidAmount());
    }

    @Test
    void transferFluidsAndExactCatchExternalFillThrowWithoutBlindRollback() {
        int[] rollbackCalls = { 0 };
        FluidTank source = new FluidTank(new FluidStack(water, 1000), 4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (doFill) rollbackCalls[0]++;
                return super.fill(r, doFill);
            }
        };
        FluidTank throwingDest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (doFill) throw new UnsupportedOperationException("broken external fill");
                return super.fill(r, false);
            }
        };

        assertEquals(0, GTTransferUtils.transferFluids(source, throwingDest, 500));
        assertFalse(GTTransferUtils.transferExactFluidStack(source, throwingDest, new FluidStack(water, 500)));
        assertEquals(0, rollbackCalls[0]);
        assertEquals(0, source.getFluidAmount());
    }

    private static ItemStackHandler rejectingOutputInventory() {
        return new ItemStackHandler(2) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (slot == 1 && !simulate) {
                    return stack;
                }
                return super.insertItem(slot, stack, simulate);
            }
        };
    }
}
