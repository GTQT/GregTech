package gregtech.common.mui;

import gregtech.api.capability.impl.FilteredItemHandler;
import gregtech.api.items.itemhandlers.GTItemStackHandler;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class MachineSlotPanelTest {

    @Test
    void chargerKeepsAllFourOneItemSlotsAccessible() {
        ItemStackHandler batteries = new ItemStackHandler(4) {
            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }
        };
        for (int i = 0; i < batteries.getSlots(); i++) {
            ModularSlot slot = MachineSlotPanel.CHARGER.slot(batteries, i, () -> {});
            assertSame(batteries, slot.getItemHandler());
            assertEquals(i, slot.getSlotIndex());
            assertEquals(1, slot.getSlotStackLimit());
            assertTrue(slot.isCanPut());
            assertTrue(slot.isCanTake());
        }
    }

    @Test
    void dataHatchNotifiesTheCorrectSlotOnServerCountChanges() {
        AtomicInteger changed = new AtomicInteger(-1);
        GTItemStackHandler storage = new GTItemStackHandler(null, 25) {
            @Override
            public void onContentsChanged(int index) {
                changed.set(index);
            }
        };
        ModularSlot slot = MachineSlotPanel.DATA_ACCESS.slot(storage, 24, () -> fail("bypassed handler"));
        assertTrue(slot.isCanPut());
        assertTrue(slot.isCanTake());
        slot.onSlotChangedReal(ItemStack.EMPTY, true, false, true);
        slot.onSlotChangedReal(ItemStack.EMPTY, true, true, false);
        assertEquals(-1, changed.get());
        slot.onSlotChangedReal(ItemStack.EMPTY, true, false, false);
        assertEquals(24, changed.get());
    }

    @Test
    void removingTheLastDataStickNotifiesItsSlot() {
        List<Integer> changed = new ArrayList<>();
        GTItemStackHandler storage = new GTItemStackHandler(null, 9) {
            @Override
            public void onContentsChanged(int index) {
                changed.add(index);
            }
        };
        ModularSlot slot = MachineSlotPanel.DATA_ACCESS.slot(storage, 7, () -> fail("bypassed handler"));
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, true);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, true, false);
        assertTrue(changed.isEmpty());
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
        assertEquals(1, changed.size());
        assertEquals(7, changed.get(0).intValue());
    }

    @Test
    void removingTheLastBatteryMarksTheChargerDirtyOnlyOnTheServer() {
        ItemStackHandler batteries = new ItemStackHandler(4);
        AtomicInteger dirty = new AtomicInteger();
        ModularSlot slot = MachineSlotPanel.CHARGER.slot(batteries, 3, dirty::incrementAndGet);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, true);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, true, false);
        assertEquals(0, dirty.get());
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
        assertEquals(1, dirty.get());
    }

    @Test
    void coolantInputNotifiesSlotZeroOnPickupAndCountChanges() {
        AtomicInteger notifications = new AtomicInteger();
        FilteredItemHandler containers = new FilteredItemHandler(null) {
            @Override
            public void onContentsChanged(int index) {
                assertEquals(0, index);
                notifications.incrementAndGet();
            }
        };
        ModularSlot slot = CoolantHatchPanel.containerInput(containers, () -> fail("bypassed handler"));
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, true);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, true, false);
        assertEquals(0, notifications.get());
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
        assertEquals(1, notifications.get());
        slot.onSlotChangedReal(ItemStack.EMPTY, true, false, false);
        assertEquals(2, notifications.get());
    }

    @Test
    void eightSlotChargerOnlyBindsRealInventoryIndices() {
        ItemStackHandler batteries = new ItemStackHandler(8);
        List<ModularSlot> slots = new ArrayList<>();
        MachineSlotPanel.CHARGER.forEachSlot(batteries, () -> fail("unexpected change"), slots::add);

        assertEquals(8, slots.size());
        for (int i = 0; i < slots.size(); i++) {
            assertSame(batteries, slots.get(i).getItemHandler());
            assertEquals(i, slots.get(i).getSlotIndex());
        }
    }

    @Test
    void spentRodsCanOnlyBeTakenAndServerExtractionMarksTheBusDirty() {
        ItemStackHandler output = new ItemStackHandler(1);
        AtomicInteger dirty = new AtomicInteger();
        ModularSlot slot = MachineSlotPanel.FUEL_ROD_OUTPUT.slot(output, 0, dirty::incrementAndGet);
        assertSame(output, slot.getItemHandler());
        assertFalse(slot.isCanPut());
        assertFalse(slot.canDragIntoSlot());
        assertTrue(slot.isCanTake());
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, true);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, true, false);
        assertEquals(0, dirty.get());
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
        assertEquals(1, dirty.get());
    }
}
