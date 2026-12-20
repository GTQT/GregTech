package gregtech.api.util;

import gregtech.api.capability.impl.FluidTankList;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsBulkAndEmptySlotTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void addItemsAndFluidsSimulateThenInsertAtomically() {
        ItemStackHandler inv = new ItemStackHandler(1);
        assertFalse(GTTransferUtils.addItemsToItemHandler(inv, true,
                Arrays.asList(new ItemStack(Items.IRON_INGOT, 40), new ItemStack(Items.IRON_INGOT, 30))));
        assertTrue(inv.getStackInSlot(0).isEmpty());
        assertTrue(GTTransferUtils.addItemsToItemHandler(inv, true,
                Collections.singletonList(new ItemStack(Items.IRON_INGOT, 40))));
        assertTrue(GTTransferUtils.addItemsToItemHandler(inv, false,
                Collections.singletonList(new ItemStack(Items.IRON_INGOT, 40))));
        assertEquals(40, inv.getStackInSlot(0).getCount());
        FluidTankList tanks = new FluidTankList(true, new FluidTank(500));
        FluidStack water = new FluidStack(FluidRegistry.WATER, 400);
        assertFalse(GTTransferUtils.addFluidsToFluidHandler(tanks, true,
                Arrays.asList(water, new FluidStack(FluidRegistry.WATER, 200))));
        assertTrue(GTTransferUtils.addFluidsToFluidHandler(tanks, true, Collections.singletonList(water)));
        assertTrue(GTTransferUtils.addFluidsToFluidHandler(tanks, false, Collections.singletonList(water)));
        assertEquals(400, tanks.getTankAt(0).getFluidAmount());
    }

    @Test
    void insertToEmptySkipsOccupiedMatchingSlots() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        ItemStack rem = GTTransferUtils.insertToEmpty(inv, new ItemStack(Items.IRON_INGOT, 5), false);
        assertTrue(rem.isEmpty());
        assertEquals(1, inv.getStackInSlot(0).getCount());
        assertEquals(5, inv.getStackInSlot(1).getCount());
        assertEquals(2, GTTransferUtils.insertToEmpty(null, new ItemStack(Items.IRON_INGOT, 2), true).getCount());
    }

    @Test
    void transferFluidsAndExactFluidStackRespectLimitsAndRollback() {
        FluidTank src = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 1000);
        FluidTank dst = new FluidTank(600);
        GTTransferUtils.FluidTransferResult partial = GTTransferUtils.transferFluidsDetailed(src, dst, 400, f -> true);
        assertEquals(GTTransferUtils.FluidTransferStatus.COMPLETE, partial.status);
        assertEquals(400, partial.transferred);
        assertEquals(600, src.getFluidAmount());
        assertEquals(400, dst.getFluidAmount());
        assertFalse(GTTransferUtils.transferExactFluidStack(src, dst, new FluidStack(FluidRegistry.WATER, 300)));
        assertEquals(200, GTTransferUtils.transferExactFluidStackAmount(src, dst,
                new FluidStack(FluidRegistry.WATER, 200)));
        assertEquals(0, GTTransferUtils.transferExactFluidStackAmount(src, dst, null));
        assertFalse(GTTransferUtils.transferExactFluidStack(src, dst, new FluidStack(FluidRegistry.WATER, 0)));
    }
}
