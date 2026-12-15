package gregtech.api.util;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFillContainerIrreversibleTest {

    private static IModuleManager previousModuleManager;
    private static Capability<IFluidHandlerItem> previousItemFluidCap;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDown() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void stackedSixteenBucketsWithPartialRollbackTankAndReversibleRejectConservesAll() {
        FluidTank partialRollbackTank = FluidSyncTestFixtures.partialFillTank(400);
        partialRollbackTank.setFluid(new FluidStack(FluidRegistry.WATER, 1000));
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        ItemStackHandler rejectOut = PlungerTestFixtures.rejectRealInsertHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(partialRollbackTank, in, rejectOut);

        assertEquals(1000, partialRollbackTank.getFluidAmount());
        assertEquals(16, in.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(in.getStackInSlot(0)));
        assertTrue(rejectOut.getStackInSlot(0).isEmpty());
    }

    @Test
    void stackedSixteenBucketsWithExtractOnlyZeroDrainAndIrreversibleProxyAbortsCleanly() {
        FluidTank zeroDrainTank = PlungerTestFixtures.partialRealDrainTank(1000, 0);
        zeroDrainTank.setCanFill(false);
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        ItemStackHandler insertOnlyBacking = new ItemStackHandler(1);
        IItemHandlerModifiable irreversibleExport = new ItemHandlerList(
                new ItemHandlerProxy(insertOnlyBacking, new ItemStackHandler(0)));

        GTTransferUtils.fillContainerFromInternalTank(zeroDrainTank, in, irreversibleExport);

        assertEquals(1000, zeroDrainTank.getFluidAmount());
        assertEquals(16, in.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(in.getStackInSlot(0)));
        assertTrue(insertOnlyBacking.getStackInSlot(0).isEmpty());
    }

    @Test
    void reversibleExportRefusesWholeBucketOnlyTankBeforeDraining() {
        FluidTank wholeBucketTank = wholeBucketOnlyTank();
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        ItemStackHandler rejectOut = PlungerTestFixtures.rejectRealInsertHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(wholeBucketTank, in, rejectOut);

        assertEquals(1000, wholeBucketTank.getFluidAmount());
        assertEquals(1, in.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(in.getStackInSlot(0)));
        assertTrue(rejectOut.getStackInSlot(0).isEmpty());
    }

    @Test
    void irreversibleExportPartialRollbackReDrainsWhenAllowedOrPreservesBucketWhenRefused() {
        FluidTank redrainableTank = FluidSyncTestFixtures.partialFillTank(400);
        redrainableTank.setFluid(new FluidStack(FluidRegistry.WATER, 1000));
        ItemStackHandler inA = new ItemStackHandler(1);
        inA.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        IItemHandlerModifiable irreversibleRejectA = new ItemHandlerList(
                new ItemHandlerProxy(PlungerTestFixtures.rejectRealInsertHandler(1), new ItemStackHandler(0)));

        GTTransferUtils.fillContainerFromInternalTank(redrainableTank, inA, irreversibleRejectA);

        assertEquals(0, redrainableTank.getFluidAmount());
        assertEquals(1, inA.getStackInSlot(0).getCount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inA.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(irreversibleRejectA.getStackInSlot(0).isEmpty());

        FluidTank wholeBucketTank = wholeBucketOnlyTank();
        ItemStackHandler inB = new ItemStackHandler(1);
        inB.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        IItemHandlerModifiable irreversibleRejectB = new ItemHandlerList(
                new ItemHandlerProxy(PlungerTestFixtures.rejectRealInsertHandler(1), new ItemStackHandler(0)));

        GTTransferUtils.fillContainerFromInternalTank(wholeBucketTank, inB, irreversibleRejectB);

        assertEquals(400, wholeBucketTank.getFluidAmount());
        assertEquals(1, inB.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inB.getStackInSlot(0)));
        assertTrue(irreversibleRejectB.getStackInSlot(0).isEmpty());
    }

    private static FluidTank wholeBucketOnlyTank() {
        return new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000) {
            @Override
            public int fill(FluidStack resource, boolean doFill) {
                if (resource == null) return 0;
                return doFill ? super.fill(new FluidStack(resource, Math.min(resource.amount, 400)), true) :
                        super.fill(resource, false);
            }

            @Override
            public FluidStack drainInternal(int maxDrain, boolean doDrain) {
                return maxDrain < 1000 ? null : super.drainInternal(maxDrain, doDrain);
            }
        };
    }
}
