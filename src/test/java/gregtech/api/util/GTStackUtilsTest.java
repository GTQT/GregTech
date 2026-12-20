package gregtech.api.util;

import gregtech.api.capability.IMultipleTankHandler;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GTStackUtilsTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void intCountNbtRoundTripsLargeAndEmptyStacks() {
        ItemStack large = new ItemStack(Items.IRON_INGOT, 500);
        NBTTagCompound tag = GTStackUtils.writeItemStackWithIntCount(large);
        assertEquals(500, tag.getInteger(GTStackUtils.NBT_EXACT_ITEM_COUNT));
        assertEquals(1, tag.getByte("Count"));
        assertEquals(500, GTStackUtils.readItemStackWithIntCount(tag).getCount());
        NBTTagCompound dirty = new NBTTagCompound();
        dirty.setInteger(GTStackUtils.NBT_EXACT_ITEM_COUNT, 77);
        NBTTagCompound emptyTag = GTStackUtils.writeItemStackWithIntCount(ItemStack.EMPTY, dirty);
        assertEquals(0, emptyTag.getByte("Count"));
        assertFalse(emptyTag.hasKey(GTStackUtils.NBT_EXACT_ITEM_COUNT));
        assertTrue(GTStackUtils.readItemStackWithIntCount(emptyTag).isEmpty());
        NBTTagCompound zeroExact = tag.copy();
        zeroExact.setInteger(GTStackUtils.NBT_EXACT_ITEM_COUNT, 0);
        assertTrue(GTStackUtils.readItemStackWithIntCount(zeroExact).isEmpty());
        NBTTagCompound plain = new ItemStack(Items.COAL, 3).writeToNBT(new NBTTagCompound());
        assertEquals(3, GTStackUtils.readItemStackWithIntCount(plain).getCount());
    }

    @Test
    void writeAndReadItemsPersistOnlyValidSlots() {
        ItemStackHandler src = new ItemStackHandler(2);
        src.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 4));
        NBTTagCompound tag = new NBTTagCompound();
        GTStackUtils.writeItems(src, "inv", tag);
        ItemStackHandler dst = new ItemStackHandler(2);
        GTStackUtils.readItems(dst, "missing", tag);
        assertTrue(dst.getStackInSlot(1).isEmpty());
        GTStackUtils.readItems(dst, "inv", tag);
        assertEquals(4, dst.getStackInSlot(1).getCount());
        tag.getTagList("inv", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0).setInteger("Slot", 9);
        GTStackUtils.readItems(new ItemStackHandler(1), "inv", tag);
    }

    @Test
    void handlerViewsReflectLiveMutations() {
        ItemStackHandler items = new ItemStackHandler(2);
        List<ItemStack> itemList = GTStackUtils.itemHandlerToList(items);
        assertEquals(2, itemList.size());
        assertTrue(itemList.set(0, new ItemStack(Items.IRON_INGOT, 3)).isEmpty());
        assertEquals(3, itemList.get(0).getCount());
        itemList.set(0, null);
        assertTrue(items.getStackInSlot(0).isEmpty());
        FluidTank tank = new FluidTank(1000);
        IMultipleTankHandler.ITankEntry entry = mock(IMultipleTankHandler.ITankEntry.class);
        when(entry.getDelegate()).thenReturn(tank);
        when(entry.getFluid()).thenAnswer(inv -> tank.getFluid());
        IMultipleTankHandler multi = mock(IMultipleTankHandler.class);
        when(multi.getFluidTanks()).thenReturn(Collections.singletonList(entry));
        List<FluidStack> fluids = GTStackUtils.fluidHandlerToList(multi);
        assertEquals(1, fluids.size());
        assertNull(fluids.set(0, new FluidStack(FluidRegistry.WATER, 250)));
        assertEquals(250, fluids.get(0).amount);
        assertEquals(250, fluids.set(0, new FluidStack(FluidRegistry.LAVA, 100)).amount);
        assertEquals(FluidRegistry.LAVA, fluids.get(0).getFluid());
    }

    @Test
    void copyHelpersAndNbtAndUnmodifiableOrEmptyPreserveSemantics() {
        ItemStack ingot = new ItemStack(Items.IRON_INGOT, 5);
        NBTTagCompound nbt = GTStackUtils.getOrCreateNbtCompound(ingot);
        assertSame(nbt, GTStackUtils.getOrCreateNbtCompound(ingot));
        assertNotSame(ingot, GTStackUtils.copy(ingot));
        assertSame(ItemStack.EMPTY, GTStackUtils.copy(ItemStack.EMPTY));
        assertSame(ItemStack.EMPTY, GTStackUtils.copy(5, ItemStack.EMPTY));
        assertEquals(2, GTStackUtils.copy(2, ingot).getCount());
        assertEquals(2, GTStackUtils.copyStackList(Arrays.asList(ingot, ItemStack.EMPTY)).size());
        assertThrows(IllegalArgumentException.class, GTStackUtils::copyFirst);
        assertThrows(IllegalArgumentException.class, () -> GTStackUtils.copyFirst(3));
        assertSame(ItemStack.EMPTY, GTStackUtils.copyFirst(ItemStack.EMPTY));
        assertSame(ItemStack.EMPTY, GTStackUtils.copyFirst(3, ItemStack.EMPTY));
        assertEquals(5, GTStackUtils.copyFirst(ItemStack.EMPTY, ingot).getCount());
        assertEquals(3, GTStackUtils.copyFirst(3, ItemStack.EMPTY, ingot).getCount());
        FluidStack water = new FluidStack(FluidRegistry.WATER, 100);
        assertEquals(1, GTStackUtils.copyFluidList(Collections.singletonList(water)).size());
        assertEquals(50, GTStackUtils.copy(50, water).amount);
        assertNull(GTStackUtils.copy(50, (FluidStack) null));
        assertNull(GTStackUtils.copy((FluidStack) null));
        assertEquals(100, GTStackUtils.copy(water).amount);
        assertTrue(GTStackUtils.areFluidStacksEqual(null, null) && !GTStackUtils.areFluidStacksEqual(null, water));
        assertTrue(GTStackUtils.areFluidStacksEqual(water, new FluidStack(FluidRegistry.WATER, 10)));
        assertFalse(GTStackUtils.areFluidStacksEqual(water, new FluidStack(FluidRegistry.LAVA, 100)));
        assertTrue(GTStackUtils.unmodifiableOrEmpty(null).isEmpty());
        List<String> ro = GTStackUtils.unmodifiableOrEmpty(Collections.singletonList("a"));
        assertEquals(Collections.singletonList("a"), ro);
        assertThrows(UnsupportedOperationException.class, () -> ro.add("b"));
    }
}
