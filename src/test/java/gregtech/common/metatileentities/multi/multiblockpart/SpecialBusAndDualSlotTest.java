package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.impl.LargeSlotItemStackHandler;
import gregtech.api.capability.impl.NotifiableItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessMteTestExtension.class)
class SpecialBusAndDualSlotTest {

    private static final ResourceLocation ID = new ResourceLocation("gregtech", "test_special_slot");

    private static final class CountingHolder extends MetaTileEntityHolder {

        private int dirtyCount;

        CountingHolder(MetaTileEntity machine) {
            setRawMetaTileEntity(machine);
        }

        @Override
        public void markAsDirty() {
            dirtyCount++;
        }
    }

    private static void checkPickup(MetaTileEntity machine, ModularSlot slot, boolean input, boolean huge) {
        CountingHolder holder = new CountingHolder(machine);
        assertEquals("item_inv", slot.getSlotGroupName());
        assertEquals(input, slot.isCanPut());
        assertEquals(input, slot.canDragIntoSlot());
        assertTrue(slot.isCanTake());
        int first = huge ? 64 : 2;
        slot.putStack(new ItemStack(Items.COAL, first + 1));
        ItemStack live = slot.getStack();
        holder.dirtyCount = 0;
        assertEquals(first, live.splitStack(first).getCount());
        assertEquals(1, slot.getStack().getCount());
        slot.onSlotChangedReal(live, true, true, false);
        slot.onSlotChangedReal(live, true, false, true);
        assertEquals(0, holder.dirtyCount);
        slot.onSlotChangedReal(live, true, false, false);
        assertEquals(1, holder.dirtyCount);
        assertEquals(1, live.splitStack(1).getCount());
        assertTrue(slot.getStack().isEmpty());
        slot.putStack(ItemStack.EMPTY);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, true, false);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, true);
        assertEquals(1, holder.dirtyCount);
        slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
        assertEquals(2, holder.dirtyCount);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void hugeBusRetainsOversizedSlotsAndTracksTheFinalPickup(boolean export) {
        for (int size : new int[] { 1, 4, 9, 16 }) {
            MetaTileEntityHugeItemBus bus = new MetaTileEntityHugeItemBus(ID, 1, export, size);
            ModularSlot slot = bus.itemSlot(size - 1);
            assertTrue(slot.getItemHandler() instanceof LargeSlotItemStackHandler);
            assertEquals(size, slot.getItemHandler().getSlots());
            assertEquals(size - 1, slot.getSlotIndex());
            assertEquals(256, slot.getSlotStackLimit());
            assertEquals(256, slot.getItemStackLimit(new ItemStack(Items.COAL)));
            checkPickup(bus, slot, !export, true);
        }
    }

    @Test
    void moldBusAndComplexHatchKeepGhostSlotsOutsideThePhysicalInventory() {
        MetaTileEntityMoldItemBus bus = new MetaTileEntityMoldItemBus(ID, 1);
        ModularSlot mold = bus.itemSlot(3);
        assertEquals(4, mold.getItemHandler().getSlots());
        assertEquals(5, bus.getImportItems().getSlots());
        checkPickup(bus, mold, true, false);
        MetaTileEntityComplexDualHatch hatch = new MetaTileEntityComplexDualHatch(ID, 1);
        ModularSlot shared = hatch.itemSlot(3);
        assertSame(hatch.getExportItems(), shared.getItemHandler());
        assertEquals(4, shared.getItemHandler().getSlots());
        assertEquals(5, hatch.getImportItems().getSlots());
        checkPickup(hatch, shared, true, false);
    }

    private static Stream<Arguments> dualSlots() {
        return Stream.of(false, true).flatMap(export -> {
            MetaTileEntityDualHatch normal = new MetaTileEntityDualHatch(ID, 1, export);
            MetaTileEntityHugeDualHatch huge = new MetaTileEntityHugeDualHatch(ID, 1, export, 4);
            return Stream.of(Arguments.of(normal, normal.itemSlot(3), export, false),
                    Arguments.of(huge, huge.itemSlot(3), export, true));
        });
    }

    @ParameterizedTest
    @MethodSource("dualSlots")
    void dualSlotsKeepTheirUiHandlerAndNotifyRealStorage(MetaTileEntity hatch, ModularSlot slot,
                                                        boolean export, boolean huge) {
        assertSame(export ? hatch.getExportItems() : hatch.getImportItems(), slot.getItemHandler());
        assertEquals(!export, slot.getItemHandler() instanceof DualHandler);
        assertEquals(3, slot.getSlotIndex());
        assertEquals(export ? 4 : 5, slot.getItemHandler().getSlots());
        if (huge) {
            assertEquals(256, slot.getSlotStackLimit());
            assertEquals(256, slot.getItemStackLimit(new ItemStack(Items.COAL)));
        }
        checkPickup(hatch, slot, !export, huge);
        if (!export) assertTrue(hatch.getImportItems().getStackInSlot(4).isEmpty());
    }

    @ParameterizedTest
    @MethodSource("dualSlots")
    void fullPickupReachesTheRecipeHandlerAndBackingInventory(MetaTileEntity hatch, ModularSlot slot,
                                                             boolean export, boolean huge) {
        CountingHolder holder = new CountingHolder(hatch);
        DualHandler dual = (DualHandler) hatch.getImportItems();
        slot.putStack(new ItemStack(Items.COAL, 1));
        assertSame(slot.getStack(), dual.getStackInSlot(3));
        holder.dirtyCount = 0;
        dual.addNotifiableMetaTileEntity(hatch);
        try {
            slot.getStack().splitStack(1);
            slot.putStack(ItemStack.EMPTY);
            slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
            assertEquals(1, holder.dirtyCount);
            assertTrue((export ? hatch.getNotifiedItemOutputList() : hatch.getNotifiedItemInputList()).contains(dual));
            assertTrue(dual.getBackingNotifiers().stream().anyMatch(handler ->
                    handler instanceof NotifiableItemStackHandler &&
                            (handler instanceof LargeSlotItemStackHandler) == huge &&
                            (hatch.getNotifiedItemInputList().contains(handler) ||
                                    hatch.getNotifiedItemOutputList().contains(handler))));
        } finally {
            dual.removeNotifiableMetaTileEntity(hatch);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void nonEmptyReplacementNeedsAnExtraNotificationOnlyForOutput(boolean export) {
        MetaTileEntityDualHatch hatch = new MetaTileEntityDualHatch(ID, 1, export);
        CountingHolder holder = new CountingHolder(hatch);
        ModularSlot slot = hatch.itemSlot(0);
        slot.putStack(new ItemStack(Items.COAL, 3));
        assertEquals(1, holder.dirtyCount);
        holder.dirtyCount = 0;
        slot.onSlotChangedReal(slot.getStack(), false, true, false);
        slot.onSlotChangedReal(slot.getStack(), false, false, true);
        assertEquals(0, holder.dirtyCount);
        slot.onSlotChangedReal(slot.getStack(), false, false, false);
        assertEquals(export ? 1 : 0, holder.dirtyCount);
    }
}
