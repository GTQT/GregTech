package gregtech.api.util;

import gregtech.api.unification.stack.ItemAndMetadata;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GTHashMapsAndStrategiesTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void gtHashMapsAggregateIsolateKeysAndSaturate() {
        ItemStackHandler inv = new ItemStackHandler(3);
        ItemStack a = new ItemStack(Items.IRON_INGOT, Integer.MAX_VALUE - 2);
        ItemStack b = new ItemStack(Items.IRON_INGOT, 10);
        inv.setStackInSlot(0, a);
        inv.setStackInSlot(1, b);
        Object2IntMap<ItemStack> fromInv = GTHashMaps.fromItemHandler(inv);
        assertTrue(fromInv instanceof Object2IntOpenCustomHashMap);
        assertTrue(GTHashMaps.fromItemHandler(inv, true) instanceof Object2IntLinkedOpenCustomHashMap);
        assertTrue(GTHashMaps.createItemStackMap(false) instanceof Object2IntOpenCustomHashMap);
        assertTrue(GTHashMaps.createFluidStackMap(false) instanceof Object2IntOpenCustomHashMap);
        assertEquals(1, fromInv.size());
        assertEquals(Integer.MAX_VALUE, fromInv.getInt(new ItemStack(Items.IRON_INGOT)));
        Object2IntMap<ItemStack> fromCol = GTHashMaps.fromItemStackCollection(Arrays.asList(ItemStack.EMPTY, a, b));
        assertEquals(Integer.MAX_VALUE, fromCol.getInt(new ItemStack(Items.IRON_INGOT)));
        FluidTank t1 = new FluidTank(new FluidStack(FluidRegistry.WATER, 200), 1000);
        FluidTank t2 = new FluidTank(new FluidStack(FluidRegistry.WATER, 300), 1000);
        gregtech.api.capability.impl.FluidTankList list = new gregtech.api.capability.impl.FluidTankList(true, t1, t2);
        assertEquals(500, GTHashMaps.fromFluidHandler(list).getInt(new FluidStack(FluidRegistry.WATER, 1)));
        Object2IntMap<FluidStack> fromFluids = GTHashMaps.fromFluidCollection(Arrays.asList(
                null, new FluidStack(FluidRegistry.WATER, 0),
                new FluidStack(FluidRegistry.WATER, Integer.MAX_VALUE - 1),
                new FluidStack(FluidRegistry.WATER, 10)));
        assertEquals(Integer.MAX_VALUE, fromFluids.getInt(new FluidStack(FluidRegistry.WATER, 1)));
    }

    @Test
    void itemMetaAndItemStackUtilityRespectContracts() {
        ItemStack dye = new ItemStack(Items.DYE, 3, 4);
        ItemMeta meta = new ItemMeta(dye);
        assertEquals(Items.DYE, meta.getItem());
        assertEquals(4, meta.getMeta());
        assertEquals(meta, meta);
        assertNotEquals(meta, null);
        assertEquals(meta, new ItemMeta(new ItemStack(Items.DYE, 1, 4)));
        assertNotEquals(meta, new ItemMeta(new ItemStack(Items.IRON_INGOT, 1, 4)));
        assertNotEquals(meta, new ItemMeta(new ItemStack(Items.DYE, 1, 5)));
        assertEquals(meta.hashCode(), new ItemMeta(new ItemStack(Items.DYE, 1, 4)).hashCode());
        assertNotEquals(meta, "x");
        assertTrue(meta.compareWith(new ItemStack(Items.DYE, 9, 4)));
        assertFalse(meta.compareWith(new ItemStack(Items.IRON_INGOT, 9, 4)));
        assertFalse(meta.compareWith(new ItemStack(Items.DYE, 9, 5)));
        assertTrue(ItemMeta.compare(dye, meta.toStack(7)));
        assertFalse(ItemMeta.compare(dye, new ItemStack(Items.IRON_INGOT, 1, 4)));
        assertFalse(ItemMeta.compare(dye, new ItemStack(Items.DYE, 1, 5)));
        assertEquals(1, meta.toStack().getCount());
        assertSame(ItemStack.EMPTY, ItemStackUtility.setStack(null, 5));
        assertSame(ItemStack.EMPTY, ItemStackUtility.setStack(ItemStack.EMPTY, 5));
        assertTrue(ItemStack.EMPTY.isEmpty());
        assertEquals(9, ItemStackUtility.setStack(dye, 9).getCount());
    }

    @Test
    void customModPriorityComparatorOrdersKnownAndUnknownMods() {
        net.minecraft.item.Item a = new net.minecraft.item.Item().setRegistryName("aaa", "x");
        net.minecraft.item.Item b = new net.minecraft.item.Item().setRegistryName("bbb", "y");
        net.minecraft.item.Item c = new net.minecraft.item.Item().setRegistryName("ccc", "z");
        CustomModPriorityComparator cmp = new CustomModPriorityComparator(Arrays.asList("bbb", "aaa"));
        ItemAndMetadata ia = new ItemAndMetadata(a, 0);
        ItemAndMetadata ib = new ItemAndMetadata(b, 0);
        ItemAndMetadata ic = new ItemAndMetadata(c, 0);
        assertTrue(cmp.compare(ib, ia) > 0);
        assertTrue(cmp.compare(ia, ib) < 0);
        assertEquals(-1, cmp.compare(ic, ia));
        assertEquals(1, cmp.compare(ia, ic));
        CustomModPriorityComparator none = new CustomModPriorityComparator(Collections.emptyList());
        assertTrue(none.compare(ia, ic) < 0);
    }

    @Property
    void fluidTankPropertiesHashStrategyIsSymmetric(@ForAll @IntRange(min = 1, max = 1000) int c1,
                                                    @ForAll @IntRange(min = 1, max = 1000) int c2,
                                                    @ForAll boolean fill, @ForAll boolean drain) {
        IFluidTankProperties p1 = mock(IFluidTankProperties.class);
        IFluidTankProperties p2 = mock(IFluidTankProperties.class);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 100, new NBTTagCompound());
        when(p1.getContents()).thenReturn(water);
        when(p1.getCapacity()).thenReturn(c1);
        when(p1.canFill()).thenReturn(fill);
        when(p1.canDrain()).thenReturn(drain);
        when(p2.getContents()).thenReturn(water.copy());
        when(p2.getCapacity()).thenReturn(c2);
        when(p2.canFill()).thenReturn(fill);
        when(p2.canDrain()).thenReturn(drain);
        IFluidTankPropertiesHashStrategy strategy = IFluidTankPropertiesHashStrategy.create();
        assertEquals(strategy.equals(p1, p2), strategy.equals(p2, p1));
        assertTrue(strategy.equals(null, null));
        assertFalse(strategy.equals(p1, null));
        assertFalse(strategy.equals(null, p1));
        if (strategy.equals(p1, p2)) assertEquals(strategy.hashCode(p1), strategy.hashCode(p2));
        int exp = 17;
        exp = 31 * exp + FluidStackHashStrategy.comparingAll().hashCode(water);
        exp = 31 * exp + c1;
        exp = 31 * exp + (fill ? 1 : 0);
        exp = 31 * exp + (drain ? 1 : 0);
        assertEquals(exp, strategy.hashCode(p1));
    }

    @Test
    void fluidStackHashStrategyHandlesNullFluidAmountAndTag() {
        FluidStack water = new FluidStack(FluidRegistry.WATER, 100, new NBTTagCompound());
        FluidStack lava = new FluidStack(FluidRegistry.LAVA, 100, new NBTTagCompound());
        FluidStackHashStrategy allFluid = FluidStackHashStrategy.comparingAll();
        assertEquals(0, allFluid.hashCode(null));
        assertTrue(allFluid.equals(water, water));
        assertFalse(allFluid.equals(water, lava));
        assertFalse(allFluid.equals(water, null));
        assertFalse(allFluid.equals(null, water));
        assertEquals(allFluid.hashCode(water), allFluid.hashCode(water.copy()));
        assertTrue(FluidStackHashStrategy.builder().compareAmount(true).build().equals(
                water, new FluidStack(FluidRegistry.WATER, 100, lava.tag.copy())));
        assertFalse(FluidStackHashStrategy.builder().compareAmount(true).build().equals(
                water, new FluidStack(FluidRegistry.WATER, 99, water.tag.copy())));
        assertFalse(FluidStackHashStrategy.builder().compareNBT(true).build().equals(
                water, new FluidStack(FluidRegistry.WATER, 100)));
    }
}
