package gregtech.api.capability.impl;

import gregtech.api.capability.IDistillationTower;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;

class DistillationTowerLogicHandlerTest {

    private static Fluid fluidA;
    private static Fluid fluidB;

    @BeforeAll
    static void initFluids() {
        Bootstrap.register();
        fluidA = RecipeUnitTestFixtures.testFluid("dt_unit_fluid_a");
        fluidB = RecipeUnitTestFixtures.testFluid("dt_unit_fluid_b");
    }

    private static IFluidHandler boundedLayer(int capacity, int[] stored) {
        IFluidHandler handler = Mockito.mock(IFluidHandler.class);
        when(handler.fill(any(FluidStack.class), anyBoolean())).thenAnswer(inv -> {
            FluidStack resource = inv.getArgument(0);
            boolean doFill = inv.getArgument(1);
            int accepted = Math.min(resource.amount, capacity - stored[0]);
            if (doFill) stored[0] += accepted;
            return accepted;
        });
        return handler;
    }

    @Test
    void applyFluidToOutputsSimulatesAndCommitsPerLayer() {
        int[] storedA = { 0 };
        int[] storedB = { 0 };
        DistillationTowerLogicHandler handler = new DistillationTowerLogicHandler(Mockito.mock(IDistillationTower.class));
        handler.setOrderedFluidOutputs(Arrays.asList(boundedLayer(1000, storedA), boundedLayer(500, storedB)));

        FluidStack a = new FluidStack(fluidA, 600);
        FluidStack b = new FluidStack(fluidB, 400);
        assertTrue(handler.applyFluidToOutputs(Arrays.asList(a, b), false));
        assertEquals(0, storedA[0]);
        assertEquals(0, storedB[0]);

        assertTrue(handler.applyFluidToOutputs(Arrays.asList(a, b), true));
        assertEquals(600, storedA[0]);
        assertEquals(400, storedB[0]);

        assertFalse(handler.applyFluidToOutputs(
                Arrays.asList(new FluidStack(fluidA, 200), new FluidStack(fluidB, 200)), false));
    }

    @Test
    void applyFluidToOutputsRejectsNonEmptyFluidsBeyondLayerCount() {
        int[] stored = { 0 };
        DistillationTowerLogicHandler handler = new DistillationTowerLogicHandler(Mockito.mock(IDistillationTower.class));
        handler.setOrderedFluidOutputs(Collections.singletonList(boundedLayer(1000, stored)));

        assertFalse(handler.applyFluidToOutputs(
                Arrays.asList(new FluidStack(fluidA, 100), new FluidStack(fluidB, 50)), false));
        assertTrue(handler.applyFluidToOutputs(
                Arrays.asList(new FluidStack(fluidA, 100), null), false));
    }

    @Test
    void limitFluidOutputParallelReturnsTightestLayerBottleneckAndHandlesOverflow() {
        DistillationTowerLogicHandler handler = new DistillationTowerLogicHandler(Mockito.mock(IDistillationTower.class));
        handler.setOrderedFluidOutputs(Arrays.asList(
                boundedLayer(4000, new int[] { 0 }),
                boundedLayer(650, new int[] { 0 })));

        assertEquals(2, handler.limitFluidOutputParallel(
                Arrays.asList(new FluidStack(fluidA, 1000), new FluidStack(fluidB, 300)), 10));
        assertEquals(2, handler.limitFluidOutputParallel(
                Arrays.asList(new FluidStack(fluidA, 1000), new FluidStack(fluidB, 300)), Integer.MAX_VALUE));
        assertEquals(10, handler.limitFluidOutputParallel(Collections.emptyList(), 10));
        assertEquals(0, handler.limitFluidOutputParallel(Collections.singletonList(new FluidStack(fluidA, 100)), 0));
    }

    @Test
    void limitFluidOutputParallelRejectsExtraFluidsAndNullOrderedHandlers() {
        DistillationTowerLogicHandler handler = new DistillationTowerLogicHandler(Mockito.mock(IDistillationTower.class));
        assertEquals(0, handler.limitFluidOutputParallel(
                Collections.singletonList(new FluidStack(fluidA, 100)), 4));

        handler.setOrderedFluidOutputs(null);
        assertEquals(0, handler.limitFluidOutputParallel(
                Collections.singletonList(new FluidStack(fluidA, 100)), 4));
        assertTrue(handler.applyFluidToOutputs(Collections.emptyList(), false));
        assertFalse(handler.applyFluidToOutputs(Collections.singletonList(new FluidStack(fluidA, 100)), false));
    }

    @Test
    void determineLayerCountFromRepsAndInvalidateResetState() {
        DistillationTowerLogicHandler handler = new DistillationTowerLogicHandler(Mockito.mock(IDistillationTower.class));
        handler.determineLayerCountFromReps(4);
        handler.setOrderedFluidOutputs(Collections.singletonList(boundedLayer(1000, new int[] { 0 })));
        assertEquals(5, handler.getLayerCount());
        assertEquals(1, handler.getOrderedFluidOutputs().size());

        handler.invalidate();
        assertEquals(0, handler.getLayerCount());
        assertTrue(handler.getOrderedFluidOutputs().isEmpty());
        assertNull(handler.getFluidTanks());
    }
}
