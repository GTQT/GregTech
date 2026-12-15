package gregtech.api.util;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsMultiTankRollbackTest {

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
    void swappingDelegateOnFixedTankEntryAbortsRollbackWithoutDrainingTankA() {
        FluidTank tankA = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 1000);
        tankA.setCanDrain(true);
        FluidTank tankB = new FluidTank(1000);
        tankB.setCanDrain(false);
        FluidTankList multi = swappingDelegateTankList(tankA, tankB);
        ItemStackHandler inv = rejectingOutputInv();
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(multi, inv, 0, 1);

        assertEquals(1000, tankA.getFluidAmount());
        assertEquals(1000, tankB.getFluidAmount());
        assertEquals(1, inv.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(0)));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    @Test
    void pureFluidTankDelegateRefilledWhenSwappedMidRollback() {
        IFluidTank pureA = pureTankOnly(500);
        IFluidTank pureB = pureTankOnly(500);
        IFluidTank[] ref0 = { pureA }, ref1 = { pureB };
        Runnable swap = () -> { IFluidTank t = ref0[0]; ref0[0] = ref1[0]; ref1[0] = t; };
        FluidTankList multi = new FluidTankList(true, pureA, pureB) {
            private final List<ITankEntry> entries = Arrays.asList(
                    swappablePureEntry(this, ref0, swap), swappablePureEntry(this, ref1, null));
            @Override public @NotNull List<ITankEntry> getFluidTanks() { return entries; }
        };
        ItemStackHandler inv = rejectingOutputInv();
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(multi, inv, 0, 1);

        assertEquals(500, pureA.getFluidAmount());
        assertEquals(500, pureB.getFluidAmount());
        assertEquals(1, inv.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(0)));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    private static ItemStackHandler rejectingOutputInv() {
        return new ItemStackHandler(2) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return slot == 1 && !simulate ? stack : super.insertItem(slot, stack, simulate);
            }
        };
    }

    private static IFluidTank pureTankOnly(int capacity) {
        FluidTank backing = new FluidTank(capacity);
        return new IFluidTank() {
            @Override public @Nullable FluidStack getFluid() { return backing.getFluid(); }
            @Override public int getFluidAmount() { return backing.getFluidAmount(); }
            @Override public int getCapacity() { return backing.getCapacity(); }
            @Override public FluidTankInfo getInfo() { return backing.getInfo(); }
            @Override public int fill(FluidStack r, boolean doFill) { return backing.fill(r, doFill); }
            @Override public @Nullable FluidStack drain(int maxDrain, boolean doDrain) { return backing.drain(maxDrain, doDrain); }
        };
    }

    private static FluidTankList swappingDelegateTankList(FluidTank tankA, FluidTank tankB) {
        IFluidTank[] ref0 = { tankA }, ref1 = { tankB };
        return new FluidTankList(true, tankA, tankB) {
            private final List<ITankEntry> fixedEntries = Arrays.asList(
                    swappablePureEntry(this, ref0, null), swappablePureEntry(this, ref1, null));
            @Override public @NotNull List<ITankEntry> getFluidTanks() { return fixedEntries; }
            @Override public int fill(FluidStack r, boolean doFill) {
                int filled = super.fill(r, doFill);
                if (doFill && filled > 0) { IFluidTank t = ref0[0]; ref0[0] = ref1[0]; ref1[0] = t; }
                return filled;
            }
        };
    }

    private static IMultipleTankHandler.ITankEntry swappablePureEntry(IMultipleTankHandler parent, IFluidTank[] ref,
                                                                      @Nullable Runnable onRealDrain) {
        return new IMultipleTankHandler.ITankEntry() {
            @Override public @NotNull IMultipleTankHandler getParent() { return parent; }
            @Override public @NotNull IFluidTank getDelegate() { return ref[0]; }
            @Override public IFluidTankProperties[] getTankProperties() {
                return ref[0] instanceof FluidTank ft ? ft.getTankProperties() : new IFluidTankProperties[0];
            }
            @Override public int fill(FluidStack r, boolean doFill) { return ref[0].fill(r, doFill); }
            @Override public @Nullable FluidStack drain(FluidStack r, boolean doDrain) {
                FluidStack out = ref[0] instanceof FluidTank ft ? ft.drain(r, doDrain) :
                        (ref[0].getFluid() != null && ref[0].getFluid().isFluidEqual(r) ?
                                ref[0].drain(r.amount, doDrain) : null);
                if (doDrain && out != null && onRealDrain != null) onRealDrain.run();
                return out;
            }
            @Override public @Nullable FluidStack drain(int maxDrain, boolean doDrain) {
                FluidStack out = ref[0].drain(maxDrain, doDrain);
                if (doDrain && out != null && onRealDrain != null) onRealDrain.run();
                return out;
            }
        };
    }
}
