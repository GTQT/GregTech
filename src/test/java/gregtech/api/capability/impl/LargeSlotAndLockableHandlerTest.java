package gregtech.api.capability.impl;

import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LargeSlotAndLockableHandlerTest {

    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        water = RecipeUnitTestFixtures.testFluid("lockable_tank_water");
        oil = RecipeUnitTestFixtures.testFluid("lockable_tank_oil");
    }

    @ParameterizedTest
    @ValueSource(ints = { 255, 256, 512, 1024, 1500 })
    void largeSlotPreservesMultiplesOf256AcrossNbtRoundTrip(int count) {
        LargeSlotItemStackHandler source = new LargeSlotItemStackHandler(null, 2, null, false);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, count));
        NBTTagCompound saved = source.serializeNBT();

        LargeSlotItemStackHandler restored = new LargeSlotItemStackHandler(null, 2, null, false);
        restored.deserializeNBT(saved);
        assertEquals(count, restored.getStackInSlot(0).getCount());
        assertEquals(Items.IRON_INGOT, restored.getStackInSlot(0).getItem());
    }

    @Test
    void largeSlotGuardsNegativeExtractCopiesOnSimulateAndIgnoresBadNbt() {
        LargeSlotItemStackHandler handler = new LargeSlotItemStackHandler(null, 1, null, false, () -> 5000);
        handler.setStackInSlot(0, new ItemStack(Items.COAL, 10));
        assertTrue(handler.extractItem(0, -3, false).isEmpty());
        assertTrue(handler.extractItem(0, 0, false).isEmpty());

        ItemStack sim = handler.extractItem(0, 20, true);
        sim.setCount(1);
        assertEquals(10, handler.getStackInSlot(0).getCount());

        NBTTagCompound bad = handler.serializeNBT();
        NBTTagCompound sizes = new NBTTagCompound();
        sizes.setInteger("not_a_number", 999);
        sizes.setInteger("99", 999);
        sizes.setInteger("0", -5);
        bad.setTag("BigStackSize", sizes);
        handler.deserializeNBT(bad);
        assertEquals(10, handler.getStackInSlot(0).getCount());
        assertEquals(5000, handler.getSlotLimit(0));
    }

    @Test
    void lockableFluidTankPersistsLockedStateAndGuardsNullFluid() {
        LockableFluidTank tank = new LockableFluidTank(1000, null, false);
        assertEquals(400, tank.fill(new FluidStack(water, 400), true));
        assertEquals(water, tank.getLockedObject());
        tank.setLock(true);
        assertTrue(tank.isLocked());
        assertFalse(tank.canFillFluidType(null));
        assertFalse(tank.canFillFluidType(new FluidStack(oil, 100)));
        assertTrue(tank.canFillFluidType(new FluidStack(water, 100)));

        NBTTagCompound nbt = tank.writeToNBT(new NBTTagCompound());
        LockableFluidTank reloaded = new LockableFluidTank(1000, null, false);
        reloaded.readFromNBT(nbt);
        assertTrue(reloaded.isLocked());
        assertEquals(water, reloaded.getLockedObject());
        assertFalse(reloaded.canFillFluidType(new FluidStack(oil, 100)));
    }

    @Test
    void largeSlotExtractCoversEmptyFullPartialSimulateAndShortNbt() {
        int[] changes = { 0 };
        LargeSlotItemStackHandler handler = new LargeSlotItemStackHandler(null, 2, null, false) {
            @Override public void onContentsChanged(int slot) { changes[0]++; }
        };
        assertThrows(RuntimeException.class, () -> handler.extractItem(-1, 1, false));
        assertTrue(handler.extractItem(0, 1, false).isEmpty());
        handler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        changes[0] = 0;
        assertEquals(4, handler.extractItem(0, 4, true).getCount());
        assertEquals(10, handler.getStackInSlot(0).getCount());
        assertEquals(0, changes[0]);
        assertEquals(4, handler.extractItem(0, 4, false).getCount());
        assertEquals(6, handler.getStackInSlot(0).getCount());
        assertEquals(6, handler.extractItem(0, 6, false).getCount());
        assertTrue(handler.getStackInSlot(0).isEmpty());
        assertEquals(2, changes[0]);

        handler.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 127));
        assertFalse(handler.serializeNBT().hasKey("BigStackSize"));
        handler.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 128));
        NBTTagCompound nbt = handler.serializeNBT();
        nbt.getCompoundTag("BigStackSize").setInteger("-1", 50);
        nbt.getCompoundTag("BigStackSize").setInteger("0", 50);
        LargeSlotItemStackHandler restored = new LargeSlotItemStackHandler(null, 2, null, false);
        restored.deserializeNBT(nbt);
        assertEquals(128, restored.getStackInSlot(1).getCount());
        assertTrue(restored.getStackInSlot(0).isEmpty());
    }

    @Test
    void lockableFluidTankHandlesSetFluidSimulateAndUnlockedNbt() {
        LockableFluidTank tank = new LockableFluidTank(1000, null, false);
        assertFalse(tank.writeToNBT(new NBTTagCompound()).hasKey("LockedFluid"));
        assertEquals(300, tank.fill(new FluidStack(water, 300), false));
        assertEquals(null, tank.getLockedObject());

        tank.setFluid(null);
        assertEquals(null, tank.getLockedObject());
        tank.setFluid(new FluidStack(oil, 0));
        assertEquals(null, tank.getLockedObject());
        tank.setFluid(new FluidStack(oil, 200));
        assertEquals(oil, tank.getLockedObject());
        assertTrue(tank.canFillFluidType(new FluidStack(water, 50)));

        NBTTagCompound bareFluidNbt = new NBTTagCompound();
        bareFluidNbt.setString("FluidName", water.getName());
        bareFluidNbt.setInteger("Amount", 150);
        LockableFluidTank reloaded = new LockableFluidTank(1000, null, false);
        reloaded.readFromNBT(bareFluidNbt);
        assertFalse(reloaded.isLocked());
        assertEquals(water, reloaded.getLockedObject());
    }

    @Test
    void lockableFluidTankIgnoresEmptyOrZeroAmountFluidOnFillAndNbtLoad() {
        LockableFluidTank tank = new LockableFluidTank(1000, null, false);
        assertEquals(0, tank.fill(null, true));
        assertEquals(null, tank.getLockedObject());

        tank.setFluid(new FluidStack(oil, 0));
        assertEquals(0, tank.fill(new FluidStack(water, 0), true));
        assertEquals(null, tank.getLockedObject());

        LockableFluidTank emptyReload = new LockableFluidTank(1000, null, false);
        emptyReload.readFromNBT(new NBTTagCompound());
        assertEquals(null, emptyReload.getLockedObject());

        NBTTagCompound zeroFluidNbt = new NBTTagCompound();
        zeroFluidNbt.setString("FluidName", oil.getName());
        zeroFluidNbt.setInteger("Amount", 0);
        LockableFluidTank zeroReload = new LockableFluidTank(1000, null, false);
        zeroReload.readFromNBT(zeroFluidNbt);
        assertEquals(null, zeroReload.getLockedObject());
    }
}
