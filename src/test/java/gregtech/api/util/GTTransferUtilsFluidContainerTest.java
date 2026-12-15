package gregtech.api.util;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFluidContainerTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void normalWaterBucketFillsTankAndOutputsEmptyBucket() {
        FluidTank tank = new FluidTank(4000);
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(1000, tank.getFluidAmount());
        assertTrue(inv.getStackInSlot(0).isEmpty());
        assertEquals(1, inv.getStackInSlot(1).getCount());
        assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(1)));
    }

    @Test
    void realEmptyFailureAfterSimPreservesInputContainer() {
        int[] simCalls = { 0 };
        FluidTank tank = new FluidTank(4000) {
            @Override
            public int fill(FluidStack resource, boolean doFill) {
                if (!doFill) {
                    simCalls[0]++;
                    return simCalls[0] == 1 ? super.fill(resource, false) : 0;
                }
                return super.fill(resource, true);
            }
        };
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(0, tank.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    @Test
    void zeroActualFillDespiteForgeSuccessPreservesInputContainer() {
        FluidTank tank = new FluidTank(4000) {
            @Override
            public int fill(FluidStack resource, boolean doFill) {
                return doFill ? 0 : super.fill(resource, false);
            }
        };
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(0, tank.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    @Test
    void partiallyDrainableContainerPreservesRemainingNbtAndFluid() {
        FluidTank tank = new FluidTank(400);
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(400, tank.getFluidAmount());
        assertTrue(inv.getStackInSlot(0).isEmpty());
        assertEquals(600, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(1), FluidRegistry.WATER));
    }

    @Test
    void partialRealFillOnDrainableCellConservesRemainingFluidInOutput() {
        FluidTank tank = FluidSyncTestFixtures.partialFillTank(400);
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(400, tank.getFluidAmount());
        assertTrue(inv.getStackInSlot(0).isEmpty());
        assertEquals(600, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(1), FluidRegistry.WATER));
    }

    @Test
    void outputSlotRefusingOnSimLeavesTankAndInputUntouched() {
        FluidTank tank = new FluidTank(4000);
        ItemStackHandler inv = new ItemStackHandler(2) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return slot == 1 ? stack : super.insertItem(slot, stack, simulate);
            }
        };
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(0, tank.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    @Test
    void outputSlotRefusingOnRealInsertRollsBackFluidAndPreservesInput() {
        FluidTank tank = new FluidTank(4000);
        ItemStackHandler inv = new ItemStackHandler(2) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (slot == 1 && !simulate) {
                    return stack;
                }
                return super.insertItem(slot, stack, simulate);
            }
        };
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(0, tank.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    @Test
    void partialRealFillOnAllOrNothingBucketRollsBackTankAndPreservesBucket() {
        FluidTank tank = FluidSyncTestFixtures.partialFillTank(400);
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(0, tank.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }
}
