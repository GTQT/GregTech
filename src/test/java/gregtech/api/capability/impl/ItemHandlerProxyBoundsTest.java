package gregtech.api.capability.impl;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ItemHandlerProxyBoundsTest {

    @Test
    void rejectsNegativeSlotIndicesAcrossAllOperations() {
        ItemStackHandler insert = new ItemStackHandler(1);
        ItemStackHandler extract = new ItemStackHandler(1);
        ItemHandlerProxy proxy = new ItemHandlerProxy(insert, extract);
        ItemStack probe = new ItemStack(Items.STICK, 4);

        assertTrue(proxy.getStackInSlot(-1).isEmpty());
        assertSame(probe, proxy.insertItem(-1, probe, false));
        assertTrue(proxy.extractItem(-1, 4, false).isEmpty());
        assertEquals(0, proxy.getSlotLimit(-1));
        assertFalse(proxy.isItemValid(-1, probe));
    }

    @Test
    void handlesDynamicExtractHandlerShrinkWithoutIndexOutOfBounds() {
        AtomicInteger dynamicSlots = new AtomicInteger(2);
        IItemHandler dynamicExtract = mock(IItemHandler.class);
        when(dynamicExtract.getSlots()).thenAnswer(call -> dynamicSlots.get());
        when(dynamicExtract.getStackInSlot(0)).thenReturn(new ItemStack(Items.COAL, 3));
        when(dynamicExtract.getSlotLimit(0)).thenReturn(64);

        ItemHandlerProxy proxy = new ItemHandlerProxy(new ItemStackHandler(0), dynamicExtract);
        assertEquals(3, proxy.getStackInSlot(0).getCount());
        assertEquals(64, proxy.getSlotLimit(0));

        dynamicSlots.set(0);
        ItemStack probe = new ItemStack(Items.COAL, 1);
        assertTrue(proxy.getStackInSlot(0).isEmpty());
        assertTrue(proxy.extractItem(0, 1, false).isEmpty());
        assertSame(probe, proxy.insertItem(0, probe, false));
        assertEquals(0, proxy.getSlotLimit(0));
    }

    @Test
    void gettersReturnDelegatesAndInsertSlotLimitDelegatesProperly() {
        ItemStackHandler insert = new ItemStackHandler(1);
        ItemStackHandler extract = new ItemStackHandler(1);
        ItemHandlerProxy proxy = new ItemHandlerProxy(insert, extract);

        assertSame(insert, proxy.getInsertHandler());
        assertSame(extract, proxy.getExtractHandler());
        assertEquals(64, proxy.getSlotLimit(0));
        assertEquals(64, proxy.getSlotLimit(1));
    }

    @Test
    void returnExtractedItemValidatesBoundsDepthEmptyAndSubclassFlag() {
        ItemStackHandler insert = new ItemStackHandler(1);
        ItemStackHandler extract = new ItemStackHandler(1);
        ItemHandlerProxy proxy = new ItemHandlerProxy(insert, extract);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 3);

        assertTrue(proxy.returnExtractedItem(1, ItemStack.EMPTY).isEmpty());
        assertSame(iron, proxy.returnExtractedItem(-1, iron));
        assertSame(iron, proxy.returnExtractedItem(0, iron));
        assertSame(iron, proxy.returnExtractedItem(2, iron));
        assertSame(iron, proxy.returnExtractedItem(1, iron, 8));
        assertTrue(proxy.returnExtractedItem(1, iron).isEmpty());
        assertEquals(3, extract.getStackInSlot(0).getCount());

        ItemHandlerProxy subclass = new ItemHandlerProxy(insert, extract) {};
        assertSame(iron, subclass.returnExtractedItem(1, iron));
        assertSame(iron, new ItemHandlerProxy(null, extract).returnExtractedItem(1, iron));
    }
}
