package gregtech.api.util;

import gregtech.api.capability.impl.FilteredFluidHandler;
import gregtech.api.capability.impl.FluidHandlerProxy;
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

class GTTransferUtilsContainerBoundaryControlTest {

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
    void extractOnlyReservoirControlFillsBucketCleanly() {
        FluidTank reservoir = new FluidTank(new FluidStack(FluidRegistry.WATER, 4000), 4000) {
            @Override public int fillInternal(FluidStack resource, boolean doFill) { return 0; }
            @Override public boolean canFillFluidType(FluidStack fluid) { return false; }
        };
        reservoir.setCanFill(false);
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(reservoir, in, out);

        assertEquals(3000, reservoir.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(out.getStackInSlot(0), FluidRegistry.WATER));
    }

    @Test
    void fluidHandlerProxySeparationNeverContaminatesInputOnFillRollback() {
        FluidTank proxyInput = new FluidTank(4000);
        FluidTank partialOut = PlungerTestFixtures.partialRealDrainTank(1000, 400);
        FluidHandlerProxy proxyPartial = new FluidHandlerProxy(proxyInput, partialOut);
        ItemStackHandler inA = new ItemStackHandler(1);
        ItemStackHandler outA = new ItemStackHandler(1);
        inA.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(proxyPartial, inA, outA);

        assertEquals(0, proxyInput.getFluidAmount());
        assertEquals(1000, partialOut.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(inA.getStackInSlot(0)));
        assertTrue(outA.getStackInSlot(0).isEmpty());

        FluidTank noFillOut = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        noFillOut.setCanFill(false);
        FluidHandlerProxy proxyNoFill = new FluidHandlerProxy(proxyInput, noFillOut);
        ItemStackHandler inB = new ItemStackHandler(1);
        inB.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(proxyNoFill, inB, irreversibleRejectExport(1));

        assertEquals(0, proxyInput.getFluidAmount());
        assertEquals(0, noFillOut.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inB.getStackInSlot(0), FluidRegistry.WATER));
    }

    @Test
    void filteredFluidHandlerRollbackNeverUnwrapsFilter() {
        FilteredFluidHandler filteredPartial = new FilteredFluidHandler(
                new FluidStack(FluidRegistry.WATER, 1000), 4000) {
            @Override
            public FluidStack drainInternal(int maxDrain, boolean doDrain) {
                return doDrain ? super.drainInternal(Math.min(maxDrain, 400), true) :
                        super.drainInternal(maxDrain, false);
            }
        };
        filteredPartial.setFilter(f -> f != null && f.getFluid() == FluidRegistry.LAVA);
        ItemStackHandler inA = new ItemStackHandler(1);
        ItemStackHandler outA = new ItemStackHandler(1);
        inA.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(filteredPartial, inA, outA);

        assertEquals(600, filteredPartial.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(inA.getStackInSlot(0)));
        assertTrue(outA.getStackInSlot(0).isEmpty());

        FilteredFluidHandler filteredReject = new FilteredFluidHandler(new FluidStack(FluidRegistry.WATER, 1000), 4000)
                .setFilter(f -> f != null && f.getFluid() == FluidRegistry.LAVA);
        ItemStackHandler inB = new ItemStackHandler(1);
        inB.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(filteredReject, inB, irreversibleRejectExport(1));

        assertEquals(0, filteredReject.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inB.getStackInSlot(0), FluidRegistry.WATER));
    }

    private static IItemHandlerModifiable irreversibleRejectExport(int slots) {
        return new ItemHandlerList(
                new ItemHandlerProxy(PlungerTestFixtures.rejectRealInsertHandler(slots), new ItemStackHandler(0)));
    }
}
