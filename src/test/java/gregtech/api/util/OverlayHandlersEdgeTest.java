package gregtech.api.util;

import gregtech.api.capability.IMultipleTankHandler;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OverlayHandlersEdgeTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void overlayedItemHandlerProbesLockedUnstackableSlotAndHandlesZeroLimits() {
        IItemHandler locked = mock(IItemHandler.class);
        when(locked.getSlots()).thenReturn(2);
        when(locked.getStackInSlot(anyInt())).thenReturn(ItemStack.EMPTY);
        when(locked.getSlotLimit(0)).thenReturn(0);
        when(locked.getSlotLimit(1)).thenReturn(64);
        when(locked.isItemValid(anyInt(), any())).thenReturn(true);
        when(locked.insertItem(anyInt(), any(), anyBoolean())).thenAnswer(inv -> inv.getArgument(1));
        OverlayedItemHandler overlay = new OverlayedItemHandler(locked);
        assertEquals(2, overlay.getSlots());
        assertEquals(1, overlay.insertStackedItemStack(new ItemStack(Items.WOODEN_PICKAXE), 1));
        assertEquals(0, overlay.insertStackedItemStack(ItemStack.EMPTY, 0));
        assertEquals(5, overlay.insertStackedItemStack(new ItemStack(Items.IRON_INGOT), 5));
        overlay.reset();
    }

    @Test
    void overlayedItemHandlerHandlesFullSlotsAndPartialReset() {
        IItemHandler handler = mock(IItemHandler.class);
        when(handler.getSlots()).thenReturn(2);
        when(handler.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 64));
        when(handler.getStackInSlot(1)).thenReturn(ItemStack.EMPTY);
        when(handler.getSlotLimit(anyInt())).thenReturn(64);
        when(handler.isItemValid(anyInt(), any())).thenReturn(true);
        when(handler.insertItem(anyInt(), any(), anyBoolean())).thenReturn(ItemStack.EMPTY);
        OverlayedItemHandler overlay = new OverlayedItemHandler(handler);
        assertEquals(0, overlay.insertStackedItemStack(new ItemStack(Items.IRON_INGOT), 10));
        assertEquals(10, overlay.insertStackedItemStack(new ItemStack(Items.GOLD_INGOT), 10));
        overlay.reset();
        assertEquals(0, overlay.insertStackedItemStack(new ItemStack(Items.IRON_INGOT), 64));
        overlay.reset();
        assertEquals(0, overlay.insertStackedItemStack(new ItemStack(Items.GOLD_INGOT), 64));
    }

    @Test
    void overlayedFluidHandlerHandlesDistinctFillAndSingleLineBreakToString() {
        IFluidTankProperties p1 = mock(IFluidTankProperties.class);
        IFluidTankProperties p2 = mock(IFluidTankProperties.class);
        when(p1.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 100));
        when(p1.getCapacity()).thenReturn(500);
        when(p1.canFill()).thenReturn(true);
        when(p1.canFillFluidType(any())).thenReturn(true);
        when(p2.getContents()).thenReturn(null);
        when(p2.getCapacity()).thenReturn(500);
        when(p2.canFill()).thenReturn(true);
        when(p2.canFillFluidType(any())).thenReturn(true);
        IMultipleTankHandler.ITankEntry e1 = mock(IMultipleTankHandler.ITankEntry.class);
        IMultipleTankHandler.ITankEntry e2 = mock(IMultipleTankHandler.ITankEntry.class);
        when(e1.getTankProperties()).thenReturn(new IFluidTankProperties[] { p1 });
        when(e1.allowSameFluidFill()).thenReturn(false);
        when(e2.getTankProperties()).thenReturn(new IFluidTankProperties[] { p2 });
        when(e2.allowSameFluidFill()).thenReturn(false);
        IMultipleTankHandler multi = mock(IMultipleTankHandler.class);
        when(multi.getFluidTanks()).thenReturn(Arrays.asList(e1, e2));
        OverlayedFluidHandler overlay = new OverlayedFluidHandler(multi);
        assertEquals(400, overlay.insertFluid(new FluidStack(FluidRegistry.WATER, 600), 600));
        assertEquals(0, overlay.insertFluid(new FluidStack(FluidRegistry.WATER, 100), 0));
        String formatted = overlay.toString(true);
        assertFalse(formatted.contains("\n  \n  "));
        assertEquals("OverlayedFluidHandler[2;\n  water 500 / 500,\n  None 0 / 500\n]", formatted);
        assertEquals("OverlayedFluidHandler[2;water 500 / 500,None 0 / 500]", overlay.toString());
        overlay.reset();
    }

    @Test
    void overlayedFluidHandlerRejectsUnfillableTanks() {
        IFluidTankProperties p = mock(IFluidTankProperties.class);
        when(p.getContents()).thenReturn(null);
        when(p.getCapacity()).thenReturn(500);
        when(p.canFill()).thenReturn(false);
        IMultipleTankHandler.ITankEntry e = mock(IMultipleTankHandler.ITankEntry.class);
        when(e.getTankProperties()).thenReturn(new IFluidTankProperties[] { p });
        IMultipleTankHandler multi = mock(IMultipleTankHandler.class);
        when(multi.getFluidTanks()).thenReturn(Collections.singletonList(e));
        assertEquals(0, new OverlayedFluidHandler(multi).insertFluid(new FluidStack(FluidRegistry.WATER, 100), 100));
        when(p.canFill()).thenReturn(true);
        when(p.canFillFluidType(any())).thenReturn(false);
        assertEquals(0, new OverlayedFluidHandler(multi).insertFluid(new FluidStack(FluidRegistry.WATER, 100), 100));
    }

    @Test
    void overlayedItemHandlerHandlesPartialSlotAndDistinctItem() {
        IItemHandler inv = mock(IItemHandler.class);
        when(inv.getSlots()).thenReturn(2);
        when(inv.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 40));
        when(inv.getStackInSlot(1)).thenReturn(ItemStack.EMPTY);
        when(inv.getSlotLimit(anyInt())).thenReturn(64);
        when(inv.isItemValid(anyInt(), any())).thenReturn(true);
        when(inv.insertItem(anyInt(), any(), anyBoolean())).thenAnswer(invArg -> {
            ItemStack st = invArg.getArgument(1);
            return ((Integer) invArg.getArgument(0)) == 0 && st.getCount() > 24 ? st : ItemStack.EMPTY;
        });
        OverlayedItemHandler itemOv = new OverlayedItemHandler(inv);
        assertEquals(0, itemOv.insertStackedItemStack(new ItemStack(Items.IRON_INGOT), 24));
        assertEquals(0, itemOv.insertStackedItemStack(new ItemStack(Items.GOLD_INGOT), 10));
        assertEquals(1, itemOv.insertStackedItemStack(new ItemStack(Items.DIAMOND), 1));
        itemOv.reset();
        assertEquals(0, itemOv.insertStackedItemStack(new ItemStack(Items.IRON_INGOT), 24));
    }

    private static IMultipleTankHandler.ITankEntry tankEntry(IFluidTankProperties p, int amt, boolean same) {
        when(p.getCapacity()).thenReturn(500);
        when(p.canFill()).thenReturn(true);
        when(p.canFillFluidType(any())).thenReturn(true);
        IMultipleTankHandler.ITankEntry e = mock(IMultipleTankHandler.ITankEntry.class);
        when(e.getFluidAmount()).thenReturn(amt);
        when(e.getTankProperties()).thenReturn(new IFluidTankProperties[] { p });
        when(e.allowSameFluidFill()).thenReturn(same);
        return e;
    }

    @Test
    void overlayedFluidHandlerSortsEntriesAndCompletesFill() {
        IFluidTankProperties w1 = mock(IFluidTankProperties.class);
        IFluidTankProperties w2 = mock(IFluidTankProperties.class);
        when(w1.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 100));
        IMultipleTankHandler.ITankEntry e1 = tankEntry(w1, 100, true);
        IMultipleTankHandler.ITankEntry e2 = tankEntry(w2, 0, true);
        IMultipleTankHandler multi = mock(IMultipleTankHandler.class);
        when(multi.getFluidTanks()).thenReturn(Arrays.asList(e2, e1));
        OverlayedFluidHandler fluidOv = new OverlayedFluidHandler(multi);
        assertEquals(100, fluidOv.insertFluid(new FluidStack(FluidRegistry.WATER, 100), 100));
        fluidOv.reset();
        assertEquals(600, fluidOv.insertFluid(new FluidStack(FluidRegistry.WATER, 600), 600));
        assertEquals("OverlayedFluidHandler[2;water 500 / 500,water 200 / 500]", fluidOv.toString());
        when(w1.getContents()).thenReturn(null);
        IMultipleTankHandler.ITankEntry d1 = tankEntry(w1, 0, false);
        IMultipleTankHandler.ITankEntry d2 = tankEntry(w2, 0, false);
        when(multi.getFluidTanks()).thenReturn(Arrays.asList(d1, d2));
        assertEquals(500, new OverlayedFluidHandler(multi).insertFluid(new FluidStack(FluidRegistry.WATER, 700), 700));
        assertEquals(300, new OverlayedFluidHandler(multi).insertFluid(new FluidStack(FluidRegistry.WATER, 300), 300));
    }
}
