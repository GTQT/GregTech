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
        FluidTank proxyOutput = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        FluidHandlerProxy proxy = new FluidHandlerProxy(proxyInput, proxyOutput);
        ItemStackHandler inA = new ItemStackHandler(1);
        inA.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(proxy, inA, irreversibleRejectExport(1));

        assertEquals(0, proxyInput.getFluidAmount());
        assertEquals(1000, proxyOutput.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(inA.getStackInSlot(0)));

        proxyOutput.setCanFill(false);
        ItemStackHandler inB = new ItemStackHandler(1);
        inB.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(proxy, inB, irreversibleRejectExport(1));

        assertEquals(0, proxyInput.getFluidAmount());
        assertEquals(0, proxyOutput.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inB.getStackInSlot(0), FluidRegistry.WATER));
    }

    @Test
    void filteredFluidHandlerRollbackNeverUnwrapsFilter() {
        FilteredFluidHandler filtered = new FilteredFluidHandler(new FluidStack(FluidRegistry.WATER, 1000), 4000)
                .setFilter(f -> f != null && f.getFluid() == FluidRegistry.LAVA);
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(filtered, in, irreversibleRejectExport(1));

        assertEquals(0, filtered.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(in.getStackInSlot(0), FluidRegistry.WATER));
    }

    private static IItemHandlerModifiable irreversibleRejectExport(int slots) {
        return new ItemHandlerList(
                new ItemHandlerProxy(PlungerTestFixtures.rejectRealInsertHandler(slots), new ItemStackHandler(0)));
    }
}
