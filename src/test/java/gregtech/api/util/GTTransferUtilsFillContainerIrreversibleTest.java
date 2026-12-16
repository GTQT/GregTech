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
    void extractOnlyImportProxyAndIrreversibleExportPreservesAllSixteenBuckets() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        ItemStackHandler extractOnly16Buckets = new ItemStackHandler(1);
        extractOnly16Buckets.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        IItemHandlerModifiable importProxy = new ItemHandlerList(
                new ItemHandlerProxy(new ItemStackHandler(0), extractOnly16Buckets));
        ItemStackHandler insertOnlyExport = new ItemStackHandler(1);
        IItemHandlerModifiable exportProxy = new ItemHandlerList(
                new ItemHandlerProxy(insertOnlyExport, new ItemStackHandler(0)));

        for (int i = 0; i < 16; i++) {
            GTTransferUtils.fillContainerFromInternalTank(tank, importProxy, exportProxy);
        }

        assertEquals(1000, tank.getFluidAmount());
        assertEquals(16, extractOnly16Buckets.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(extractOnly16Buckets.getStackInSlot(0)));
        assertTrue(insertOnlyExport.getStackInSlot(0).isEmpty());
    }

    @Test
    void irreversibleExportSettlesCompleteBucketBeforePartialFluidRollback() {
        FluidTank wholeBucketTank = wholeBucketOnlyTank();
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        IItemHandlerModifiable irreversibleReject = new ItemHandlerList(
                new ItemHandlerProxy(PlungerTestFixtures.rejectRealInsertHandler(1), new ItemStackHandler(0)));

        GTTransferUtils.fillContainerFromInternalTank(wholeBucketTank, in, irreversibleReject);

        assertEquals(0, wholeBucketTank.getFluidAmount());
        assertEquals(1, in.getStackInSlot(0).getCount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(in.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(irreversibleReject.getStackInSlot(0).isEmpty());

        FluidTank wholeBucketTankRev = wholeBucketOnlyTank();
        ItemStackHandler inRev = new ItemStackHandler(1);
        inRev.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        ItemStackHandler rejectOutRev = PlungerTestFixtures.rejectRealInsertHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(wholeBucketTankRev, inRev, rejectOutRev);

        assertEquals(1000, wholeBucketTankRev.getFluidAmount());
        assertEquals(1, inRev.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inRev.getStackInSlot(0)));
        assertTrue(rejectOutRev.getStackInSlot(0).isEmpty());
    }

    @Test
    void irreversibleFirstExportSlotDoesNotMaskUsableReversibleLaterSlot() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        ItemStackHandler insertOnlySlot0 = new ItemStackHandler(1);
        ItemStackHandler reversibleSlot1 = new ItemStackHandler(1);
        IItemHandlerModifiable mixedExport = new ItemHandlerList(
                new ItemHandlerProxy(insertOnlySlot0, new ItemStackHandler(0)), reversibleSlot1);

        GTTransferUtils.fillContainerFromInternalTank(tank, in, mixedExport);

        assertEquals(0, tank.getFluidAmount());
        assertEquals(15, in.getStackInSlot(0).getCount());
        assertTrue(insertOnlySlot0.getStackInSlot(0).isEmpty());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(reversibleSlot1.getStackInSlot(0), FluidRegistry.WATER));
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
