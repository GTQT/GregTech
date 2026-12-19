package gregtech.common.covers.detector;

import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDetectorMathTest {

    @Test
    void clampHelpersRespectBoundsAndAvoidLongOverflow() {
        assertEquals(0L, CoverDetectorMath.clampMin(10L, 0L));
        assertEquals(0L, CoverDetectorMath.clampMin(10L, -5L));
        assertEquals(9L, CoverDetectorMath.clampMin(100L, 10L));
        assertEquals(0L, CoverDetectorMath.clampMin(-3L, 10L));

        assertEquals(Long.MAX_VALUE, CoverDetectorMath.clampMax(0L, Long.MAX_VALUE, Long.MAX_VALUE));
        assertEquals(11L, CoverDetectorMath.clampMax(5L, 10L, 100L));
        assertEquals(100L, CoverDetectorMath.clampMax(200L, 10L, 100L));
        assertEquals(50L, CoverDetectorMath.clampMax(50L, 10L, 100L));
    }

    @Test
    void convertEnergyThresholdsHandlesZeroCapacityAndBothDirections() {
        CoverDetectorMath.Range zeroPct = CoverDetectorMath.convertEnergyThresholds(
                100L, 500L, 0L, true, 0L, 2048L);
        assertEquals(0L, zeroPct.min);
        assertEquals(100L, zeroPct.max);

        CoverDetectorMath.Range zeroEu = CoverDetectorMath.convertEnergyThresholds(
                10L, 50L, 0L, false, 0L, 2048L);
        assertEquals(0L, zeroEu.min);
        assertEquals(2048L, zeroEu.max);

        CoverDetectorMath.Range toPct = CoverDetectorMath.convertEnergyThresholds(
                100L, 250L, 1000L, true, 0L, 2048L);
        assertEquals(10L, toPct.min);
        assertEquals(25L, toPct.max);

        CoverDetectorMath.Range toEu = CoverDetectorMath.convertEnergyThresholds(
                10L, 50L, 10_000_000_000L, false, 0L, 2048L);
        assertEquals(1_000_000_000L, toEu.min);
        assertEquals(5_000_000_000L, toEu.max);
    }

    @Test
    void convertEnergyThresholdsClampsCollapsedAndExtremeValues() {
        CoverDetectorMath.Range collapsedPct = CoverDetectorMath.convertEnergyThresholds(
                0L, 0L, 1000L, true, 0L, 2048L);
        assertEquals(0L, collapsedPct.min);
        assertEquals(1L, collapsedPct.max);

        CoverDetectorMath.Range hugePct = CoverDetectorMath.convertEnergyThresholds(
                5000L, 9000L, 100L, true, 0L, 2048L);
        assertEquals(99L, hugePct.min);
        assertEquals(100L, hugePct.max);

        CoverDetectorMath.Range negMax = CoverDetectorMath.convertEnergyThresholds(
                0L, Long.MIN_VALUE, 1000L, false, 0L, 2048L);
        assertEquals(0L, negMax.min);
        assertEquals(1L, negMax.max);
        CoverDetectorMath.Range equalPct = CoverDetectorMath.convertEnergyThresholds(
                250L, 250L, 1000L, true, 0L, 2048L);
        assertEquals(24L, equalPct.min);
        assertEquals(25L, equalPct.max);
    }

    @Test
    void computeRatioSignalHandlesZeroMaxAndLongOverflow() {
        assertThrows(IllegalArgumentException.class, () -> CoverDetectorMath.computeRatioSignal(5L, 0L, false));
        assertThrows(IllegalArgumentException.class, () -> CoverDetectorMath.computeRatioSignal(5L, -1L, true));

        assertEquals(0, CoverDetectorMath.computeRatioSignal(-10L, 100L, false));
        assertEquals(15, CoverDetectorMath.computeRatioSignal(-10L, 100L, true));
        assertEquals(15, CoverDetectorMath.computeRatioSignal(200L, 100L, false));
        assertEquals(0, CoverDetectorMath.computeRatioSignal(200L, 100L, true));

        long bigMax = Long.MAX_VALUE;
        long half = bigMax / 2L;
        assertEquals(7, CoverDetectorMath.computeRatioSignal(half, bigMax, false));
        assertEquals(8, CoverDetectorMath.computeRatioSignal(half, bigMax, true));
        assertEquals(0, CoverDetectorMath.computeRatioSignal(0L, 100L, false));
        assertEquals(15, CoverDetectorMath.computeRatioSignal(100L, 100L, false));
        assertEquals(0, CoverDetectorMath.computeRatioSignal(Long.MAX_VALUE / 15L, Long.MAX_VALUE, false));
        assertEquals(1, CoverDetectorMath.computeRatioSignal(Long.MAX_VALUE / 15L + 1L, Long.MAX_VALUE, false));
    }

    @Test
    void continuousAndLatchedSignalsCoverBoundaryConditions() {
        assertEquals(15, CoverDetectorMath.computeContinuousSignal(100L, 100L, 20L, false));
        assertEquals(0, CoverDetectorMath.computeContinuousSignal(100L, 100L, 20L, true));
        assertEquals(0, CoverDetectorMath.computeContinuousSignal(20L, 100L, 20L, false));
        assertEquals(15, CoverDetectorMath.computeContinuousSignal(20L, 100L, 20L, true));
        assertEquals(4, CoverDetectorMath.computeContinuousSignal(40L, 100L, 20L, false));
        assertEquals(11, CoverDetectorMath.computeContinuousSignal(40L, 100L, 20L, true));
        assertEquals(15, CoverDetectorMath.computeContinuousSignal(50L, 50L, 50L, false));
        assertEquals(0, CoverDetectorMath.computeContinuousSignal(50L, 50L, 50L, true));

        assertEquals(0, CoverDetectorMath.computeLatchedSignal(100.0, 100.0, 20.0, false, 7));
        assertEquals(15, CoverDetectorMath.computeLatchedSignal(100.0, 100.0, 20.0, true, 7));
        assertEquals(15, CoverDetectorMath.computeLatchedSignal(20.0, 100.0, 20.0, false, 7));
        assertEquals(0, CoverDetectorMath.computeLatchedSignal(20.0, 100.0, 20.0, true, 7));
        assertEquals(7, CoverDetectorMath.computeLatchedSignal(50.0, 100.0, 20.0, false, 7));

        assertEquals(7, CoverDetectorMath.computeLatchedSignalLong(50L, 100L, 20L, false, 7));
        assertEquals(15, CoverDetectorMath.computeLatchedSignalLong(10L, 100L, 20L, false, 7));
        assertEquals(0, CoverDetectorMath.computeLatchedSignalLong(10L, 100L, 20L, true, 7));
    }

    private static IFluidTankProperties tankProp(FluidStack stack, int capacity) {
        IFluidTankProperties prop = mock(IFluidTankProperties.class);
        when(prop.getContents()).thenReturn(stack);
        when(prop.getCapacity()).thenReturn(capacity);
        return prop;
    }

    @Test
    void sumFluidsHandlesNullsNegativesAndFiltering() {
        CoverDetectorMath.Totals empty = CoverDetectorMath.sumFluids(null);
        assertEquals(0L, empty.stored);
        assertEquals(0L, empty.capacity);
        assertEquals(0L, CoverDetectorMath.sumFluidsFiltered(null, s -> true));
        IFluidTankProperties full = tankProp(new FluidStack(FluidRegistry.WATER, 1500), 4000);
        IFluidTankProperties emptyTank = tankProp(null, -10);
        IFluidTankProperties zeroAmt = tankProp(new FluidStack(FluidRegistry.LAVA, 0), 2000);
        IFluidTankProperties[] props = new IFluidTankProperties[] { null, full, emptyTank, zeroAmt };
        CoverDetectorMath.Totals totals = CoverDetectorMath.sumFluids(props);
        assertEquals(1500L, totals.stored);
        assertEquals(6000L, totals.capacity);
        assertEquals(1500L, CoverDetectorMath.sumFluidsFiltered(props, s -> s.getFluid() == FluidRegistry.WATER));
        assertEquals(0L, CoverDetectorMath.sumFluidsFiltered(props, s -> s.getFluid() == FluidRegistry.LAVA));
        IFluidTankProperties huge = tankProp(new FluidStack(FluidRegistry.WATER, Integer.MAX_VALUE), Integer.MAX_VALUE);
        CoverDetectorMath.Totals hugeTotals = CoverDetectorMath.sumFluids(new IFluidTankProperties[] { huge, huge });
        assertEquals(2L * Integer.MAX_VALUE, hugeTotals.stored);
        assertEquals(2L * Integer.MAX_VALUE, hugeTotals.capacity);
    }

    @Test
    void sumItemsHandlesZeroSlotsUnevenLimitsAndFiltering() {
        IItemHandler zeroSlots = mock(IItemHandler.class);
        when(zeroSlots.getSlots()).thenReturn(0);
        CoverDetectorMath.Totals emptyTotals = CoverDetectorMath.sumItems(zeroSlots);
        assertEquals(0L, emptyTotals.stored);
        assertEquals(0L, emptyTotals.capacity);
        verify(zeroSlots, never()).getSlotLimit(0);

        IItemHandler uneven = mock(IItemHandler.class);
        when(uneven.getSlots()).thenReturn(3);
        when(uneven.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 10));
        when(uneven.getStackInSlot(1)).thenReturn(ItemStack.EMPTY);
        when(uneven.getStackInSlot(2)).thenReturn(new ItemStack(Items.GOLD_INGOT, 5));
        when(uneven.getSlotLimit(0)).thenReturn(64);
        when(uneven.getSlotLimit(1)).thenReturn(16);
        when(uneven.getSlotLimit(2)).thenReturn(32);

        CoverDetectorMath.Totals totals = CoverDetectorMath.sumItems(uneven);
        assertEquals(15L, totals.stored);
        assertEquals(112L, totals.capacity);

        IItemHandler filtered = mock(IItemHandler.class);
        when(filtered.getSlots()).thenReturn(2);
        when(filtered.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 10));
        when(filtered.getStackInSlot(1)).thenReturn(ItemStack.EMPTY);
        assertEquals(10L, CoverDetectorMath.sumItemsFiltered(filtered, s -> s.getItem() == Items.IRON_INGOT));
        verify(filtered).getStackInSlot(0);
    }

    @Test
    void sumItemsFilteredSkipsNonEmptyStacksRejectedByPredicate() {
        IItemHandler handler = mock(IItemHandler.class);
        when(handler.getSlots()).thenReturn(2);
        when(handler.getStackInSlot(0)).thenReturn(new ItemStack(Items.COAL, 12));
        when(handler.getStackInSlot(1)).thenReturn(new ItemStack(Items.IRON_INGOT, 7));
        assertEquals(7L, CoverDetectorMath.sumItemsFiltered(handler, s -> s.getItem() == Items.IRON_INGOT));
    }
}
