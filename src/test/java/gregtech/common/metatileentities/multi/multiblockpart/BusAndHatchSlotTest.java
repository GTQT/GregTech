package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.impl.NotifiableItemStackHandler;
import gregtech.common.metatileentities.steam.multiblockpart.MetaTileEntitySteamItemBus;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@ExtendWith(HeadlessMteTestExtension.class)
class BusAndHatchSlotTest {

    private static void checkPickup(ModularSlot slot, ItemStack contents, AtomicInteger dirty) {
        IItemHandlerModifiable inventory = (IItemHandlerModifiable) slot.getItemHandler();
        inventory.setStackInSlot(slot.getSlotIndex(), contents);
        dirty.set(0);

        ItemStack live = slot.getStack();
        assertEquals(1, live.splitStack(1).getCount());
        assertEquals(3, live.getCount());
        slot.onSlotChangedReal(live, true, true, false);
        slot.onSlotChangedReal(live, true, false, true);
        assertEquals(0, dirty.get());
        slot.onSlotChangedReal(live, true, false, false);
        assertEquals(1, dirty.get());

        assertEquals(3, live.splitStack(3).getCount());
        assertTrue(slot.getStack().isEmpty());
        slot.putStack(ItemStack.EMPTY);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, true, false);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, true);
        assertEquals(1, dirty.get());
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
        assertEquals(2, dirty.get());
    }

    @Test
    void busPickupMarksBothDirectionsDirtyWithoutBindingGhostOrPaddingSlots() {
        ResourceLocation id = new ResourceLocation("gregtech", "test_bus");
        for (boolean export : new boolean[] { false, true }) {
            AtomicInteger dirty = new AtomicInteger();
            MetaTileEntityItemBus bus = new MetaTileEntityItemBus(id, 2, export) {
                @Override
                public int getInventorySize() {
                    return 8;
                }

                @Override
                public void markDirty() {
                    dirty.incrementAndGet();
                }
            };
            List<ModularSlot> slots = new ArrayList<>();
            bus.forEachBusSlot(slots::add);
            assertEquals(8, slots.size());
            for (int i = 0; i < slots.size(); i++) {
                ModularSlot slot = slots.get(i);
                assertEquals(i, slot.getSlotIndex());
                assertEquals("item_inv", slot.getSlotGroupName());
                assertTrue(slot.getItemHandler() instanceof NotifiableItemStackHandler);
                assertEquals(!export, slot.isCanPut());
                assertTrue(slot.isCanTake());
            }
            checkPickup(slots.get(7), new ItemStack(Items.COAL, 4), dirty);
        }
    }

    @Test
    void steamBusTracksPartialAndEmptyHandPickupAcrossBothRows() {
        ResourceLocation id = new ResourceLocation("gregtech", "test_steam_bus");
        for (boolean export : new boolean[] { false, true }) {
            AtomicInteger dirty = new AtomicInteger();
            MetaTileEntityItemBus bus = new MetaTileEntitySteamItemBus(id, export) {
                @Override
                public void markDirty() {
                    dirty.incrementAndGet();
                }
            };
            List<ModularSlot> slots = new ArrayList<>();
            bus.forEachBusSlot(slots::add);
            assertEquals(4, slots.size());
            for (int i = 0; i < slots.size(); i++) {
                ModularSlot slot = slots.get(i);
                assertEquals(i, slot.getSlotIndex());
                assertEquals("item_inv", slot.getSlotGroupName());
                assertTrue(slot.getItemHandler() instanceof NotifiableItemStackHandler);
                assertEquals(!export, slot.isCanPut());
                assertTrue(slot.isCanTake());
                if (export) assertFalse(slot.canDragIntoSlot());
                checkPickup(slot, new ItemStack(Items.COAL, 4), dirty);
            }
        }
    }

    @Test
    void bothHatchLayoutsTrackContainerPickupIndependentlyOfFluidDirection() {
        for (boolean export : new boolean[] { false, true }) {
            AtomicInteger dirty = new AtomicInteger();
            MetaTileEntityFluidHatch hatch = new MetaTileEntityFluidHatch(
                    new ResourceLocation("gregtech", "test_fluid_hatch"), 1, export) {
                @Override
                public void markDirty() {
                    dirty.incrementAndGet();
                }
            };
            ModularSlot input = hatch.containerSlot(true);
            assertSame(hatch.getImportItems(), input.getItemHandler());
            assertNotNull(input.getSlotGroup());
            assertTrue(input.isCanPut());
            assertTrue(input.isCanTake());
            checkPickup(input, new ItemStack(Items.BUCKET, 4), dirty);

            ModularSlot output = hatch.containerSlot(false);
            assertSame(hatch.getExportItems(), output.getItemHandler());
            assertFalse(output.isCanPut());
            assertFalse(output.canDragIntoSlot());
            assertTrue(output.isCanTake());
            checkPickup(output, new ItemStack(Items.BUCKET, 4), dirty);
        }
    }

    @Test
    void handlerReceivesTheChangedIndexWithoutAnExtraDirtyCallback() {
        List<Integer> notifications = new ArrayList<>();
        NotifiableItemStackHandler handler = new NotifiableItemStackHandler(null, 4, null, false) {
            @Override
            public void onContentsChanged(int index) {
                notifications.add(index);
            }
        };
        ModularSlot slot = MetaTileEntityItemBus.trackedSlot(handler, 3, true, () -> fail("bypassed handler"));
        handler.setStackInSlot(3, new ItemStack(Items.COAL, 4));
        slot.onSlotChangedReal(slot.getStack(), false, false, false);
        assertEquals(1, notifications.size());
        slot.getStack().shrink(2);
        slot.onSlotChangedReal(slot.getStack(), true, false, false);
        slot.getStack().splitStack(2);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
        assertEquals(3, notifications.size());
        for (int index : notifications) assertEquals(3, index);
    }

    @Test
    void plainInventoryFallsBackToDirtyOnlyForServerChanges() {
        AtomicInteger dirty = new AtomicInteger();
        ItemStackHandler handler = new ItemStackHandler(1);
        ModularSlot input = MetaTileEntityItemBus.trackedSlot(handler, 0, true, dirty::incrementAndGet);
        input.onSlotChangedReal(new ItemStack(Items.COAL), false, false, false);
        assertEquals(0, dirty.get());
        checkPickup(input, new ItemStack(Items.COAL, 4), dirty);
        ModularSlot output = MetaTileEntityItemBus.trackedSlot(handler, 0, false, dirty::incrementAndGet);
        output.onSlotChangedReal(new ItemStack(Items.COAL), false, false, false);
        assertEquals(3, dirty.get());
    }
}
