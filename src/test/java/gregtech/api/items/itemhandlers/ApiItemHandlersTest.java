package gregtech.api.items.itemhandlers;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.common.covers.filter.FluidFilterContainer;
import gregtech.common.covers.filter.ItemFilterContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApiItemHandlersTest {

    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        water = RecipeUnitTestFixtures.testFluid("api_item_handler_water");
        oil = RecipeUnitTestFixtures.testFluid("api_item_handler_oil");
    }

    @Test
    void filteredDualAndFluidTankEnforceFiltersOnInsertAndFillOnly() {
        ItemFilterContainer itemFilter = mock(ItemFilterContainer.class);
        FluidFilterContainer fluidFilter = mock(FluidFilterContainer.class);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
        ItemStack dirt = new ItemStack(Items.COAL, 2);
        FluidStack waterStack = new FluidStack(water, 200);
        FluidStack oilStack = new FluidStack(oil, 200);
        when(itemFilter.test(iron)).thenReturn(true);
        when(fluidFilter.test(waterStack)).thenReturn(true);

        DualHandler base = new DualHandler(new ItemStackHandler(1), new FluidTankList(false, new FluidTank(1000)), false);
        FilteredDualHandler dual = new FilteredDualHandler(base, itemFilter, fluidFilter);
        assertSame(dirt, dual.insertItem(0, dirt, false));
        assertTrue(dual.insertItem(0, iron, false).isEmpty());
        assertEquals(0, dual.fill(oilStack, true));
        assertEquals(200, dual.fill(waterStack, true));

        FilteredFluidTank tank = new FilteredFluidTank(new FluidTank(1000), fluidFilter);
        assertEquals(0, tank.fill(oilStack, true));
        assertEquals(200, tank.fill(waterStack, true));
        assertEquals(200, tank.getFluidAmount());
        assertEquals(1000, tank.getCapacity());
        assertEquals(water, tank.getFluid().getFluid());
        assertEquals(200, tank.drain(200, true).amount);
        assertEquals(1000, tank.getInfo().capacity);
    }

    @Test
    void filteredExportHandlerAllowsAllWhenFilterNullAndInaccessibleBlocksIo() {
        ItemStackHandler backing = new ItemStackHandler(1);
        FilteredExportItemHandler unfiltered = new FilteredExportItemHandler(backing, null);
        ItemStack apple = new ItemStack(Items.APPLE, 3);
        assertTrue(unfiltered.insertItem(0, apple, false).isEmpty());
        assertTrue(unfiltered.isItemValid(0, apple));

        InaccessibleItemStackHandler inaccessible = new InaccessibleItemStackHandler(null);
        inaccessible.setStackInSlot(0, apple);
        assertSame(apple, inaccessible.insertItem(0, apple, false));
        assertTrue(inaccessible.extractItem(0, 1, false).isEmpty());
    }

    @Test
    void gtItemStackHandlerAndLockableHandlerPersistFlagsAndFilterItems() {
        GTItemStackHandler gt = new GTItemStackHandler(null, 2);
        gt.setAllowSameItemInsert(false);
        assertFalse(gt.getAllowSameItemInsert());
        gt.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        ItemStack dup = new ItemStack(Items.IRON_INGOT, 1);
        assertSame(dup, gt.insertItem(1, dup, false));
        NBTTagCompound saved = gt.serializeNBT();
        GTItemStackHandler gtReloaded = new GTItemStackHandler(null, 2);
        gtReloaded.deserializeNBT(saved);
        assertFalse(gtReloaded.getAllowSameItemInsert());

        LockableItemStackHandler lockable = new LockableItemStackHandler(null, false);
        lockable.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 2));
        lockable.setLock(true);
        assertTrue(lockable.isLocked());
        assertEquals(Items.GOLD_INGOT, lockable.getLockedObject().getItem());
        assertFalse(lockable.isItemValid(0, dup));
        assertSame(dup, lockable.insertItem(0, dup, false));
        LockableItemStackHandler lockReloaded = new LockableItemStackHandler(null, false);
        lockReloaded.deserializeNBT(lockable.serializeNBT());
        assertTrue(lockReloaded.isLocked());
        assertEquals(Items.GOLD_INGOT, lockReloaded.getLockedObject().getItem());
    }
}
