package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class ElectricItemContractTest {

    private static Capability<IElectricItem> previousCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        Bootstrap.register();
        previousCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = mock(Capability.class);
    }

    @AfterAll
    static void restore() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = previousCap;
    }

    @Test
    void negativeChargeAndMaxChargeNbtAreClampedToNonNegativeBounds() {
        ItemStack stack = new ItemStack(new Item(), 1);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("Charge", Long.MIN_VALUE);
        tag.setLong("MaxCharge", -500L);
        stack.setTagCompound(tag);

        ElectricItem item = new ElectricItem(stack, 1000L, GTValues.LV, true, true);
        assertEquals(0L, item.getMaxCharge());
        assertEquals(0L, item.getCharge());
        assertEquals(0L, item.charge(100L, GTValues.LV, false, false));
        assertEquals(0L, item.discharge(100L, GTValues.LV, false, true, false));

        tag.removeTag("MaxCharge");
        assertEquals(1000L, item.getMaxCharge());
        assertEquals(0L, item.getCharge());
        assertEquals(32L, item.charge(100L, GTValues.LV, false, false));
        assertEquals(32L, item.getCharge());
    }

    @Test
    void infiniteChargeToggleNotifiesActualChargeOnDisable() {
        ItemStack stack = new ItemStack(new Item(), 1);
        ElectricItem item = new ElectricItem(stack, 500L, GTValues.LV, true, true);
        List<Long> seen = new ArrayList<>();
        item.addChargeListener((s, c) -> seen.add(c));

        item.setCharge(120L);
        item.setInfiniteCharge(true);
        assertEquals(500L, item.getCharge());
        item.setInfiniteCharge(false);
        assertEquals(120L, item.getCharge());
        assertEquals(120L, seen.get(0));
        assertEquals(500L, seen.get(1));
        assertEquals(120L, seen.get(2));
    }

    @Test
    void rejectsStackedItemsLowerTierAndRespectsFlagsAndSimulate() {
        ItemStack stacked = new ItemStack(new Item(), 2);
        ElectricItem stackedItem = new ElectricItem(stacked, 100L, GTValues.MV, true, true);
        assertEquals(0L, stackedItem.charge(50L, GTValues.MV, true, false));
        assertEquals(0L, stackedItem.discharge(50L, GTValues.MV, true, false, false));

        ItemStack single = new ItemStack(new Item(), 1);
        ElectricItem restricted = new ElectricItem(single, 100L, GTValues.MV, false, false);
        assertFalse(restricted.chargeable());
        assertFalse(restricted.canProvideChargeExternally());
        assertEquals(0L, restricted.charge(50L, GTValues.MV, true, false));
        assertEquals(0L, restricted.charge(Long.MAX_VALUE, GTValues.LV, true, false));
        assertEquals(100L, restricted.charge(Long.MAX_VALUE, GTValues.MV, true, false));
        assertEquals(0L, restricted.discharge(50L, GTValues.MV, true, true, false));
        assertEquals(50L, restricted.discharge(50L, GTValues.MV, true, false, true));
        assertEquals(100L, restricted.getCharge());
        assertEquals(50L, restricted.discharge(50L, GTValues.MV, true, false, false));
        assertEquals(50L, restricted.getCharge());
    }

    @Test
    void maxChargeOverrideAndCapabilityLookupBehaveAsContracted() {
        ItemStack stack = new ItemStack(new Item(), 1);
        ElectricItem item = new ElectricItem(stack, 100L, GTValues.LV, true, true);
        item.setMaxChargeOverride(200L);
        assertEquals(200L, item.getMaxCharge());
        assertEquals(GTValues.V[GTValues.LV], item.getTransferLimit());
        assertEquals(GTValues.LV, item.getTier());
        assertTrue(item.hasCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null));
        assertSame(item, item.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null));
        assertFalse(item.hasCapability(mock(Capability.class), null));
        assertNull(item.getCapability(mock(Capability.class), null));
        assertEquals(0L, item.charge(0L, GTValues.LV, true, false));
        assertEquals(0L, item.discharge(0L, GTValues.LV, true, false, false));
    }
}
