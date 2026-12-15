package gregtech.api.util;

import gregtech.api.capability.impl.FilteredFluidHandler;
import gregtech.api.capability.impl.FluidHandlerProxy;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumTank;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.PlungerTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class GTTransferUtilsMteContainerControlTest {

    private static Capability<IFluidHandlerItem> previousItemFluidCap;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDown() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
    }

    @Test
    void quantumTankActiveVoidingFullOneMbFreeAndLockedWrongFluid() {
        MetaTileEntityQuantumTank fullTank = configuredQuantumTank(4000, 4000, true, false);
        fullTank.getImportItems().setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));
        fullTank.fillInternalTankFromFluidContainer();
        assertEquals(4000, fullTank.getTypeValue().getFluidAmount());
        assertTrue(fullTank.getImportItems().getStackInSlot(0).isEmpty());
        assertEquals(1, fullTank.getExportItems().getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(fullTank.getExportItems().getStackInSlot(0)));

        MetaTileEntityQuantumTank oneMbFreeTank = configuredQuantumTank(4000, 3999, true, false);
        oneMbFreeTank.getImportItems().setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));
        oneMbFreeTank.fillInternalTankFromFluidContainer();
        assertEquals(4000, oneMbFreeTank.getTypeValue().getFluidAmount());
        assertTrue(oneMbFreeTank.getImportItems().getStackInSlot(0).isEmpty());
        assertEquals(1, oneMbFreeTank.getExportItems().getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(oneMbFreeTank.getExportItems().getStackInSlot(0)));

        MetaTileEntityQuantumTank lockedTank = configuredQuantumTank(4000, 1000, true, true);
        lockedTank.getImportItems().setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.LAVA));
        lockedTank.fillInternalTankFromFluidContainer();
        assertEquals(1000, lockedTank.getTypeValue().getFluidAmount());
        assertEquals(FluidRegistry.WATER, lockedTank.getTypeValue().getFluid().getFluid());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(lockedTank.getImportItems().getStackInSlot(0),
                FluidRegistry.LAVA));
        assertTrue(lockedTank.getExportItems().getStackInSlot(0).isEmpty());
    }

    @Test
    void quantumTankActiveVoidingLateExportRefusalNeverDrainsPreExistingStock() {
        MetaTileEntityQuantumTank fullVoid = configuredQuantumTank(4000, 4000, true, false);
        ItemStackHandler inFull = new ItemStackHandler(1);
        inFull.setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));
        GTTransferUtils.fillInternalTankFromFluidContainer(
                (IFluidHandler) fullVoid.getTypeValue(),
                inFull, PlungerTestFixtures.rejectRealInsertHandler(1));
        assertEquals(4000, fullVoid.getTypeValue().getFluidAmount());
        assertEquals(1, inFull.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inFull.getStackInSlot(0)));

        MetaTileEntityQuantumTank oneMbVoid = configuredQuantumTank(4000, 3999, true, false);
        ItemStackHandler inOneMb = new ItemStackHandler(1);
        inOneMb.setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));
        GTTransferUtils.fillInternalTankFromFluidContainer(
                (IFluidHandler) oneMbVoid.getTypeValue(),
                inOneMb, PlungerTestFixtures.rejectRealInsertHandler(1));
        assertEquals(4000, oneMbVoid.getTypeValue().getFluidAmount());
        assertEquals(1, inOneMb.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inOneMb.getStackInSlot(0)));
    }

    @Test
    void fourByFourMultiSlotPreservesMergeFirstThenEmptySlotOrder() {
        FluidTank tank = new FluidTank(16000);
        ItemStackHandler in = new ItemStackHandler(4);
        ItemStackHandler out = new ItemStackHandler(4);
        out.setStackInSlot(3, PlungerTestFixtures.emptyBucket16(15));
        in.setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, in, out);

        assertEquals(1000, tank.getFluidAmount());
        assertTrue(out.getStackInSlot(0).isEmpty());
        assertEquals(16, out.getStackInSlot(3).getCount());

        out.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        in.setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));
        GTTransferUtils.fillInternalTankFromFluidContainer(tank, in, out);

        assertEquals(2000, tank.getFluidAmount());
        assertEquals(16, out.getStackInSlot(0).getCount());
        assertEquals(1, out.getStackInSlot(1).getCount());

        out.setStackInSlot(1, PlungerTestFixtures.emptyBucket16(16));
        out.setStackInSlot(2, PlungerTestFixtures.emptyBucket16(16));
        in.setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));
        GTTransferUtils.fillInternalTankFromFluidContainer(tank, in, out);

        assertEquals(2000, tank.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(in.getStackInSlot(0), FluidRegistry.WATER));
    }

    @Test
    void legacyResidualAbsorptionOnRealDrainTrustsReturnedFluidStack() {
        int[] legacyResidual = { 1000 };
        FluidTank residualTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 4000), 4000) {
            @Override
            public FluidStack drainInternal(int maxDrain, boolean doDrain) {
                FluidStack drained = super.drainInternal(maxDrain, doDrain);
                if (doDrain && drained != null && drained.amount > 0 && legacyResidual[0] > 0) {
                    int add = Math.min(legacyResidual[0], getCapacity() - getFluidAmount());
                    legacyResidual[0] -= add;
                    super.fillInternal(new FluidStack(FluidRegistry.WATER, add), true);
                }
                return drained;
            }
        };
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));

        GTTransferUtils.fillContainerFromInternalTank(new FluidTankList(false, residualTank), in, out);

        assertEquals(4000, residualTank.getFluidAmount());
        assertEquals(0, legacyResidual[0]);
        assertTrue(in.getStackInSlot(0).isEmpty());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(out.getStackInSlot(0), FluidRegistry.WATER));
    }

    @Test
    void reservoirProxyAndFilteredHandlerControlsPreserveBoundaries() {
        FluidTank reservoir = new FluidTank(new FluidStack(FluidRegistry.WATER, 4000), 4000) {
            @Override public int fillInternal(FluidStack resource, boolean doFill) { return 0; }
            @Override public boolean canFillFluidType(FluidStack fluid) { return false; }
        };
        reservoir.setCanFill(false);
        ItemStackHandler inRes = new ItemStackHandler(1);
        ItemStackHandler outRes = new ItemStackHandler(1);
        inRes.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        GTTransferUtils.fillContainerFromInternalTank(reservoir, inRes, outRes);
        assertEquals(3000, reservoir.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(outRes.getStackInSlot(0), FluidRegistry.WATER));

        FluidTank proxyInput = new FluidTank(4000);
        FluidTank proxyOutput = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        FluidHandlerProxy proxyFillableOut = new FluidHandlerProxy(proxyInput, proxyOutput);
        ItemStackHandler inProxyA = new ItemStackHandler(1);
        inProxyA.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        GTTransferUtils.fillContainerFromInternalTank(proxyFillableOut, inProxyA,
                PlungerTestFixtures.rejectRealInsertHandler(1));
        assertEquals(0, proxyInput.getFluidAmount());
        assertEquals(1000, proxyOutput.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(inProxyA.getStackInSlot(0)));

        proxyOutput.setCanFill(false);
        ItemStackHandler inProxyB = new ItemStackHandler(1);
        inProxyB.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        GTTransferUtils.fillContainerFromInternalTank(proxyFillableOut, inProxyB,
                PlungerTestFixtures.rejectRealInsertHandler(1));
        assertEquals(0, proxyInput.getFluidAmount());
        assertEquals(0, proxyOutput.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inProxyB.getStackInSlot(0), FluidRegistry.WATER));

        FilteredFluidHandler filtered = new FilteredFluidHandler(new FluidStack(FluidRegistry.WATER, 1000), 4000)
                .setFilter(f -> f != null && f.getFluid() == FluidRegistry.LAVA);
        ItemStackHandler inFilt = new ItemStackHandler(1);
        inFilt.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        GTTransferUtils.fillContainerFromInternalTank(filtered, inFilt, PlungerTestFixtures.rejectRealInsertHandler(1));
        assertEquals(0, filtered.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inFilt.getStackInSlot(0), FluidRegistry.WATER));
    }

    private static MetaTileEntityQuantumTank configuredQuantumTank(int capacity, int storedWater,
                                                                   boolean voiding, boolean locked) {
        MetaTileEntityQuantumTank tank = new MetaTileEntityQuantumTank(
                new ResourceLocation("gregtech", "test_qtank_control"), 1, capacity);
        if (storedWater > 0) {
            tank.getTypeValue().fill(new FluidStack(FluidRegistry.WATER, storedWater), true);
        }
        NBTTagCompound tag = tank.writeToNBT(new NBTTagCompound());
        tag.setBoolean("IsVoiding", voiding);
        tag.setBoolean("IsLocked", locked);
        if (locked) {
            tag.setTag("LockedFluid", new FluidStack(FluidRegistry.WATER, 1).writeToNBT(new NBTTagCompound()));
        }
        tank.readFromNBT(tag);
        return tank;
    }
}
