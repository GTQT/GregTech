package gregtech.api.util.virtualregistry;

import gregtech.api.util.virtualregistry.entries.VirtualTank;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VirtualChestAndTankTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void virtualChestHandlesActiveOperationsAndLoadSuppression() {
        VirtualChest chest = new VirtualChest();
        int[] changes = { 0 };
        chest.setContentChangeListener(() -> changes[0]++);
        assertTrue(chest.isEmpty());
        assertTrue(chest.getFirstNonEmptyStack().isEmpty());
        assertEquals(0, chest.getOccupiedSlotCount());
        assertTrue(chest.insertItem(2, new ItemStack(Items.IRON_INGOT, 5), false).isEmpty());
        assertFalse(chest.isEmpty());
        assertEquals(5, chest.getFirstNonEmptyStack().getCount());
        assertEquals(1, chest.getOccupiedSlotCount());
        assertEquals(1, changes[0]);
        NBTTagCompound nbt = chest.serializeNBT();
        VirtualChest restored = new VirtualChest();
        restored.setContentChangeListener(() -> changes[0]++);
        restored.deserializeNBT(nbt);
        assertEquals(1, changes[0]);
        assertEquals(5, restored.getStackInSlot(2).getCount());
        assertTrue(restored.isSlotModifiable(0));
        assertTrue(restored.isSlotInsertReversible(8));
        assertFalse(restored.isSlotModifiable(9));
    }

    @Test
    void virtualChestIgnoresOperationsWhenInvalidated() {
        VirtualChest chest = new VirtualChest();
        chest.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 5));
        NBTTagCompound nbt = chest.serializeNBT();
        chest.invalidate();
        assertTrue(chest.isEmpty());
        assertEquals(0, chest.getSlotLimit(0));
        assertFalse(chest.isItemValid(0, new ItemStack(Items.COAL)));
        assertTrue(chest.extractItem(2, 5, false).isEmpty());
        assertEquals(2, chest.insertItem(0, new ItemStack(Items.COAL, 2), false).getCount());
        assertTrue(chest.getFirstNonEmptyStack().isEmpty());
        assertEquals(0, chest.getOccupiedSlotCount());
        chest.setStackInSlot(0, new ItemStack(Items.COAL));
        chest.deserializeNBT(nbt);
    }

    @Test
    void virtualTankHandlesFillDrainAndProperties() {
        VirtualTank tank = new VirtualTank(1000);
        int[] changes = { 0 };
        ((VirtualEntry) tank).setContentChangeListener(() -> changes[0]++);
        assertEquals(EntryTypes.ENDER_FLUID, tank.getType());
        assertTrue(tank.isEmpty());
        assertEquals(0, tank.fill(null, true));
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.WATER, 0), true));
        assertEquals(600, tank.fill(new FluidStack(FluidRegistry.WATER, 600), true));
        assertFalse(tank.isEmpty());
        assertEquals(600, tank.getInfo().fluid.amount);
        assertEquals(1, changes[0]);
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.LAVA, 100), true));
        assertEquals(400, tank.fill(new FluidStack(FluidRegistry.WATER, 500), true));
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.WATER, 10), true));
        IFluidTankProperties prop = tank.getTankProperties()[0];
        assertTrue(prop.canFill() && prop.canDrain());
        assertTrue(prop.canFillFluidType(null) && prop.canDrainFluidType(null));
        assertEquals(1000, prop.getCapacity());
        assertEquals(1000, prop.getContents().amount);
        assertNull(tank.drain((FluidStack) null, true));
        assertNull(tank.drain(new FluidStack(FluidRegistry.LAVA, 100), true));
        assertEquals(1000, tank.drain(new FluidStack(FluidRegistry.WATER, 1500), true).amount);
        assertEquals(3, changes[0]);
        assertTrue(tank.isEmpty());
    }

    @Test
    void virtualTankHandlesNbtSimulateDrainAndEquality() {
        assertEquals(0, new VirtualTank(-5).getCapacity());
        assertEquals(VirtualTank.DEFAULT_CAPACITY, new VirtualTank().getCapacity());
        VirtualTank tank = new VirtualTank(1000);
        int[] changes = { 0 };
        ((VirtualEntry) tank).setContentChangeListener(() -> changes[0]++);
        tank.setFluid(new FluidStack(FluidRegistry.WATER, 200));
        tank.setFluid(new FluidStack(FluidRegistry.WATER, 200));
        assertEquals(1, changes[0]);
        assertEquals(100, tank.drain(100, false).amount);
        assertEquals(100, tank.drain(100, true).amount);
        assertEquals(100, tank.getFluidAmount());
        assertNull(tank.drain(0, true));
        assertEquals(100, tank.drain(100, true).amount);
        assertTrue(tank.isEmpty());
        tank.setFluid(new FluidStack(FluidRegistry.WATER, 0));
        tank.setFluid(null);
        assertTrue(tank.isEmpty());
        IFluidTankProperties emptyProp = new VirtualTank(0).getTankProperties()[0];
        assertNull(emptyProp.getContents());
        assertFalse(emptyProp.canFill() || emptyProp.canDrain());
        FluidStack water = new FluidStack(FluidRegistry.WATER, 1);
        assertFalse(emptyProp.canFillFluidType(water) || emptyProp.canDrainFluidType(water));
    }

    @Test
    void virtualTankRoundTripsNbtAndComparesContents() {
        VirtualTank tank = new VirtualTank(1000);
        tank.setFluid(new FluidStack(FluidRegistry.WATER, 100));
        NBTTagCompound tag = tank.serializeNBT();
        VirtualTank loaded = new VirtualTank();
        loaded.deserializeNBT(tag);
        assertEquals(100, loaded.getFluidAmount());
        assertEquals(tank, tank);
        assertNotEquals(tank, null);
        assertNotEquals(tank, "x");
        loaded.setFluid(new FluidStack(FluidRegistry.LAVA, 100));
        assertNotEquals(tank, loaded);
        NBTTagCompound zeroFluid = tank.serializeNBT();
        zeroFluid.getCompoundTag("fluid").setInteger("Amount", 0);
        loaded.deserializeNBT(zeroFluid);
        assertTrue(loaded.isEmpty());
        assertFalse(new VirtualTank(100).serializeNBT().hasKey("fluid"));
        NBTTagCompound badFluid = tank.serializeNBT();
        badFluid.getCompoundTag("fluid").setString("FluidName", "no:such_fluid");
        loaded.deserializeNBT(badFluid);
        assertTrue(loaded.isEmpty());
        loaded.deserializeNBT(new NBTTagCompound());
        assertTrue(loaded.isEmpty());
    }

    @Test
    void virtualTankIgnoresOperationsWhenInvalidated() {
        VirtualTank tank = new VirtualTank(1000);
        tank.setFluid(new FluidStack(FluidRegistry.LAVA, 50));
        VirtualRegistryMap map = new VirtualRegistryMap();
        map.addEntry("t", tank);
        map.invalidateAll();
        tank.setFluid(new FluidStack(FluidRegistry.WATER, 10));
        assertNull(tank.getFluid());
        assertEquals(0, tank.getFluidAmount());
        tank.deserializeNBT(new NBTTagCompound());
        assertEquals(0, tank.getCapacity());
        assertEquals(0, tank.getInfo().capacity);
        assertEquals(0, tank.getTankProperties().length);
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.WATER, 10), true));
        assertNull(tank.drain(10, true));
        assertNull(tank.drain(new FluidStack(FluidRegistry.LAVA, 10), true));
    }

    @Property
    void virtualTankEqualsAndHashCodeAreConsistent(@ForAll @IntRange(min = 0, max = 500) int amt,
                                                   @ForAll int color) {
        VirtualTank a = new VirtualTank(1000);
        VirtualTank b = new VirtualTank(1000);
        a.setColor(color);
        b.setColor(color);
        if (amt > 0) {
            a.setFluid(new FluidStack(FluidRegistry.WATER, amt));
            b.setFluid(new FluidStack(FluidRegistry.WATER, amt));
        }
        assertEquals(a, b);
        assertEquals(b, a);
        assertEquals(a.hashCode(), b.hashCode());
        b.setColor(color ^ 1);
        assertNotEquals(a, b);
    }
}
