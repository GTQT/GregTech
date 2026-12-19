package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IFilter;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IMultipleTankHandler.ITankEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GuardedMultipleTankEdgeTest {

    private static Fluid oil;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        oil = RecipeUnitTestFixtures.testFluid("gmth_edge_oil");
    }

    @Test
    void propertyCountMismatchFallsBackToDelegateProperties() {
        int[] gen = { 1 };
        FluidStack stack = new FluidStack(oil, 500);
        IFluidTankProperties topProp = fullProp(stack, 2000);
        ITankEntry raw = mock(ITankEntry.class);
        when(raw.getTankProperties()).thenReturn(null);
        IMultipleTankHandler delegate = mock(IMultipleTankHandler.class);
        when(delegate.getFluidTanks()).thenReturn(Collections.singletonList(raw));
        when(delegate.getTankProperties()).thenReturn(new IFluidTankProperties[] { topProp });
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(() -> true, () -> gen[0], () -> delegate);

        IFluidTankProperties[] props = guarded.getTankProperties();
        assertEquals(1, props.length);
        assertEquals(500, props[0].getContents().amount);
        assertEquals(2000, props[0].getCapacity());
        assertTrue(props[0].canFill());
        assertTrue(props[0].canDrain());
        assertTrue(props[0].canFillFluidType(stack));
        assertTrue(props[0].canDrainFluidType(stack));
        gen[0] = 2;
        assertNull(props[0].getContents());
        assertEquals(0, props[0].getCapacity());
        assertFalse(props[0].canFill());
        assertFalse(props[0].canDrain());
        assertFalse(props[0].canFillFluidType(stack));
        assertFalse(props[0].canDrainFluidType(stack));
    }

    @Test
    void tankPropertyDelegatesWhenValidAndHandlesNullAndStaleEntry() {
        boolean[] active = { true };
        FluidStack stack = new FluidStack(oil, 150);
        IFluidTankProperties rawProp = fullProp(stack, 800);
        ITankEntry raw = mock(ITankEntry.class);
        when(raw.getTankProperties()).thenReturn(new IFluidTankProperties[] { rawProp });
        IMultipleTankHandler delegate = mock(IMultipleTankHandler.class);
        when(delegate.getFluidTanks()).thenReturn(Collections.singletonList(raw));
        when(delegate.getTankProperties()).thenReturn(new IFluidTankProperties[] { rawProp });
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(() -> active[0], () -> 1, () -> delegate);
        IFluidTankProperties wrapped = guarded.getTankAt(0).getTankProperties()[0];
        assertEquals(150, wrapped.getContents().amount);
        assertEquals(800, wrapped.getCapacity());
        assertTrue(wrapped.canFill() && wrapped.canDrain());
        assertTrue(wrapped.canFillFluidType(stack) && wrapped.canDrainFluidType(stack));
        when(raw.getTankProperties()).thenReturn(null);
        assertNull(wrapped.getContents());
        active[0] = false;
        assertEquals(0, wrapped.getCapacity());
    }

    @Test
    void tankPropertyReturnsFalseWhenActiveDelegateDisallowsOperations() {
        FluidStack stack = new FluidStack(oil, 150);
        IFluidTankProperties denied = mock(IFluidTankProperties.class);
        when(denied.canFill()).thenReturn(false);
        when(denied.canDrain()).thenReturn(false);
        when(denied.canFillFluidType(any(FluidStack.class))).thenReturn(false);
        when(denied.canDrainFluidType(any(FluidStack.class))).thenReturn(false);
        ITankEntry raw = mock(ITankEntry.class);
        when(raw.getTankProperties()).thenReturn(new IFluidTankProperties[] { denied });
        IMultipleTankHandler delegate = mock(IMultipleTankHandler.class);
        when(delegate.getFluidTanks()).thenReturn(Collections.singletonList(raw));
        when(delegate.getTankProperties()).thenReturn(new IFluidTankProperties[] { denied });
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(() -> true, () -> 1, () -> delegate);
        IFluidTankProperties wrapped = guarded.getTankAt(0).getTankProperties()[0];
        assertFalse(wrapped.canFill());
        assertFalse(wrapped.canDrain());
        assertFalse(wrapped.canFillFluidType(stack));
        assertFalse(wrapped.canDrainFluidType(stack));
    }

    @Test
    @SuppressWarnings("unchecked")
    void tankFilterGuardsNullRemovedAndStaleDelegates() {
        int[] gen = { 1 };
        FluidStack stack = new FluidStack(oil, 100);
        IFilter<FluidStack> rawFilter = mock(IFilter.class);
        when(rawFilter.test(any(FluidStack.class))).thenReturn(true);
        when(rawFilter.getPriority()).thenReturn(7);
        ITankEntry raw = mock(ITankEntry.class);
        when(raw.getFilter()).thenReturn(rawFilter);
        when(raw.getTankProperties()).thenReturn(new IFluidTankProperties[0]);
        IMultipleTankHandler delegate = mock(IMultipleTankHandler.class);
        when(delegate.getFluidTanks()).thenReturn(Collections.singletonList(raw));
        when(delegate.getTankProperties()).thenReturn(new IFluidTankProperties[0]);
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(() -> true, () -> gen[0], () -> delegate);
        IFilter<FluidStack> wrapped = guarded.getTankAt(0).getFilter();
        assertNotNull(wrapped);
        assertTrue(wrapped.test(stack));
        assertEquals(7, wrapped.getPriority());
        when(rawFilter.test(any(FluidStack.class))).thenReturn(false);
        assertFalse(wrapped.test(stack));
        when(raw.getFilter()).thenReturn(null);
        assertTrue(wrapped.test(stack));
        assertEquals(IFilter.noPriority(), wrapped.getPriority());
        gen[0] = 2;
        assertFalse(wrapped.test(stack));
        assertEquals(IFilter.noPriority(), wrapped.getPriority());
    }

    private static IFluidTankProperties fullProp(FluidStack stack, int capacity) {
        IFluidTankProperties p = mock(IFluidTankProperties.class);
        when(p.getContents()).thenReturn(stack);
        when(p.getCapacity()).thenReturn(capacity);
        when(p.canFill()).thenReturn(true);
        when(p.canDrain()).thenReturn(true);
        when(p.canFillFluidType(any(FluidStack.class))).thenReturn(true);
        when(p.canDrainFluidType(any(FluidStack.class))).thenReturn(true);
        return p;
    }
}
