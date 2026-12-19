package gregtech.common.metatileentities.multi;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemTransferTestDoubles;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockAuxiliaryHelperTransferTest {

    @Test
    void sumBoilerWaterSkipsEmptyNullAndNonMatchingTanks() {
        Predicate<FluidStack> waterOnly = s -> s.getFluid() == FluidRegistry.WATER;
        assertEquals(0, MultiblockAuxiliaryHelper.sumBoilerWater(null, waterOnly, false));
        assertEquals(0, MultiblockAuxiliaryHelper.sumBoilerWater(Collections.emptyList(), waterOnly, true));
        IFluidTank water = new FluidTank(new FluidStack(FluidRegistry.WATER, 400), 1000);
        IFluidTank lava = new FluidTank(new FluidStack(FluidRegistry.LAVA, 900), 2000);
        IFluidTank empty = new FluidTank(3000);
        IFluidTank zeroOrNeg = Mockito.mock(IFluidTank.class);
        Mockito.when(zeroOrNeg.getFluid()).thenReturn(new FluidStack(FluidRegistry.WATER, 10));
        Mockito.when(zeroOrNeg.getFluidAmount()).thenReturn(-5);
        Mockito.when(zeroOrNeg.getCapacity()).thenReturn(0);
        List<IFluidTank> tanks = Arrays.asList(null, empty, lava, water, zeroOrNeg);
        assertEquals(400, MultiblockAuxiliaryHelper.sumBoilerWater(tanks, waterOnly, false));
        assertEquals(1000, MultiblockAuxiliaryHelper.sumBoilerWater(tanks, waterOnly, true));
    }

    @Test
    void sumBoilerWaterSaturatesAtIntegerMaxValue() {
        Predicate<FluidStack> waterOnly = s -> s.getFluid() == FluidRegistry.WATER;
        FluidStack waterStack = new FluidStack(FluidRegistry.WATER, 1);
        IFluidTank tankA = Mockito.mock(IFluidTank.class);
        Mockito.when(tankA.getFluid()).thenReturn(waterStack);
        Mockito.when(tankA.getFluidAmount()).thenReturn(Integer.MAX_VALUE - 10);
        Mockito.when(tankA.getCapacity()).thenReturn(Integer.MAX_VALUE - 10);
        IFluidTank tankB = Mockito.mock(IFluidTank.class);
        Mockito.when(tankB.getFluid()).thenReturn(waterStack);
        Mockito.when(tankB.getFluidAmount()).thenReturn(10);
        Mockito.when(tankB.getCapacity()).thenReturn(25);
        List<IFluidTank> tanks = Arrays.asList(tankA, tankB);
        assertEquals(Integer.MAX_VALUE, MultiblockAuxiliaryHelper.sumBoilerWater(tanks, waterOnly, false));
        assertEquals(Integer.MAX_VALUE, MultiblockAuxiliaryHelper.sumBoilerWater(tanks, waterOnly, true));
    }

    @Test
    void collectItemStorageHandlersExcludesGhostsAndFlattensWrappers() {
        assertTrue(MultiblockAuxiliaryHelper.collectItemStorageHandlers(Collections.emptyList()).isEmpty());
        IItemHandlerModifiable storageA = new ItemStackHandler(1);
        IItemHandlerModifiable storageB = new ItemStackHandler(1);
        IItemHandlerModifiable storageC = new ItemStackHandler(1);
        IItemHandler nonModifiable = Mockito.mock(IItemHandler.class);
        GhostCircuitItemStackHandler ghost = new GhostCircuitItemStackHandler(null);
        ItemHandlerList inner = new ItemHandlerList(storageC, new GhostCircuitItemStackHandler(null));
        DualHandler dualWithStorage = new DualHandler(storageB, new FluidTank(1000), false);
        DualHandler dualWithGhost = new DualHandler(new GhostCircuitItemStackHandler(null), new FluidTank(1000), false);
        DualHandler dualWithList = new DualHandler(inner, new FluidTank(1000), false);
        ItemHandlerList nested = new ItemHandlerList(ghost, storageA, nonModifiable);
        List<IItemHandlerModifiable> result = MultiblockAuxiliaryHelper.collectItemStorageHandlers(
                Arrays.asList(null, nested, dualWithStorage, dualWithGhost, dualWithList));
        assertEquals(3, result.size());
        assertSame(storageA, result.get(0));
        assertSame(storageB, result.get(1));
        assertSame(storageC, result.get(2));
    }

    @Test
    void insertItemHandlesNullEmptySimulateAndMultiSlotFit() {
        ItemStack apples = new ItemStack(Items.APPLE, 10);
        assertSame(apples, MultiblockAuxiliaryHelper.insertItem(null, apples, false));
        ItemStackHandler target = new ItemStackHandler(2);
        assertSame(ItemStack.EMPTY, MultiblockAuxiliaryHelper.insertItem(target, ItemStack.EMPTY, false));
        assertEquals(10, MultiblockAuxiliaryHelper.insertItem(new ItemStackHandler(0), apples, false).getCount());
        target.setStackInSlot(0, new ItemStack(Items.APPLE, 60));
        ItemStack simRem = MultiblockAuxiliaryHelper.insertItem(target, apples, true);
        assertTrue(simRem.isEmpty());
        assertEquals(60, target.getStackInSlot(0).getCount());
        assertTrue(target.getStackInSlot(1).isEmpty());
        ItemStack realRem = MultiblockAuxiliaryHelper.insertItem(target, apples, false);
        assertTrue(realRem.isEmpty());
        assertEquals(64, target.getStackInSlot(0).getCount());
        assertEquals(6, target.getStackInSlot(1).getCount());
        assertEquals(10, apples.getCount());
    }

    @Test
    void insertItemStopsOnceRemainderIsEmptyAndReturnsOverflowWhenFull() {
        ItemStackHandler target = new ItemStackHandler(2);
        ItemStack exact = new ItemStack(Items.IRON_INGOT, 5);
        assertTrue(MultiblockAuxiliaryHelper.insertItem(target, exact, false).isEmpty());
        assertEquals(5, target.getStackInSlot(0).getCount());
        assertTrue(target.getStackInSlot(1).isEmpty());
        target.setStackInSlot(0, new ItemStack(Items.APPLE, 64));
        target.setStackInSlot(1, new ItemStack(Items.APPLE, 64));
        ItemStack overflow = MultiblockAuxiliaryHelper.insertItem(target, new ItemStack(Items.APPLE, 7), false);
        assertEquals(7, overflow.getCount());
    }

    @Test
    void distributeItemsMapsBySlotAndSkipsEmptyOrUnmatchedSlots() {
        ItemStackHandler input = new ItemStackHandler(3);
        input.setStackInSlot(0, new ItemStack(Items.APPLE, 12));
        input.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 9));
        ItemStackHandler out0 = new ItemStackHandler(1);
        ItemStackHandler out1 = new ItemStackHandler(1);
        MultiblockAuxiliaryHelper.distributeItems(null, Collections.singletonList(out0));
        MultiblockAuxiliaryHelper.distributeItems(input, null);
        MultiblockAuxiliaryHelper.distributeItems(input, Collections.emptyList());
        MultiblockAuxiliaryHelper.distributeItems(input, Arrays.asList(out0, out1));
        assertTrue(input.getStackInSlot(0).isEmpty());
        assertEquals(12, out0.getStackInSlot(0).getCount());
        assertTrue(out1.getStackInSlot(0).isEmpty());
        assertEquals(9, input.getStackInSlot(2).getCount());
    }

    @Test
    void distributeItemsRespectsPartialSpaceAndFullTargets() {
        ItemStackHandler input = new ItemStackHandler(2);
        input.setStackInSlot(0, new ItemStack(Items.APPLE, 20));
        input.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 10));
        ItemStackHandler out0 = new ItemStackHandler(1);
        out0.setStackInSlot(0, new ItemStack(Items.APPLE, 58));
        ItemStackHandler out1 = new ItemStackHandler(1);
        out1.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        MultiblockAuxiliaryHelper.distributeItems(input, Arrays.asList(out0, out1));
        assertEquals(14, input.getStackInSlot(0).getCount());
        assertEquals(64, out0.getStackInSlot(0).getCount());
        assertEquals(10, input.getStackInSlot(1).getCount());
    }

    @Test
    void distributeItemsRefundsLeftoverAndSkipsEmptyRealExtract() {
        ItemStackHandler input = new ItemStackHandler(1);
        input.setStackInSlot(0, new ItemStack(Items.APPLE, 10));
        IItemHandler partial = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.APPLE);
        MultiblockAuxiliaryHelper.distributeItems(input, Collections.singletonList(partial));
        assertEquals(6, input.getStackInSlot(0).getCount());
        assertEquals(4, partial.getStackInSlot(0).getCount());
        IItemHandlerModifiable phantomSource = Mockito.mock(IItemHandlerModifiable.class);
        Mockito.when(phantomSource.getSlots()).thenReturn(1);
        Mockito.when(phantomSource.getStackInSlot(0)).thenReturn(new ItemStack(Items.APPLE, 5));
        Mockito.when(phantomSource.extractItem(0, 5, false)).thenReturn(ItemStack.EMPTY);
        ItemStackHandler target = new ItemStackHandler(1);
        MultiblockAuxiliaryHelper.distributeItems(phantomSource, Collections.singletonList(target));
        assertTrue(target.getStackInSlot(0).isEmpty());
    }
}
