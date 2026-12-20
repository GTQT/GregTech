package gregtech.api.util;

import gregtech.api.capability.impl.FluidHandlerProxy;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsReturnAndRollbackGapTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void returnItemsToSourceHandlesPreferredSlotCrossSlotAndEmpty() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        assertTrue(GTTransferUtils.tryReturnItemsToSource(inv, 0, ItemStack.EMPTY, 0, false).isEmpty());
        ItemStack rem = GTTransferUtils.tryReturnItemsToSource(inv, 0, new ItemStack(Items.IRON_INGOT, 5), 0, true);
        assertTrue(rem.isEmpty());
        assertEquals(5, inv.getStackInSlot(1).getCount());
        ItemStack kept = GTTransferUtils.tryReturnItemsToSource(inv, 0, new ItemStack(Items.IRON_INGOT, 5), 0, false);
        assertEquals(5, kept.getCount());
    }

    @Test
    void returnItemsToSourceStopsAtProxyAndExcessiveDelegateDepth() {
        IItemHandler leaf = new ItemStackHandler(1);
        ItemHandlerProxy proxy = new ItemHandlerProxy(leaf, new ItemStackHandler(1));
        ItemStack rem = GTTransferUtils.returnItemsToSource(proxy, 0, new ItemStack(Items.IRON_INGOT, 4));
        assertEquals(4, rem.getCount());
        IItemHandler deep = new ItemStackHandler(1);
        for (int i = 0; i < 10; i++) {
            deep = new ItemHandlerDelegate(deep) {};
        }
        ItemStack deepRem = GTTransferUtils.tryReturnItemsToSource(deep, 0, new ItemStack(Items.IRON_INGOT, 3), 9);
        assertEquals(3, deepRem.getCount());
        ItemHandlerList list = new ItemHandlerList(Arrays.asList(new ItemStackHandler(1), new ItemStackHandler(1)));
        assertTrue(GTTransferUtils.returnItemsToSource(list, 1, new ItemStack(Items.GOLD_INGOT, 2)).isEmpty());
        assertEquals(2, list.getStackInSlot(1).getCount());
    }

    @Test
    void rollbackFluidToSourceUsesProxyOutputAndRejectsZeroAmount() {
        FluidTank input = new FluidTank(1000);
        FluidTank output = new FluidTank(1000);
        FluidHandlerProxy proxy = new FluidHandlerProxy(input, output);
        assertEquals(0, GTTransferUtils.rollbackFluidToSource(output, new FluidStack(FluidRegistry.WATER, 100), 0));
        assertEquals(250, GTTransferUtils.rollbackFluidToSource(proxy, new FluidStack(FluidRegistry.WATER, 250), 250));
        assertEquals(0, input.getFluidAmount());
        assertEquals(250, output.getFluidAmount());
        assertEquals(0, GTTransferUtils.rollbackFluidToSource(proxy,
                new FluidStack(FluidRegistry.WATER, 100), -5));
    }
}
