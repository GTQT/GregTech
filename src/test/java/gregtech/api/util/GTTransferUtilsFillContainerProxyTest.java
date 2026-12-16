package gregtech.api.util;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.modules.IModuleManager;
import gregtech.common.items.armor.CoalJetpack;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFillContainerProxyTest {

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
    void coalJetpackExtractOnlyProxyRestorePreservesLiveStateAndRefill() {
        ItemStackHandler backingZeroDrain = new ItemStackHandler(1);
        backingZeroDrain.setStackInSlot(0, halfFilledJetpack(5000));
        IItemHandlerModifiable importProxyZero = new ItemHandlerList(
                new ItemHandlerProxy(new ItemStackHandler(0), backingZeroDrain));
        FluidTank zeroDrainTank = PlungerTestFixtures.partialRealDrainTank(1000, 0);
        ItemStackHandler outZero = new ItemStackHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(zeroDrainTank, importProxyZero, outZero);

        assertEquals(1000, zeroDrainTank.getFluidAmount());
        assertTrue(outZero.getStackInSlot(0).isEmpty());
        assertJetpackWater(backingZeroDrain.getStackInSlot(0), 5000);

        FluidTank refillTankZero = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        GTTransferUtils.fillContainerFromInternalTank(refillTankZero, importProxyZero, outZero);

        assertEquals(0, refillTankZero.getFluidAmount());
        assertTrue(backingZeroDrain.getStackInSlot(0).isEmpty());
        assertJetpackWater(outZero.getStackInSlot(0), 6000);

        ItemStackHandler backingRefusal = new ItemStackHandler(1);
        backingRefusal.setStackInSlot(0, halfFilledJetpack(5000));
        IItemHandlerModifiable importProxyRefusal = new ItemHandlerList(
                new ItemHandlerProxy(new ItemStackHandler(0), backingRefusal));
        FluidTank tankRefusal = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        ItemStackHandler rejectOut = PlungerTestFixtures.rejectRealInsertHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(tankRefusal, importProxyRefusal, rejectOut);

        assertEquals(1000, tankRefusal.getFluidAmount());
        assertTrue(rejectOut.getStackInSlot(0).isEmpty());
        assertJetpackWater(backingRefusal.getStackInSlot(0), 5000);

        ItemStackHandler acceptOut = new ItemStackHandler(1);
        GTTransferUtils.fillContainerFromInternalTank(tankRefusal, importProxyRefusal, acceptOut);

        assertEquals(0, tankRefusal.getFluidAmount());
        assertTrue(backingRefusal.getStackInSlot(0).isEmpty());
        assertJetpackWater(acceptOut.getStackInSlot(0), 6000);
    }

    @Test
    void unrelatedProxyInImportListDoesNotBlockSameItemRestrictedSlotRestore() {
        GTItemStackHandler gtImport = new GTItemStackHandler(null, 2);
        gtImport.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        gtImport.setStackInSlot(1, PlungerTestFixtures.emptyBucket16(16));
        gtImport.setAllowSameItemInsert(false);
        ItemStackHandler unrelatedProxyBacking = new ItemStackHandler(1);
        IItemHandlerModifiable importList = new ItemHandlerList(
                gtImport, new ItemHandlerProxy(new ItemStackHandler(0), unrelatedProxyBacking));
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        ItemStackHandler rejectOut = PlungerTestFixtures.rejectRealInsertHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(tank, importList, rejectOut);

        assertEquals(1000, tank.getFluidAmount());
        assertEquals(16, gtImport.getStackInSlot(0).getCount());
        assertEquals(16, gtImport.getStackInSlot(1).getCount());
        assertNull(FluidUtil.getFluidContained(gtImport.getStackInSlot(0)));
        assertNull(FluidUtil.getFluidContained(gtImport.getStackInSlot(1)));
        assertTrue(unrelatedProxyBacking.getStackInSlot(0).isEmpty());
        assertTrue(rejectOut.getStackInSlot(0).isEmpty());
    }

    @Test
    void unrelatedProxyInImportListDoesNotBlockOrdinarySlotIrreversibleFill() {
        assertOrdinarySlotWithUnrelatedProxySucceeds(true);
        assertOrdinarySlotWithUnrelatedProxySucceeds(false);
    }

    private static void assertOrdinarySlotWithUnrelatedProxySucceeds(boolean proxyFirst) {
        ItemStackHandler ordinary = new ItemStackHandler(1);
        ordinary.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        ItemHandlerProxy unrelatedProxy = new ItemHandlerProxy(new ItemStackHandler(0), new ItemStackHandler(1));
        IItemHandlerModifiable importList = proxyFirst ?
                new ItemHandlerList(unrelatedProxy, ordinary) : new ItemHandlerList(ordinary, unrelatedProxy);
        ItemStackHandler exportBacking = new ItemStackHandler(1);
        IItemHandlerModifiable irreversibleExport = new ItemHandlerList(
                new ItemHandlerProxy(exportBacking, new ItemStackHandler(0)));
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);

        GTTransferUtils.fillContainerFromInternalTank(tank, importList, irreversibleExport);

        assertEquals(0, tank.getFluidAmount());
        assertTrue(ordinary.getStackInSlot(0).isEmpty());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(exportBacking.getStackInSlot(0), FluidRegistry.WATER));
    }

    private static ItemStack halfFilledJetpack(int waterMb) {
        ItemStack jetpack = PlungerTestFixtures.coalJetpackStack();
        FluidUtil.getFluidHandler(jetpack).fill(new FluidStack(FluidRegistry.WATER, waterMb), true);
        return jetpack;
    }

    private static void assertJetpackWater(ItemStack stack, int expectedMb) {
        CoalJetpack.State state = assertInstanceOf(CoalJetpack.State.class, FluidUtil.getFluidHandler(stack));
        assertEquals(expectedMb, state.getTankProperties()[0].getContents().amount);
        state.save();
        assertEquals(expectedMb, state.getTankProperties()[0].getContents().amount);
        assertEquals(expectedMb, FluidStack.loadFluidStackFromNBT(
                stack.getTagCompound().getCompoundTag("WaterTank")).amount);
    }
}
