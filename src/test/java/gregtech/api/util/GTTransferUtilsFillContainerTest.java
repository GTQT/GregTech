package gregtech.api.util;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFillContainerTest {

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
    void unbreakableAndFinalBreakPlungersWorkAndZeroSpaceSkipsCleanly() {
        ItemStackHandler inUnbreakable = new ItemStackHandler(1);
        ItemStackHandler outUnbreakable = new ItemStackHandler(1);
        inUnbreakable.setStackInSlot(0, PlungerTestFixtures.plungerStack(64, 0, true));
        FluidTank tankA = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        GTTransferUtils.fillContainerFromInternalTank(tankA, inUnbreakable, outUnbreakable);
        assertEquals(0, tankA.getFluidAmount());
        assertTrue(inUnbreakable.getStackInSlot(0).isEmpty());
        assertEquals(0, outUnbreakable.getStackInSlot(0).getItemDamage());

        ItemStackHandler inFinal = new ItemStackHandler(1);
        ItemStackHandler outFinal = new ItemStackHandler(1);
        inFinal.setStackInSlot(0, PlungerTestFixtures.plungerStack(64, 64, false));
        outFinal.setStackInSlot(0, new ItemStack(Items.STICK, 64));
        FluidTank tankB = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        GTTransferUtils.fillContainerFromInternalTank(tankB, inFinal, outFinal);
        assertEquals(0, tankB.getFluidAmount());
        assertTrue(inFinal.getStackInSlot(0).isEmpty());
        assertEquals(64, outFinal.getStackInSlot(0).getCount());

        ItemStackHandler inBlocked = new ItemStackHandler(1);
        ItemStackHandler outBlocked = new ItemStackHandler(1);
        inBlocked.setStackInSlot(0, PlungerTestFixtures.plungerStack(64, 0, false));
        outBlocked.setStackInSlot(0, new ItemStack(Items.STICK, 64));
        FluidTank tankC = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        GTTransferUtils.fillContainerFromInternalTank(tankC, inBlocked, outBlocked);
        assertEquals(1000, tankC.getFluidAmount());
        assertEquals(0, inBlocked.getStackInSlot(0).getItemDamage());
    }

    @Test
    void partialRealDrainProducesValidPartiallyFilledCell() {
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = new ItemStackHandler(1);
        in.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(null, 1));
        FluidTank tank = PlungerTestFixtures.partialRealDrainTank(1000, 400);

        GTTransferUtils.fillContainerFromInternalTank(tank, in, out);

        assertEquals(600, tank.getFluidAmount());
        assertTrue(in.getStackInSlot(0).isEmpty());
        assertEquals(400, FluidSyncTestFixtures.fluidAmount(out.getStackInSlot(0), FluidRegistry.WATER));
    }

    @Test
    void wrongFluidOrNbtOnRealDrainRollsBackAndRestoresInput() {
        FluidTank wrongFluidTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000) {
            @Override
            public FluidStack drain(FluidStack resource, boolean doDrain) {
                if (!doDrain) return super.drain(resource, false);
                setFluid(null);
                return new FluidStack(FluidRegistry.LAVA, 1000);
            }
        };
        ItemStackHandler inA = new ItemStackHandler(1);
        ItemStackHandler outA = new ItemStackHandler(1);
        inA.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(wrongFluidTank, inA, outA);

        assertEquals(FluidRegistry.LAVA, wrongFluidTank.getFluid().getFluid());
        assertEquals(1000, wrongFluidTank.getFluidAmount());
        assertEquals(1, inA.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inA.getStackInSlot(0)));
        assertTrue(outA.getStackInSlot(0).isEmpty());

        NBTTagCompound tagA = new NBTTagCompound();
        tagA.setInteger("temp", 300);
        NBTTagCompound tagB = new NBTTagCompound();
        tagB.setInteger("temp", 900);
        FluidTank wrongNbtTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000, tagA), 4000) {
            @Override
            public FluidStack drain(FluidStack resource, boolean doDrain) {
                if (!doDrain) return super.drain(resource, false);
                setFluid(null);
                return new FluidStack(FluidRegistry.WATER, 1000, tagB);
            }
        };
        ItemStackHandler inB = new ItemStackHandler(1);
        ItemStackHandler outB = new ItemStackHandler(1);
        inB.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(null, 1));

        GTTransferUtils.fillContainerFromInternalTank(wrongNbtTank, inB, outB);

        assertEquals(900, wrongNbtTank.getFluid().tag.getInteger("temp"));
        assertEquals(1, inB.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inB.getStackInSlot(0)));
        assertTrue(outB.getStackInSlot(0).isEmpty());
    }

    @Test
    void realDrainExceptionRestoresInputWithoutFabricatingBucket() {
        FluidTank throwingTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000) {
            @Override
            public FluidStack drain(FluidStack resource, boolean doDrain) {
                if (doDrain) throw new IllegalStateException("drain boom");
                return super.drain(resource, false);
            }
        };
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(throwingTank, in, out);

        assertEquals(1000, throwingTank.getFluidAmount());
        assertEquals(1, in.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(in.getStackInSlot(0)));
        assertTrue(out.getStackInSlot(0).isEmpty());
    }

    @Test
    void stackedSixteenEmptyBucketsWithExtractOnlyTankLateExportRefusalPreservesRemainingStack() {
        FluidTank singleSlotTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        singleSlotTank.setCanFill(false);
        ItemStackHandler inOneSlot = new ItemStackHandler(1);
        inOneSlot.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        ItemStackHandler rejectOut = PlungerTestFixtures.rejectRealInsertHandler(1);

        GTTransferUtils.fillContainerFromInternalTank(singleSlotTank, inOneSlot, rejectOut);

        assertEquals(0, singleSlotTank.getFluidAmount());
        assertEquals(15, inOneSlot.getStackInSlot(0).getCount());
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
    void inputExtractMismatchAbortsBothDirectionsWithoutMutatingTank() {
        ItemStackHandler mismatchInFill = new ItemStackHandler(1) {
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (!simulate) {
                    setStackInSlot(slot, ItemStack.EMPTY);
                    return new ItemStack(Items.STICK);
                }
                return super.extractItem(slot, amount, true);
            }
        };
        mismatchInFill.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        ItemStackHandler outA = new ItemStackHandler(1);
        FluidTank tankA = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);

        GTTransferUtils.fillContainerFromInternalTank(tankA, mismatchInFill, outA);

        assertEquals(1000, tankA.getFluidAmount());
        assertEquals(Items.STICK, mismatchInFill.getStackInSlot(0).getItem());
        assertTrue(outA.getStackInSlot(0).isEmpty());

        ItemStackHandler mismatchInEmpty = new ItemStackHandler(1) {
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (!simulate) {
                    setStackInSlot(slot, ItemStack.EMPTY);
                    return new ItemStack(Items.STICK);
                }
                return super.extractItem(slot, amount, true);
            }
        };
        mismatchInEmpty.setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));
        ItemStackHandler outB = new ItemStackHandler(1);
        FluidTank tankB = new FluidTank(4000);

        GTTransferUtils.fillInternalTankFromFluidContainer(tankB, mismatchInEmpty, outB);

        assertEquals(0, tankB.getFluidAmount());
        assertEquals(Items.STICK, mismatchInEmpty.getStackInSlot(0).getItem());
        assertTrue(outB.getStackInSlot(0).isEmpty());
    }
}
