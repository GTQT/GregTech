package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidAllocationHelperEdgeTest {

    private static IModuleManager prevModules;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s1_alloc_edge");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void needsExactAllocationChecksSizeAndSpecialFlags() {
        GTRecipeInput plain = new GTRecipeFluidInput(fluid, 100);
        GTRecipeInput nc = new GTRecipeFluidInput(fluid, 100).setNonConsumable();
        GTRecipeInput nbt = new GTRecipeFluidInput(fluid, 100)
                .setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.create(NBTTagType.INT, "k", 1));

        assertFalse(FluidAllocationHelper.needsExactAllocation(Collections.emptyList()));
        assertFalse(FluidAllocationHelper.needsExactAllocation(Collections.singletonList(nc)));
        assertFalse(FluidAllocationHelper.needsExactAllocation(Arrays.asList(plain, plain)));
        assertTrue(FluidAllocationHelper.needsExactAllocation(Arrays.asList(plain, nc)));
        assertTrue(FluidAllocationHelper.needsExactAllocation(Arrays.asList(plain, nbt)));
    }

    @Test
    void planFluidConsumptionHandlesEmptyZeroMultiplierNullsAndInfeasible() {
        GTRecipeInput req = new GTRecipeFluidInput(fluid, 100);
        List<FluidStack> tanks = Arrays.asList(null, new FluidStack(fluid, 0), new FluidStack(fluid, 200));

        assertArrayEquals(new int[] { 0, 0, 0 },
                FluidAllocationHelper.planFluidConsumption(Collections.emptyList(), tanks, 1));
        assertNull(FluidAllocationHelper.planFluidConsumption(
                Collections.singletonList(req), Collections.emptyList(), 1));
        assertNull(FluidAllocationHelper.planFluidConsumption(
                Collections.singletonList(req), tanks, 0));
        assertNull(FluidAllocationHelper.planFluidConsumption(
                Collections.singletonList(req), tanks, 3));
        assertArrayEquals(new int[] { 0, 0, 200 },
                FluidAllocationHelper.planFluidConsumption(Collections.singletonList(req), tanks, 2));
    }

    @Test
    void solveBipartiteHandlesEmptyDemandsAndAugmentingPathReassignment() {
        long[][] empty = FluidAllocationHelper.solveBipartiteAllocation(
                new long[0], new long[] { 5 }, new boolean[0][1]);
        assertNotNull(empty);
        assertEquals(0, empty.length);

        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("tier", 1);
        GTRecipeInput any = new GTRecipeFluidInput(fluid, 100)
                .setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.create(NBTTagType.INT, "tier", 1));
        GTRecipeInput exact = new GTRecipeFluidInput(fluid, 100)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "tier", 1));
        List<FluidStack> tanks = Arrays.asList(new FluidStack(fluid, 100, tag), new FluidStack(fluid, 100));
        assertArrayEquals(new int[] { 100, 100 },
                FluidAllocationHelper.planFluidConsumption(Arrays.asList(any, exact), tanks, 1));

        long[][] sinkZero = FluidAllocationHelper.solveBipartiteAllocation(
                new long[] { 100 }, new long[] { 100 }, new boolean[][] { { true } });
        assertNotNull(sinkZero);
        assertEquals(100L, sinkZero[0][0]);

        assertNull(FluidAllocationHelper.solveBipartiteAllocation(
                new long[] { 40, 40 }, new long[] { 50 }, new boolean[][] { { true }, { true } }));
    }
}
