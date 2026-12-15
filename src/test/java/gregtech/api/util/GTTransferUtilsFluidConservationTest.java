package gregtech.api.util;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFluidConservationTest {

    private static IModuleManager previousModuleManager;
    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_transfer_water");
        lava = RecipeUnitTestFixtures.testFluid("gt_unit_transfer_lava");
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void transferFluidsDoesNotMutateBackingTankOrSimulatedStack() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("grade", 3);
        FluidStack backing = new FluidStack(water, 2000, tag);
        FluidStack simStack = new FluidStack(water, 2000, tag);
        int[] observedBackingDuringSim = { -1 };
        IFluidHandler source = liveBackingSource(backing, simStack, observedBackingDuringSim);
        FluidTank dest = new FluidTank(300);

        int moved = GTTransferUtils.transferFluids(source, dest, 500);

        assertEquals(300, moved);
        assertEquals(2000, observedBackingDuringSim[0]);
        assertEquals(1700, backing.amount);
        assertEquals(2000, simStack.amount);
        assertNotNull(dest.getFluid());
        assertEquals(300, dest.getFluidAmount());
        assertEquals(tag, dest.getFluid().tag);
    }

    @Test
    void transferFluidsRollsBackUnfilledFluidAndDeductsActualFilled() {
        FluidTank source = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank dest = FluidSyncTestFixtures.partialFillTank(400);

        int moved = GTTransferUtils.transferFluids(source, dest, 1000);

        assertEquals(400, moved);
        assertEquals(600, source.getFluidAmount());
        assertEquals(400, dest.getFluidAmount());
    }

    @Test
    void transferFluidsClampsOverReportedFillAndRespectsLimit() {
        FluidTank source = new FluidTank(new FluidStack(water, 2000), 4000);
        FluidTank dest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (!doFill) return super.fill(r, false);
                super.fill(r, true);
                return r.amount + 400;
            }
        };

        int moved = GTTransferUtils.transferFluids(source, dest, 500);

        assertEquals(500, moved);
        assertEquals(1500, source.getFluidAmount());
        assertEquals(500, dest.getFluidAmount());
    }

    @Test
    void transferFluidsStopsAfterPartialFillWithoutRetryingSecondTank() {
        FluidTank tankA = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank tankB = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTankList source = new FluidTankList(true, tankA, tankB);
        int[] realFillCalls = { 0 };
        FluidTank dest = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (!doFill) return super.fill(r, false);
                realFillCalls[0]++;
                int cap = realFillCalls[0] == 1 ? 300 : 0;
                return super.fill(new FluidStack(r, Math.min(r.amount, cap)), true);
            }
        };

        int moved = GTTransferUtils.transferFluids(source, dest, 1500);

        assertEquals(300, moved);
        assertEquals(1, realFillCalls[0]);
        assertEquals(1700, tankA.getFluidAmount() + tankB.getFluidAmount());
        assertEquals(300, dest.getFluidAmount());
    }

    @Test
    void transferExactFluidStackRollsBackUnexpectedDrainWithoutFillingDest() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("batch", "a");
        FluidStack request = new FluidStack(water, 500, tag);
        int[] rolledBack = { 0 };
        IFluidHandler source = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                return new IFluidTankProperties[] { new FluidTankProperties(new FluidStack(water, 1000, tag), 4000) };
            }
            @Override public int fill(FluidStack r, boolean doFill) {
                if (doFill && r != null) { rolledBack[0] += r.amount; return r.amount; }
                return 0;
            }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) {
                return doDrain ? new FluidStack(lava, 500) : new FluidStack(water, 500, tag);
            }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
        FluidTank dest = new FluidTank(4000);

        assertFalse(GTTransferUtils.transferExactFluidStack(source, dest, request));
        assertEquals(500, request.amount);
        assertEquals(0, dest.getFluidAmount());
        assertEquals(500, rolledBack[0]);
    }

    @Test
    void transferExactFluidStackRollsBackUnfilledFluidAndReturnsFalse() {
        FluidTank source = new FluidTank(new FluidStack(water, 1000), 4000);
        FluidTank dest = FluidSyncTestFixtures.partialFillTank(200);
        FluidStack request = new FluidStack(water, 500);

        assertFalse(GTTransferUtils.transferExactFluidStack(source, dest, request));
        assertEquals(500, request.amount);
        assertEquals(800, source.getFluidAmount());
        assertEquals(200, dest.getFluidAmount());
    }

    @Test
    void transferExactFluidStackNormalFullTransferPreservesNbtAndAmount() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("tier", 2);
        FluidTank source = new FluidTank(new FluidStack(water, 1000, tag), 4000);
        FluidTank dest = new FluidTank(4000);
        FluidStack request = new FluidStack(water, 500, tag);

        assertTrue(GTTransferUtils.transferExactFluidStack(source, dest, request));
        assertEquals(500, request.amount);
        assertEquals(500, source.getFluidAmount());
        assertEquals(500, dest.getFluidAmount());
        assertEquals(tag, dest.getFluid().tag);
    }

    private static IFluidHandler liveBackingSource(FluidStack backing, FluidStack simStack, int[] observedDuringSim) {
        IFluidTankProperties liveProps = new IFluidTankProperties() {
            @Override public FluidStack getContents() { return backing; }
            @Override public int getCapacity() { return 4000; }
            @Override public boolean canFill() { return false; }
            @Override public boolean canDrain() { return true; }
            @Override public boolean canFillFluidType(FluidStack f) { return false; }
            @Override public boolean canDrainFluidType(FluidStack f) { return true; }
        };
        return new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                return new IFluidTankProperties[] { liveProps };
            }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) {
                if (!doDrain) { observedDuringSim[0] = backing.amount; return simStack; }
                int drained = Math.min(backing.amount, r.amount);
                backing.amount -= drained;
                return new FluidStack(backing, drained);
            }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
    }
}
