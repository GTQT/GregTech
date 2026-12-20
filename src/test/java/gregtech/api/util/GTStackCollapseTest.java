package gregtech.api.util;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.LargeSlotItemStackHandler;
import gregtech.api.unification.stack.ItemAndMetadata;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GTStackCollapseTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void collapseItemAndFluidListsAvoidIntMaxOverflowAndSkipEmpty() {
        List<ItemStack> items = new ArrayList<>(Arrays.asList(
                null, ItemStack.EMPTY,
                new ItemStack(Items.IRON_INGOT, Integer.MAX_VALUE - 5),
                new ItemStack(Items.IRON_INGOT, 20),
                new ItemStack(Items.GOLD_INGOT, 3)));
        GTStackUtils.collapseItemList(items, 100, false);
        assertEquals(4, items.size());
        GTStackUtils.collapseItemList(items);
        assertEquals(3, items.size());
        assertEquals(Integer.MAX_VALUE, items.get(0).getCount());
        assertEquals(15, items.get(1).getCount());
        List<FluidStack> fluids = new ArrayList<>(Arrays.asList(
                null, new FluidStack(FluidRegistry.WATER, 0),
                new FluidStack(FluidRegistry.WATER, Integer.MAX_VALUE - 5),
                new FluidStack(FluidRegistry.WATER, 20)));
        GTStackUtils.collapseFluidList(fluids, 100, false);
        assertEquals(3, fluids.size());
        GTStackUtils.collapseFluidList(fluids);
        assertEquals(2, fluids.size());
        assertEquals(Integer.MAX_VALUE, fluids.get(0).amount);
        assertEquals(15, fluids.get(1).amount);
    }

    @Test
    void collapseFluidTankContentsMergesDrainableAndSkipsNonDrainable() {
        FluidTank t1 = new FluidTank(new FluidStack(FluidRegistry.WATER, 400), 1000);
        FluidTank t2 = new FluidTank(new FluidStack(FluidRegistry.WATER, 700), 1000);
        FluidTank t3 = new FluidTank(1000);
        GTStackUtils.collapseFluidTankContents(new FluidTankList(true, t1, t2, t3));
        assertEquals(1000, t1.getFluidAmount());
        assertEquals(100, t2.getFluidAmount());
        assertEquals(0, t3.getFluidAmount());
        IFluidTank locked = mock(IFluidTank.class);
        when(locked.getCapacity()).thenReturn(1000);
        when(locked.getFluid()).thenReturn(new FluidStack(FluidRegistry.LAVA, 500));
        when(locked.drain(anyInt(), anyBoolean())).thenReturn(null);
        when(locked.fill(any(), anyBoolean())).thenReturn(0);
        FluidTank empty = new FluidTank(1000);
        GTStackUtils.collapseFluidTankContents(new FluidTankList(true, locked, empty));
        assertEquals(0, empty.getFluidAmount());
        IFluidTank refuser = mock(IFluidTank.class);
        when(refuser.getCapacity()).thenReturn(1000);
        when(refuser.getFluid()).thenReturn(null);
        when(refuser.drain(anyInt(), anyBoolean())).thenReturn(new FluidStack(FluidRegistry.LAVA, 200));
        when(refuser.fill(any(), anyBoolean())).thenReturn(0);
        GTStackUtils.collapseFluidTankContents(new FluidTankList(true, refuser));
        assertNull(refuser.getFluid());
    }

    @Test
    void collapseInventorySlotContentsHandlesNormalAndLargeHandlers() {
        ItemStackHandler normal = new ItemStackHandler(3);
        normal.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 40));
        normal.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 40));
        GTStackUtils.collapseInventorySlotContents(normal);
        assertEquals(64, normal.getStackInSlot(0).getCount());
        assertEquals(16, normal.getStackInSlot(1).getCount());
        assertTrue(normal.getStackInSlot(2).isEmpty());
        LargeSlotItemStackHandler large = new LargeSlotItemStackHandler(null, 2, null, false, () -> 500);
        large.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 100));
        large.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 100));
        GTStackUtils.collapseInventorySlotContents(large);
        assertEquals(200, large.getStackInSlot(0).getCount());
        assertTrue(large.getStackInSlot(1).isEmpty());
        assertTrue(GTStackUtils.hasMatchingItem(new ItemStack(Items.IRON_INGOT), large));
        assertFalse(GTStackUtils.hasMatchingItem(new ItemStack(Items.GOLD_INGOT), large));
        FluidTankList tanks = new FluidTankList(true, new FluidTank(new FluidStack(FluidRegistry.WATER, 10), 100));
        assertTrue(GTStackUtils.hasMatchingFluid(new FluidStack(FluidRegistry.WATER, 1), tanks));
        assertFalse(GTStackUtils.hasMatchingFluid(new FluidStack(FluidRegistry.LAVA, 1), tanks));
    }

    @Test
    void getOrWildcardMetaAndGetItemStackHandleMalformedInputsSafely() {
        Map<ItemAndMetadata, String> map = new HashMap<>();
        ItemAndMetadata specific = new ItemAndMetadata(Items.DYE, 4);
        ItemAndMetadata wildcard = new ItemAndMetadata(Items.DYE, OreDictionary.WILDCARD_VALUE);
        map.put(wildcard, "wild");
        assertEquals("wild", GTStackUtils.getOrWildcardMeta(map, specific));
        map.put(specific, "blue");
        assertEquals("blue", GTStackUtils.getOrWildcardMeta(map, specific));
        map.remove(wildcard);
        assertNull(GTStackUtils.getOrWildcardMeta(map, wildcard));
        assertSame(ItemStack.EMPTY, GTUtility.getItemStack(null, 0));
        assertSame(ItemStack.EMPTY, GTUtility.getItemStack("no_colon", 0));
        assertSame(ItemStack.EMPTY, GTUtility.getItemStack("minecraft:nonexistent_item_xyz", 5L));
        assertTrue(ItemStack.EMPTY.isEmpty());
        assertEquals(5, GTUtility.getItemStack("<minecraft:iron_ingot>", 5L).getCount());
    }
}
