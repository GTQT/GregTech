package gregtech.api.util;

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
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFillContainerRecoveryTest {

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
    void singleSlotExtractOnlyLateExportRefusalConservesAllSixteenBucketsAndFluid() {
        FluidTank singleSlotTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        singleSlotTank.setCanFill(false);
        ItemStackHandler inOneSlot = new ItemStackHandler(1);
        inOneSlot.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        ItemStackHandler rejectOut = PlungerTestFixtures.rejectRealInsertHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(singleSlotTank, inOneSlot, rejectOut);

        assertEquals(1000, singleSlotTank.getFluidAmount());
        assertEquals(16, inOneSlot.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inOneSlot.getStackInSlot(0)));
        assertTrue(rejectOut.getStackInSlot(0).isEmpty());

        FluidTank multiSlotTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        multiSlotTank.setCanFill(false);
        ItemStackHandler inFourSlot = new ItemStackHandler(4);
        inFourSlot.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        ItemStackHandler rejectOut4 = PlungerTestFixtures.rejectRealInsertHandler(4);

        GTTransferUtils.fillContainerFromInternalTank(multiSlotTank, inFourSlot, rejectOut4);

        assertEquals(0, multiSlotTank.getFluidAmount());
        assertEquals(15, inFourSlot.getStackInSlot(0).getCount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inFourSlot.getStackInSlot(1), FluidRegistry.WATER));
        assertTrue(rejectOut4.getStackInSlot(0).isEmpty());
    }

    @Test
    void extractOnlyPreDeliverUndoesExportOnEmptyAndThrowingDrain() {
        FluidTank emptyDrainTank = PlungerTestFixtures.partialRealDrainTank(1000, 0);
        emptyDrainTank.setCanFill(false);
        ItemStackHandler inA = new ItemStackHandler(1);
        inA.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        ItemStackHandler outA = new ItemStackHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(emptyDrainTank, inA, outA);

        assertEquals(1000, emptyDrainTank.getFluidAmount());
        assertEquals(16, inA.getStackInSlot(0).getCount());
        assertTrue(outA.getStackInSlot(0).isEmpty());

        FluidTank throwDrainTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000) {
            @Override
            public FluidStack drain(FluidStack resource, boolean doDrain) {
                if (doDrain) throw new IllegalStateException("extract-only drain failed");
                return super.drain(resource, false);
            }
        };
        throwDrainTank.setCanFill(false);
        ItemStackHandler inB = new ItemStackHandler(1);
        inB.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        ItemStackHandler outB = new ItemStackHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(throwDrainTank, inB, outB);

        assertEquals(1000, throwDrainTank.getFluidAmount());
        assertEquals(16, inB.getStackInSlot(0).getCount());
        assertTrue(outB.getStackInSlot(0).isEmpty());
    }

    @Test
    void partialRealRollbackOnAllOrNothingBucketReDrainsAndConservesFullBucket() {
        FluidTank partialRollbackTank = FluidSyncTestFixtures.partialFillTank(400);
        partialRollbackTank.setFluid(new FluidStack(FluidRegistry.WATER, 1000));
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        ItemStackHandler rejectOut = PlungerTestFixtures.rejectRealInsertHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(partialRollbackTank, in, rejectOut);

        assertEquals(0, partialRollbackTank.getFluidAmount());
        assertEquals(1, in.getStackInSlot(0).getCount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(in.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(rejectOut.getStackInSlot(0).isEmpty());
    }

    @Test
    void coalJetpackFillAndTopUpPreservesLiveCapabilityAndPersistedNbt() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.coalJetpackStack());

        GTTransferUtils.fillContainerFromInternalTank(tank, in, out);

        assertEquals(0, tank.getFluidAmount());
        ItemStack filled = out.getStackInSlot(0);
        CoalJetpack.State liveA = assertInstanceOf(CoalJetpack.State.class, FluidUtil.getFluidHandler(filled));
        assertEquals(1000, liveA.getTankProperties()[0].getContents().amount);
        liveA.save();
        assertEquals(1000, liveA.getTankProperties()[0].getContents().amount);
        assertEquals(1000, FluidStack.loadFluidStackFromNBT(
                filled.getTagCompound().getCompoundTag("WaterTank")).amount);

        ItemStack halfFilled = PlungerTestFixtures.coalJetpackStack();
        FluidUtil.getFluidHandler(halfFilled).fill(new FluidStack(FluidRegistry.WATER, 5000), true);
        FluidTank topUpTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        ItemStackHandler inTop = new ItemStackHandler(1);
        ItemStackHandler outTop = new ItemStackHandler(1);
        inTop.setStackInSlot(0, halfFilled);

        GTTransferUtils.fillContainerFromInternalTank(topUpTank, inTop, outTop);

        assertEquals(0, topUpTank.getFluidAmount());
        ItemStack toppedUp = outTop.getStackInSlot(0);
        CoalJetpack.State liveB = assertInstanceOf(CoalJetpack.State.class, FluidUtil.getFluidHandler(toppedUp));
        assertEquals(6000, liveB.getTankProperties()[0].getContents().amount);
        liveB.save();
        assertEquals(6000, liveB.getTankProperties()[0].getContents().amount);
        assertEquals(6000, FluidStack.loadFluidStackFromNBT(
                toppedUp.getTagCompound().getCompoundTag("WaterTank")).amount);
    }
}
