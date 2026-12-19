package gregtech.api.metatileentity.multiblock;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockControllerMathTest {

    private static Fluid water;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
        water = RecipeUnitTestFixtures.testFluid("ctrl_math_test_water");
    }

    @Test
    void dynamoTierCheckHandlesZeroNegativeAndOverflow() {
        assertFalse(MultiblockControllerMath.isDynamoTierTooLow(0L, 4L, 0L));
        assertTrue(MultiblockControllerMath.isDynamoTierTooLow(0L, 4L, 1L));
        assertTrue(MultiblockControllerMath.isDynamoTierTooLow(32L, 0L, 1L));
        assertTrue(MultiblockControllerMath.isDynamoTierTooLow(-32L, 4L, 1L));
        assertFalse(MultiblockControllerMath.isDynamoTierTooLow(32L, 4L, 128L));
        assertTrue(MultiblockControllerMath.isDynamoTierTooLow(32L, 4L, 129L));
        long half = Long.MAX_VALUE / 2L;
        assertFalse(MultiblockControllerMath.isDynamoTierTooLow(half + 1L, 2L, Long.MAX_VALUE));
        assertFalse(MultiblockControllerMath.isDynamoTierTooLow(half, 2L, half * 2L));
        assertTrue(MultiblockControllerMath.isDynamoTierTooLow(half, 2L, half * 2L + 1L));
    }

    @Test
    void dynamoFullHandlesZeroCapacityAndLongMinValue() {
        assertFalse(MultiblockControllerMath.isDynamoFull(0L, 0L, 100L));
        assertFalse(MultiblockControllerMath.isDynamoFull(-10L, 0L, 100L));
        assertTrue(MultiblockControllerMath.isDynamoFull(1000L, 0L, 0L));
        assertFalse(MultiblockControllerMath.isDynamoFull(1000L, 1L, 0L));
        assertTrue(MultiblockControllerMath.isDynamoFull(1000L, 99L, -100L));
        assertFalse(MultiblockControllerMath.isDynamoFull(1000L, 100L, -100L));
        assertTrue(MultiblockControllerMath.isDynamoFull(1000L, Long.MAX_VALUE - 1L, Long.MIN_VALUE));
        assertFalse(MultiblockControllerMath.isDynamoFull(1000L, Long.MAX_VALUE, Long.MIN_VALUE));
    }

    @Test
    void sumMatchingFluidGuardsNullsAndSaturatesIntOverflow() {
        FluidStack query = new FluidStack(water, Integer.MAX_VALUE);
        assertArrayEquals(new int[] { 0, 0 }, MultiblockControllerMath.sumMatchingFluid(null, null));
        assertArrayEquals(new int[] { 0, 0 }, MultiblockControllerMath.sumMatchingFluid(query, null));

        IMultipleTankHandler.ITankEntry tankA = Mockito.mock(IMultipleTankHandler.ITankEntry.class);
        IMultipleTankHandler.ITankEntry tankB = Mockito.mock(IMultipleTankHandler.ITankEntry.class);
        IMultipleTankHandler.ITankEntry emptyTank = Mockito.mock(IMultipleTankHandler.ITankEntry.class);
        Mockito.when(tankA.drain(query, false)).thenReturn(new FluidStack(water, 1_500_000_000));
        Mockito.when(tankA.getCapacity()).thenReturn(2_000_000_000);
        Mockito.when(tankB.drain(query, false)).thenReturn(new FluidStack(water, 1_000_000_000));
        Mockito.when(tankB.getCapacity()).thenReturn(-50);
        Mockito.when(emptyTank.drain(query, false)).thenReturn(null);
        IMultipleTankHandler multi = Mockito.mock(IMultipleTankHandler.class);
        Mockito.when(multi.iterator()).thenReturn(Arrays.asList(null, emptyTank, tankA, tankB).iterator());

        assertArrayEquals(new int[] { Integer.MAX_VALUE, 2_000_000_000 },
                MultiblockControllerMath.sumMatchingFluid(query, multi));
    }

    @Test
    void heatProgressAndHatchAggregationSaturateAndDefaultTemperature() {
        assertEquals(0.0D, MultiblockControllerMath.heatProgress(100L, 0L));
        assertEquals(0.0D, MultiblockControllerMath.heatProgress(-1L, 100L));
        assertEquals(0.25D, MultiblockControllerMath.heatProgress(25L, 100L));
        assertEquals(1.0D, MultiblockControllerMath.heatProgress(100L, 100L));
        assertEquals(1.0D, MultiblockControllerMath.heatProgress(200L, 100L));
        assertEquals(0L, MultiblockControllerMath.sumHeatStored(null));
        assertEquals(0L, MultiblockControllerMath.sumHeatCapacity(null));
        assertEquals(293, MultiblockControllerMath.maxHeatTemperature(null));

        IHeatable h1 = Mockito.mock(IHeatable.class);
        IHeatable h2 = Mockito.mock(IHeatable.class);
        Mockito.when(h1.getHeatStored()).thenReturn(Long.MAX_VALUE - 5L);
        Mockito.when(h2.getHeatStored()).thenReturn(10L);
        Mockito.when(h1.getHeatCapacity()).thenReturn(Long.MAX_VALUE - 5L);
        Mockito.when(h2.getHeatCapacity()).thenReturn(10L);
        Mockito.when(h1.getTemperature()).thenReturn(200);
        Mockito.when(h2.getTemperature()).thenReturn(950);

        assertEquals(Long.MAX_VALUE, MultiblockControllerMath.sumHeatStored(Arrays.asList(null, h1, h2)));
        assertEquals(Long.MAX_VALUE, MultiblockControllerMath.sumHeatCapacity(Arrays.asList(null, h1, h2)));
        assertEquals(950, MultiblockControllerMath.maxHeatTemperature(Arrays.asList(null, h1, h2)));
        assertEquals(293, MultiblockControllerMath.maxHeatTemperature(Collections.singletonList(h1)));
    }

    @Test
    void cycleRecipeMapIndexWrapsForwardAndReverse() {
        assertEquals(0, MultiblockControllerMath.cycleRecipeMapIndex(2, 0, false));
        assertEquals(0, MultiblockControllerMath.cycleRecipeMapIndex(0, 1, false));
        assertEquals(0, MultiblockControllerMath.cycleRecipeMapIndex(0, 1, true));
        assertEquals(1, MultiblockControllerMath.cycleRecipeMapIndex(0, 3, false));
        assertEquals(2, MultiblockControllerMath.cycleRecipeMapIndex(1, 3, false));
        assertEquals(0, MultiblockControllerMath.cycleRecipeMapIndex(2, 3, false));
        assertEquals(2, MultiblockControllerMath.cycleRecipeMapIndex(0, 3, true));
        assertEquals(1, MultiblockControllerMath.cycleRecipeMapIndex(2, 3, true));
        assertEquals(0, MultiblockControllerMath.cycleRecipeMapIndex(1, 3, true));
    }
}
