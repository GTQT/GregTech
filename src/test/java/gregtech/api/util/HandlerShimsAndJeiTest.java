package gregtech.api.util;

import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.FluidTankList;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import mezz.jei.api.gui.IGuiFluidStackGroup;
import mezz.jei.api.gui.IGuiIngredient;
import mezz.jei.api.gui.IGuiItemStackGroup;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class HandlerShimsAndJeiTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void fluidTankSwitchShimDelegatesWhenSetAndReturnsEmptyWhenNull() {
        FluidTankSwitchShim shim = new FluidTankSwitchShim(null);
        assertNull(shim.getFluid());
        assertEquals(0, shim.getFluidAmount());
        assertEquals(0, shim.getCapacity());
        assertEquals(0, shim.getInfo().capacity);
        assertEquals(0, shim.getTankProperties().length);
        assertEquals(0, shim.fill(new FluidStack(FluidRegistry.WATER, 100), true));
        assertNull(shim.drain(new FluidStack(FluidRegistry.WATER, 100), true));
        assertNull(shim.drain(100, true));
        FluidTank real = new FluidTank(1000);
        shim.changeTank(real);
        assertEquals(300, shim.fill(new FluidStack(FluidRegistry.WATER, 300), true));
        assertEquals(300, shim.getFluid().amount);
        assertEquals(300, new FluidTankSwitchShim(real).getFluidAmount());
        assertEquals(300, shim.getFluidAmount());
        assertEquals(1000, shim.getCapacity());
        assertEquals(1000, shim.getInfo().capacity);
        assertEquals(1, shim.getTankProperties().length);
        assertEquals(100, shim.drain(new FluidStack(FluidRegistry.WATER, 100), true).amount);
        assertEquals(50, shim.drain(50, true).amount);
        IFluidTank plainOnly = mock(IFluidTank.class);
        assertThrows(IllegalArgumentException.class, () -> shim.changeTank(plainOnly));
    }

    @Test
    void itemContainerSwitchShimAndGtqtUtilityWork() {
        ItemStackHandler inv = new ItemStackHandler(2);
        ItemContainerSwitchShim shim = new ItemContainerSwitchShim(inv);
        assertEquals(2, shim.getSlots());
        assertTrue(shim.isItemValid(0, new ItemStack(Items.IRON_INGOT)));
        shim.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        assertEquals(5, shim.getStackInSlot(0).getCount());
        assertEquals(64, shim.getSlotLimit(0));
        assertTrue(shim.insertItem(1, new ItemStack(Items.COAL, 2), false).isEmpty());
        assertEquals(1, shim.extractItem(1, 1, false).getCount());
        assertTrue(shim.isSlotModifiable(0));
        assertTrue(shim.isSlotInsertReversible(0));
        shim.changeInventory(new ItemStackHandler(1));
        assertEquals(1, shim.getSlots());
        IItemHandlerModifiable deny = mock(IItemHandlerModifiable.class,
                withSettings().extraInterfaces(ISlotModifiableHandler.class));
        shim.changeInventory(deny);
        assertFalse(shim.isItemValid(0, ItemStack.EMPTY) || shim.isSlotModifiable(0) || shim.isSlotInsertReversible(0));
        assertTrue(GTQTUtility.isInventoryEmpty(new ItemStackHandler(1)));
        assertFalse(GTQTUtility.isInventoryEmpty(inv));
        assertTrue(GTQTUtility.isFluidTankListEmpty(new FluidTankList(true,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 0), 1000))));
        assertFalse(GTQTUtility.isFluidTankListEmpty(new FluidTankList(true,
                new FluidTank(new FluidStack(FluidRegistry.WATER, 1), 1000))));
        FluidTankList single = new FluidTankList(true, new FluidTank(500));
        assertSame(single, GTQTUtility.mergeTankHandlers(Collections.singletonList(single), true));
        assertEquals(0, GTQTUtility.mergeTankHandlers(Collections.emptyList(), false).getTanks());
        assertEquals(2, GTQTUtility.mergeTankHandlers(Arrays.asList(single, single), false).getTanks());
    }

    @SuppressWarnings("unchecked")
    private static <T> IGuiIngredient<T> ingredient(boolean input, T value) {
        IGuiIngredient<T> ing = mock(IGuiIngredient.class);
        when(ing.isInput()).thenReturn(input);
        when(ing.getDisplayedIngredient()).thenReturn(value);
        return ing;
    }

    @SuppressWarnings("unchecked")
    @Test
    void jeiUtilCollectsInputAndOutputItemsIncludingEmptyItemStack() {
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
        Map<Integer, IGuiIngredient<ItemStack>> map = new HashMap<>();
        map.put(0, ingredient(true, iron));
        map.put(1, ingredient(true, ItemStack.EMPTY));
        map.put(2, ingredient(false, null));
        map.put(3, ingredient(false, ItemStack.EMPTY));
        IGuiItemStackGroup group = mock(IGuiItemStackGroup.class);
        when(group.getGuiIngredients()).thenReturn((Map) map);
        Int2ObjectMap<ItemStack> inputs = JEIUtil.getDisplayedInputItemStacks(group, true, true);
        assertEquals(2, inputs.size());
        assertNotSame(iron, inputs.get(0));
        assertSame(ItemStack.EMPTY, inputs.get(1));
        Int2ObjectMap<ItemStack> outputs = JEIUtil.getDisplayedOutputItemStacks(group, true, false);
        assertEquals(2, outputs.size());
        assertSame(ItemStack.EMPTY, outputs.get(2));
        assertSame(ItemStack.EMPTY, outputs.get(3));
        assertEquals(1, JEIUtil.getDisplayedInputItemStacks(group, false, false).size());
        assertEquals(0, JEIUtil.getDisplayedOutputItemStacks(group, false, false).size());
        map.put(4, ingredient(false, iron));
        assertNotSame(iron, JEIUtil.getDisplayedOutputItemStacks(group, false, true).get(4));
        assertSame(iron, JEIUtil.getDisplayedOutputItemStacks(group, false, false).get(4));
        IGuiItemStackGroup emptyItems = mock(IGuiItemStackGroup.class);
        when(emptyItems.getGuiIngredients()).thenReturn(Collections.emptyMap());
        assertTrue(JEIUtil.getDisplayedInputItemStacks(emptyItems, true, false).isEmpty());
        assertTrue(JEIUtil.getDisplayedOutputItemStacks(emptyItems, true, false).isEmpty());
    }

    @SuppressWarnings("unchecked")
    @Test
    void jeiUtilCollectsInputAndOutputFluidsAndHandlesEmptyGroups() {
        IGuiIngredient<FluidStack> in = mock(IGuiIngredient.class);
        IGuiIngredient<FluidStack> out = mock(IGuiIngredient.class);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 100);
        when(in.isInput()).thenReturn(true);
        when(in.getDisplayedIngredient()).thenReturn(water);
        when(out.isInput()).thenReturn(false);
        when(out.getDisplayedIngredient()).thenReturn(null);
        Map<Integer, IGuiIngredient<FluidStack>> map = new HashMap<>();
        map.put(0, in);
        map.put(1, out);
        IGuiFluidStackGroup group = mock(IGuiFluidStackGroup.class);
        when(group.getGuiIngredients()).thenReturn((Map) map);
        assertNotSame(water, JEIUtil.getDisplayedInputFluidStacks(group, false, true).get(0));
        assertSame(water, JEIUtil.getDisplayedInputFluidStacks(group, false, false).get(0));
        assertTrue(JEIUtil.getDisplayedOutputFluidStacks(group, true, false).containsKey(1));
        assertTrue(JEIUtil.getDisplayedOutputFluidStacks(group, false, false).isEmpty());
        map.put(2, ingredient(true, null));
        map.put(3, ingredient(false, water));
        assertTrue(JEIUtil.getDisplayedInputFluidStacks(group, true, false).containsKey(2));
        assertNotSame(water, JEIUtil.getDisplayedOutputFluidStacks(group, false, true).get(3));
        assertSame(water, JEIUtil.getDisplayedOutputFluidStacks(group, false, false).get(3));
        IGuiFluidStackGroup empty = mock(IGuiFluidStackGroup.class);
        when(empty.getGuiIngredients()).thenReturn(Collections.emptyMap());
        assertTrue(JEIUtil.getDisplayedInputFluidStacks(empty, true, false).isEmpty());
        assertTrue(JEIUtil.getDisplayedOutputFluidStacks(empty, true, false).isEmpty());
    }
}
