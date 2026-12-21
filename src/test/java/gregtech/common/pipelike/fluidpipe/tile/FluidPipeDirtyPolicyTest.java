package gregtech.common.pipelike.fluidpipe.tile;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidPipeDirtyPolicyTest {

    private static IModuleManager prevModuleManager;
    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void initFluids() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_dirty_policy_water");
        oil = RecipeUnitTestFixtures.testFluid("gt_unit_dirty_policy_oil");
    }

    @AfterAll
    static void restoreStatics() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void fillDrainAmountAndGuardPoliciesCoverEveryBoundary() {
        assertTrue(FluidPipeDirtyTracker.shouldMarkDirtyForFill(true, 1));
        assertFalse(FluidPipeDirtyTracker.shouldMarkDirtyForFill(false, 100));
        assertFalse(FluidPipeDirtyTracker.shouldMarkDirtyForFill(true, 0));
        assertFalse(FluidPipeDirtyTracker.shouldMarkDirtyForFill(true, -5));

        assertTrue(FluidPipeDirtyTracker.shouldMarkDirtyForDrain(true, new FluidStack(water, 1)));
        assertFalse(FluidPipeDirtyTracker.shouldMarkDirtyForDrain(false, new FluidStack(water, 50)));
        assertFalse(FluidPipeDirtyTracker.shouldMarkDirtyForDrain(true, (FluidStack) null));
        assertFalse(FluidPipeDirtyTracker.shouldMarkDirtyForDrain(true, new FluidStack(water, 0)));
        assertFalse(FluidPipeDirtyTracker.shouldMarkDirtyForDrain(true, -1));

        assertFalse(FluidPipeDirtyTracker.hasAmountChanged(0, 0));
        assertFalse(FluidPipeDirtyTracker.hasAmountChanged(-10, 0));
        assertFalse(FluidPipeDirtyTracker.hasAmountChanged(100, 100));
        assertTrue(FluidPipeDirtyTracker.hasAmountChanged(100, 75));
        assertTrue(FluidPipeDirtyTracker.hasAmountChanged(0, 1));

        assertTrue(FluidPipeDirtyTracker.canMarkDirty(true, false, true, false));
        assertFalse(FluidPipeDirtyTracker.canMarkDirty(false, false, true, false));
        assertFalse(FluidPipeDirtyTracker.canMarkDirty(true, true, true, false));
        assertFalse(FluidPipeDirtyTracker.canMarkDirty(true, false, false, false));
        assertFalse(FluidPipeDirtyTracker.canMarkDirty(true, false, true, true));
    }

    @Test
    void fluidContentChangeDetectsEmptyTypeAmountAndNbtDifferences() {
        NBTTagCompound tagA = new NBTTagCompound();
        tagA.setInteger("k", 1);
        NBTTagCompound tagB = new NBTTagCompound();
        tagB.setInteger("k", 2);
        FluidStack w100 = new FluidStack(water, 100);
        FluidStack wZero = new FluidStack(water, 0);

        assertFalse(FluidPipeDirtyTracker.hasFluidContentChanged(null, null));
        assertFalse(FluidPipeDirtyTracker.hasFluidContentChanged(wZero, null));
        assertFalse(FluidPipeDirtyTracker.hasFluidContentChanged(null, wZero));
        assertFalse(FluidPipeDirtyTracker.hasFluidContentChanged(w100, new FluidStack(water, 100)));
        assertFalse(FluidPipeDirtyTracker.hasFluidContentChanged(
                new FluidStack(water, 100, tagA), new FluidStack(water, 100, tagA.copy())));

        assertTrue(FluidPipeDirtyTracker.hasFluidContentChanged(null, w100));
        assertTrue(FluidPipeDirtyTracker.hasFluidContentChanged(w100, null));
        assertTrue(FluidPipeDirtyTracker.hasFluidContentChanged(w100, wZero));
        assertTrue(FluidPipeDirtyTracker.hasFluidContentChanged(w100, new FluidStack(water, 99)));
        assertTrue(FluidPipeDirtyTracker.hasFluidContentChanged(w100, new FluidStack(oil, 100)));
        assertTrue(FluidPipeDirtyTracker.hasFluidContentChanged(
                new FluidStack(water, 100, tagA), new FluidStack(water, 100, tagB)));
    }

    @Property
    void amountChangeMatchesClampedInequality(
            @ForAll @IntRange(min = -50, max = 500) int before,
            @ForAll @IntRange(min = -50, max = 500) int after) {
        assertEquals(Math.max(0, before) != Math.max(0, after),
                FluidPipeDirtyTracker.hasAmountChanged(before, after));
    }
}
