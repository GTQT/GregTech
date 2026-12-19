package gregtech.api.capability.impl;

import gregtech.api.capability.IFilter;
import gregtech.api.capability.IFilteredFluidContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class FluidTankListEdgeTest {

    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        water = RecipeUnitTestFixtures.testFluid("tank_list_edge_water");
        oil = RecipeUnitTestFixtures.testFluid("tank_list_edge_oil");
    }

    @Test
    void drainSkipsZeroAmountStacksAndGuardsIntOverflow() {
        IFluidTank zeroTank = mock(IFluidTank.class);
        when(zeroTank.drain(100, true)).thenReturn(new FluidStack(oil, 0));
        when(zeroTank.getFluid()).thenReturn(new FluidStack(oil, 0));
        FluidTank realWater = new FluidTank(new FluidStack(water, 50), 1000);
        FluidTankList list = new FluidTankList(false, zeroTank, realWater);

        FluidStack drained = list.drain(100, true);
        assertNotNull(drained);
        assertEquals(water, drained.getFluid());
        assertEquals(50, drained.amount);

        IFluidTank hugeA = mock(IFluidTank.class);
        IFluidTank hugeB = mock(IFluidTank.class);
        when(hugeA.getFluid()).thenReturn(new FluidStack(water, 1));
        when(hugeB.getFluid()).thenReturn(new FluidStack(water, 1));
        when(hugeA.drain(Integer.MAX_VALUE, true)).thenReturn(new FluidStack(water, Integer.MAX_VALUE - 5));
        when(hugeB.drain(5, true)).thenReturn(new FluidStack(water, 20));
        FluidTankList overflowing = new FluidTankList(true, hugeA, hugeB);
        assertEquals(Integer.MAX_VALUE, overflowing.drain(new FluidStack(water, Integer.MAX_VALUE), true).amount);
    }

    @Test
    void wrapIntoEntryRebindsForeignParentAndSerializesRoundTrip() {
        FluidTank tank = new FluidTank(new FluidStack(water, 300), 1000);
        FluidTankList first = new FluidTankList(false, tank);
        FluidTankList second = new FluidTankList(true, first.getTankAt(0));

        assertSame(second, second.getTankAt(0).getParent());
        assertEquals(1, second.getTanks());
        assertTrue(second.allowSameFluidFill());

        FluidTankList restored = new FluidTankList(false, Collections.singletonList(new FluidTank(1000)));
        NBTTagCompound nbt = first.serializeNBT();
        restored.deserializeNBT(nbt);
        assertEquals(300, restored.getTankAt(0).getFluidAmount());
        assertTrue(restored.toString(true).contains("\n"));
    }

    @Test
    void fallbackTankEntryPropertiesDrainEqualityAndEmptyCases() {
        IFluidTank raw = mock(IFluidTank.class);
        when(raw.getFluid()).thenReturn(new FluidStack(water, 200));
        when(raw.getCapacity()).thenReturn(1000);
        when(raw.drain(150, true)).thenReturn(new FluidStack(water, 150));
        FluidTankList listA = new FluidTankList(false, raw);
        FluidTankList listB = new FluidTankList(false, raw);
        IMultipleTankHandler.ITankEntry entryA = listA.getTankAt(0);
        IMultipleTankHandler.ITankEntry entryB = listB.getTankAt(0);

        IFluidTankProperties[] props = listA.getTankProperties();
        assertEquals(1, props.length);
        assertEquals(200, props[0].getContents().amount);
        assertTrue(props[0].canFillFluidType(new FluidStack(water, 1)));
        assertTrue(props[0].canDrainFluidType(new FluidStack(water, 1)));
        assertNull(entryA.drain(new FluidStack(oil, 10), true));
        assertEquals(150, entryA.drain(new FluidStack(water, 150), true).amount);
        assertEquals(entryA, entryB);
        assertEquals(entryA.hashCode(), entryB.hashCode());
        assertNotEquals(entryA, raw);
        assertNull(listA.drain(null, true));
        assertNull(listA.drain(0, true));
        assertEquals(0, listA.fill(null, true));
    }

    @Test
    void fallbackTankEntryEmptyDrainZeroFillAndCapabilityFlags() {
        IFluidTank raw = mock(IFluidTank.class);
        when(raw.getFluid()).thenReturn(new FluidStack(water, 200));
        when(raw.getCapacity()).thenReturn(1000);
        FluidTankList list = new FluidTankList(false, raw);
        IMultipleTankHandler.ITankEntry entry = list.getTankAt(0);
        IFluidTankProperties prop = list.getTankProperties()[0];

        assertEquals(0, list.fill(new FluidStack(water, 0), true));
        assertEquals(entry, entry);
        assertNotNull(entry.toString());
        assertNull(entry.drain(null, true));
        assertNull(entry.drain(new FluidStack(water, 0), true));
        assertEquals(1000, prop.getCapacity());
        assertTrue(prop.canFill());
        assertTrue(prop.canDrain());
    }

    @Test
    void parentConstructorCopiesTanksAndPartialFillDoesNotMutateCallerStack() {
        FluidTank baseTank = new FluidTank(new FluidStack(water, 600), 1000);
        FluidTank extra = new FluidTank(1000);
        FluidTankList parent = new FluidTankList(true, baseTank);
        FluidTankList extended = new FluidTankList(true, parent, extra);
        assertEquals(2, extended.getTanks());

        FluidStack request = new FluidStack(water, 700);
        assertEquals(700, extended.fill(request, true));
        assertEquals(700, request.amount);
        assertEquals(1000, baseTank.getFluidAmount());
        assertEquals(300, extra.getFluidAmount());
        assertTrue(extended.toString().contains("FluidTankList[2;"));
    }

    @Test
    void distinctFullTankBlocksSecondEmptyTankAndFallbackHonorsFilter() {
        FluidTank fullWater = new FluidTank(new FluidStack(water, 1000), 1000);
        FluidTank empty = new FluidTank(1000);
        FluidTankList distinct = new FluidTankList(false, fullWater, empty);
        assertEquals(0, distinct.fill(new FluidStack(water, 200), true));
        assertEquals(0, empty.getFluidAmount());

        IFluidTank filteredRaw = mock(IFluidTank.class, withSettings().extraInterfaces(IFilteredFluidContainer.class));
        IFilter<FluidStack> onlyOil = stack -> stack != null && stack.getFluid() == oil;
        when(((IFilteredFluidContainer) filteredRaw).getFilter()).thenReturn(onlyOil);
        when(filteredRaw.getCapacity()).thenReturn(500);
        FluidTankList filteredList = new FluidTankList(false, filteredRaw);
        IFluidTankProperties prop = filteredList.getTankProperties()[0];
        assertFalse(prop.canFillFluidType(new FluidStack(water, 1)));
        assertTrue(prop.canFillFluidType(new FluidStack(oil, 1)));
        assertNull(filteredList.getTankAt(0).drain(new FluidStack(water, 10), true));
    }

    @Test
    void multiTankPartialFillDrainAndToStringPreserveExactRemainders() {
        FluidTank t1 = new FluidTank(new FluidStack(water, 400), 500);
        FluidTank t2 = new FluidTank(new FluidStack(oil, 300), 500);
        FluidTank t3 = new FluidTank(500);
        FluidTankList list = new FluidTankList(true, t1, t2, t3);

        assertEquals(100, list.fill(new FluidStack(water, 100), true));
        assertEquals(500, t1.getFluidAmount());
        assertEquals(0, t3.getFluidAmount());
        assertTrue(list.toString(false).contains("None 0 / 500"));
        assertEquals(300, list.fill(new FluidStack(water, 300), true));
        assertEquals(300, t3.getFluidAmount());
        assertEquals(200, list.fill(new FluidStack(oil, 200), true));
        assertEquals(500, t2.getFluidAmount());

        FluidStack drained = list.drain(650, true);
        assertEquals(water, drained.getFluid());
        assertEquals(650, drained.amount);
        assertEquals(150, t3.getFluidAmount());
        assertEquals(500, t2.getFluidAmount());
        assertTrue(list.toString(false).contains(", "));
    }
}
