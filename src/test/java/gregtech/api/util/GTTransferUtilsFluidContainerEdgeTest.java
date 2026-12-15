package gregtech.api.util;

import gregtech.api.capability.impl.FluidHandlerProxy;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStackSimple;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFluidContainerEdgeTest {

    private static IModuleManager previousModuleManager;
    private static Item throwingContainerItem;
    private static boolean throwOnGetContainer;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        throwingContainerItem = FluidSyncTestFixtures.registerFluidHandlerItem(
                "test_throwing_get_container_item",
                s -> new FluidHandlerItemStackSimple.SwapEmpty(s, FluidSyncTestFixtures.bucketStack(null, 1), 1000) {
                    @Override
                    public ItemStack getContainer() {
                        if (throwOnGetContainer) {
                            throw new IllegalStateException("getContainer failed after real fill");
                        }
                        return super.getContainer();
                    }
                });
    }

    @AfterAll
    static void tearDown() {
        throwOnGetContainer = false;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static FluidTank triggerThrowOnFillTank(boolean canDrain) {
        FluidTank tank = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                int filled = super.fill(r, doFill);
                if (doFill && filled > 0) throwOnGetContainer = true;
                return filled;
            }
        };
        tank.setCanDrain(canDrain);
        return tank;
    }

    @Test
    void getContainerThrowingAfterRealFillRollsBackDrainableTank() {
        try {
            FluidTank tank = triggerThrowOnFillTank(true);
            ItemStackHandler inv = new ItemStackHandler(2);
            inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(throwingContainerItem, FluidRegistry.WATER, 1));

            throwOnGetContainer = false;
            GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);
            throwOnGetContainer = false;
            GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

            assertEquals(0, tank.getFluidAmount());
            assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
            assertTrue(inv.getStackInSlot(1).isEmpty());
        } finally {
            throwOnGetContainer = false;
        }
    }

    @Test
    void getContainerThrowingAfterRealFillConservesEmptyContainerOnNoDrainTank() {
        try {
            FluidTank tank = triggerThrowOnFillTank(false);
            ItemStackHandler inv = new ItemStackHandler(2);
            inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(throwingContainerItem, FluidRegistry.WATER, 1));

            throwOnGetContainer = false;
            GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);
            throwOnGetContainer = false;
            GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

            int totalContainers = inv.getStackInSlot(0).getCount() + inv.getStackInSlot(1).getCount();
            int remainingFluid = FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER) +
                    FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(1), FluidRegistry.WATER);
            assertEquals(1000, tank.getFluidAmount());
            assertEquals(1, totalContainers);
            assertEquals(0, remainingFluid);
        } finally {
            throwOnGetContainer = false;
        }
    }

    @Test
    void stackedCellsIntoNoDrainTankEmptiesAllThreeCellsCleanly() {
        FluidTank tank = new FluidTank(4000);
        tank.setCanDrain(false);
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(FluidRegistry.WATER, 3));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);
        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);
        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(3000, tank.getFluidAmount());
        assertTrue(inv.getStackInSlot(0).isEmpty());
        assertEquals(3, inv.getStackInSlot(1).getCount());
        assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(1)));
    }

    @Test
    void stateDependentNoDrainTankAbortsOnPostExtractResimWithoutLoss() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(FluidRegistry.WATER, 2));
        inv.setStackInSlot(1, FluidSyncTestFixtures.fluidCell(null, 1));
        FluidTank tank = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                int cap = inv.getStackInSlot(0).getCount() >= 2 ? 1000 : 400;
                return super.fill(new FluidStack(r, Math.min(r.amount, cap)), doFill);
            }
        };
        tank.setCanDrain(false);

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(0, tank.getFluidAmount());
        assertEquals(2000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
        assertEquals(2, inv.getStackInSlot(0).getCount());
        assertEquals(1, inv.getStackInSlot(1).getCount());
        assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(1)));
    }

    @Test
    void proxyPartialFillWithAllOrNothingBucketRollsBackWithoutLoss() {
        FluidTank inputTank = FluidSyncTestFixtures.partialFillTank(400);
        FluidTank outputTank = new FluidTank(4000);
        FluidHandlerProxy proxy = new FluidHandlerProxy(inputTank, outputTank);
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(proxy, inv, 0, 1);

        assertEquals(0, inputTank.getFluidAmount());
        assertEquals(0, outputTank.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    @Test
    void multiTankRollbackNeverDrainsUntouchedDrainableTankA() {
        FluidTank tankA = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 1000);
        tankA.setCanDrain(true);
        FluidTank tankB = new FluidTank(1000);
        tankB.setCanDrain(false);
        FluidTankList list = new FluidTankList(true, tankA, tankB);
        ItemStackHandler inv = new ItemStackHandler(2) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return slot == 1 && !simulate ? stack : super.insertItem(slot, stack, simulate);
            }
        };
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(list, inv, 0, 1);

        assertEquals(1000, tankA.getFluidAmount());
        assertEquals(1000, tankB.getFluidAmount());
        assertEquals(1, inv.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(0)));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }
}
