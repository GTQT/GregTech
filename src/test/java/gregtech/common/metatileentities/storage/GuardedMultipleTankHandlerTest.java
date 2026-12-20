package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IMultipleTankHandler.ITankEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GuardedMultipleTankHandlerTest {

    private static Fluid water;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        water = RecipeUnitTestFixtures.testFluid("gmth_test_water");
    }

    @Test
    void inactiveHandlerClearsCacheAndReturnsSafeDefaults() {
        boolean[] active = { false };
        IMultipleTankHandler delegate = mock(IMultipleTankHandler.class);
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(() -> active[0], () -> 1, () -> delegate);
        FluidStack stack = new FluidStack(water, 100);
        assertTrue(guarded.getFluidTanks().isEmpty());
        assertEquals(0, guarded.getTanks());
        assertEquals(0, guarded.getTankProperties().length);
        assertFalse(guarded.allowSameFluidFill());
        assertEquals(0, guarded.fill(stack, false));
        assertNull(guarded.drain(stack, false));
        assertNull(guarded.drain(50, false));
    }

    @Test
    void activeHandlerDelegatesAndIsolatesReturnedArrays() {
        ITankEntry raw = entry(new FluidStack(water, 250), 1000);
        IMultipleTankHandler delegate = multi(raw, raw.getTankProperties());
        FluidStack stack = new FluidStack(water, 100);
        when(delegate.allowSameFluidFill()).thenReturn(true);
        when(delegate.fill(any(FluidStack.class), anyBoolean())).thenReturn(100);
        when(delegate.drain(any(FluidStack.class), anyBoolean())).thenReturn(stack);
        when(delegate.drain(anyInt(), anyBoolean())).thenReturn(stack);
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(() -> true, () -> 1, () -> delegate);
        assertEquals(1, guarded.getTanks());
        assertTrue(guarded.allowSameFluidFill());
        assertEquals(100, guarded.fill(stack, true));
        assertEquals(100, guarded.drain(stack, true).amount);
        assertEquals(100, guarded.drain(100, true).amount);
        assertNotSame(guarded.getTankProperties(), guarded.getTankProperties());
        assertEquals(1, guarded.getTankProperties().length);
        assertNotNull(guarded.getTankAt(0));
    }

    @Test
    void emptyDelegateReturnsEmptyCachesAndHandlesGenerationMismatch() {
        int[] gen = { 1 };
        IMultipleTankHandler empty = mock(IMultipleTankHandler.class);
        when(empty.getFluidTanks()).thenReturn(Collections.emptyList());
        when(empty.getTankProperties()).thenReturn(null);
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(() -> true, () -> gen[0], () -> empty);
        assertTrue(guarded.getFluidTanks().isEmpty());
        assertEquals(0, guarded.getTanks());
        assertEquals(0, guarded.getTankProperties().length);
        gen[0] = 2;
        assertFalse(guarded.allowSameFluidFill());
        assertEquals(0, guarded.getTanks());
    }

    @Test
    void tankEntryDelegatesMethodsWhenGenerationMatches() {
        FluidStack fluid = new FluidStack(water, 300);
        ITankEntry raw = entry(fluid, 1000);
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound[] seen = new NBTTagCompound[1];
        tag.setInteger("Amount", 300);
        when(raw.serializeNBT()).thenReturn(tag);
        doAnswer(inv -> { seen[0] = inv.getArgument(0); return null; })
                .when(raw).deserializeNBT(any(NBTTagCompound.class));
        IMultipleTankHandler delegate = multi(raw, raw.getTankProperties());
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(() -> true, () -> 1, () -> delegate);
        ITankEntry wrapped = guarded.getTankAt(0);
        assertSame(guarded, wrapped.getParent());
        assertSame(wrapped, wrapped.getDelegate());
        assertEquals(300, wrapped.getFluidAmount());
        assertEquals(1000, wrapped.getCapacity());
        assertEquals(300, wrapped.getFluid().amount);
        assertEquals(300, wrapped.getInfo().fluid.amount);
        assertEquals(300, wrapped.serializeNBT().getInteger("Amount"));
        wrapped.deserializeNBT(tag);
        assertSame(tag, seen[0]);
        assertEquals(1, wrapped.getTankProperties().length);
        assertEquals(50, wrapped.fill(fluid, true));
        assertEquals(50, wrapped.drain(fluid, true).amount);
        assertEquals(50, wrapped.drain(50, true).amount);
    }

    @Test
    void cacheInvalidatesWhenActiveOrGenerationChanges() {
        boolean[] active = { true };
        int[] gen = { 1 };
        FluidStack fluid = new FluidStack(water, 100);
        ITankEntry first = entry(fluid, 500);
        ITankEntry second = entry(fluid, 2000);
        ITankEntry third = entry(fluid, 3000);
        IMultipleTankHandler[] delegates = { multi(first, first.getTankProperties()) };
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(
                () -> active[0], () -> gen[0], () -> delegates[0]);
        assertEquals(500, guarded.getTankAt(0).getCapacity());
        delegates[0] = multi(second, second.getTankProperties());
        gen[0] = 2;
        assertFalse(guarded.allowSameFluidFill());
        assertEquals(2000, guarded.getTankAt(0).getCapacity());
        active[0] = false;
        delegates[0] = multi(third, third.getTankProperties());
        assertTrue(guarded.getFluidTanks().isEmpty());
        assertEquals(0, guarded.getTanks());
        assertEquals(0, guarded.getTankProperties().length);
        active[0] = true;
        assertEquals(3000, guarded.getTankAt(0).getCapacity());
    }

    @Test
    void tankEntryReturnsSafeDefaultsWhenStaleOrInactive() {
        boolean[] active = { true };
        int[] gen = { 1 };
        FluidStack fluid = new FluidStack(water, 300);
        ITankEntry raw = entry(fluid, 1000);
        IMultipleTankHandler delegate = multi(raw, raw.getTankProperties());
        GuardedMultipleTankHandler guarded = new GuardedMultipleTankHandler(() -> active[0], () -> gen[0], () -> delegate);

        ITankEntry wrapped = guarded.getTankAt(0);
        gen[0] = 2;
        assertNull(wrapped.getFluid());
        assertEquals(0, wrapped.getFluidAmount());
        assertEquals(0, wrapped.getCapacity());
        assertNull(wrapped.getInfo().fluid);
        assertEquals(0, wrapped.getTankProperties().length);
        assertEquals(0, wrapped.fill(fluid, true));
        assertNull(wrapped.drain(fluid, true));
        assertNull(wrapped.drain(50, true));
        assertTrue(wrapped.serializeNBT().isEmpty());
        wrapped.deserializeNBT(new NBTTagCompound());
        active[0] = false;
        assertNull(wrapped.getFilter());
    }

    private static ITankEntry entry(FluidStack fluid, int capacity) {
        ITankEntry e = mock(ITankEntry.class);
        IFluidTankProperties prop = mock(IFluidTankProperties.class);
        when(prop.getContents()).thenReturn(fluid);
        when(prop.getCapacity()).thenReturn(capacity);
        when(e.getTankProperties()).thenReturn(new IFluidTankProperties[] { prop });
        when(e.getFluid()).thenReturn(fluid);
        when(e.getFluidAmount()).thenReturn(fluid.amount);
        when(e.getCapacity()).thenReturn(capacity);
        when(e.getInfo()).thenReturn(new FluidTankInfo(fluid, capacity));
        when(e.fill(any(FluidStack.class), anyBoolean())).thenReturn(50);
        when(e.drain(any(FluidStack.class), anyBoolean())).thenReturn(new FluidStack(fluid.getFluid(), 50));
        when(e.drain(anyInt(), anyBoolean())).thenReturn(new FluidStack(fluid.getFluid(), 50));
        return e;
    }

    private static IMultipleTankHandler multi(ITankEntry entry, IFluidTankProperties[] props) {
        IMultipleTankHandler m = mock(IMultipleTankHandler.class);
        when(m.getFluidTanks()).thenReturn(Collections.singletonList(entry));
        when(m.getTankProperties()).thenReturn(props);
        return m;
    }
}
