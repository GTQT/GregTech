package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.unification.material.properties.FissionFuelProperty;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.DoubleSyncValue;
import com.cleanroommc.modularui.value.sync.GenericSyncValue;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.sizer.Area;
import com.cleanroommc.modularui.widget.sizer.AreaResizer;
import com.cleanroommc.modularui.widget.sizer.ResizeNode;
import com.cleanroommc.modularui.widget.sizer.StandardResizer;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.api.capability.GregtechDataCodes.FISSION_LOCK_UPDATE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class FuelRodImportBusUiTest {

    private int dirtyMarks;
    private final MetaTileEntityFuelRodImportBus bus =
            new MetaTileEntityFuelRodImportBus(new ResourceLocation("gregtech", "fuel_rod_input")) {
                @Override
                public void markDirty() {
                    dirtyMarks++;
                }
            };
    private final PanelSyncManager sync = new PanelSyncManager(new ModularSyncManager(false), true);
    private ModularPanel panel;
    private ModularSlot input, display;

    @BeforeEach
    void buildPanel() {
        panel = bus.buildUI(null, sync, new UISettings());
        ItemSlot[] slots = panel.getChildren().stream().filter(ItemSlot.class::isInstance)
                .map(ItemSlot.class::cast).toArray(ItemSlot[]::new);
        assertEquals(2, slots.length);
        input = slots[0].getSlot();
        display = slots[1].getSlot();
    }

    @Test
    void panelBindsOnlyTheFuelSlotForTransfers() {
        assertTrue(bus.usesMui2());
        assertSame(bus.getInputStackHandler(), input.getItemHandler());
        assertEquals(0, input.getSlotIndex());
        assertEquals("item_inv", input.getSlotGroupName());
        assertTrue(input.isCanPut());
        assertTrue(input.isCanTake());
        assertTrue(input.canDragIntoSlot());
        assertFalse(display.isCanPut());
        assertFalse(display.isCanTake());
        assertFalse(display.canDragIntoSlot());
        assertNull(display.getSlotGroupName());
        assertTrue(sync.findSyncHandler("depletion") instanceof DoubleSyncValue);
        assertTrue(sync.findSyncHandler("depleted_rod") instanceof GenericSyncValue<?>);
    }

    @Test
    void lockUpdatesBlockPickupAndKeepTheOneRodSampleAfterConsumption() {
        input.putStack(new ItemStack(Items.COAL, 4));
        bus.setLock(true);
        assertTrue(bus.isLocked());
        assertFalse(input.canTakeStack(null));
        assertFalse(input.isItemValid(new ItemStack(Items.STICK)));
        bus.getInputStackHandler().extractItem(0, 4, false);
        assertTrue(input.getStack().isEmpty());
        assertSame(Items.COAL, display.getStack().getItem());
        assertEquals(1, display.getStack().getCount());
        bus.setLock(false);
        assertFalse(bus.isLocked());
        assertTrue(display.getStack().isEmpty());
    }

    @Test
    void positiveDepletionFreezesEitherLockStateUntilTheVoidActionClearsFuel() {
        ButtonWidget<?> button = (ButtonWidget<?>) panel.getChildren().stream()
                .filter(w -> "void_partial_fuel".equals(w.getName())).findFirst().orElseThrow(AssertionError::new);
        for (boolean locked : new boolean[] { false, true }) {
            input.putStack(new ItemStack(Items.COAL));
            bus.setLock(locked);
            bus.setPartialFuel(FissionFuelProperty.builder().duration(10).build());
            bus.markUndepleted();
            assertTrue(bus.getDepletionPoint() > 0);
            bus.setLock(!locked);
            assertEquals(locked, bus.isLocked());
            button.playClickSound(false).onMousePressed(0);
            assertFalse(bus.isLocked());
            assertNull(bus.getPartialFuel());
            assertEquals(0.0, bus.getDepletionPoint());
            assertEquals(1, input.getStack().getCount());
        }
    }

    @Test
    void clientLockPacketUpdatesPickupPermissionOnTheOpenPanel() {
        input.putStack(new ItemStack(Items.COAL));
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try {
            for (boolean locked : new boolean[] { true, false }) {
                packet.writeBoolean(locked);
                bus.receiveCustomData(FISSION_LOCK_UPDATE, packet);
                assertEquals(locked, bus.isLocked());
                assertEquals(!locked, input.canTakeStack(null));
                assertEquals(0, packet.readableBytes());
            }
        } finally {
            packet.release();
        }
    }

    @Test
    void partialAndEmptyHandPickupsNotifyOnlyForServerMutations() {
        input.putStack(new ItemStack(Items.COAL, 4));
        dirtyMarks = 0;
        ItemStack live = input.getStack();
        input.onSlotChangedReal(live, false, false, false);
        live.splitStack(1);
        input.onSlotChangedReal(live, true, true, false);
        input.onSlotChangedReal(live, true, false, true);
        assertEquals(0, dirtyMarks);
        input.onSlotChangedReal(live, true, false, false);
        assertEquals(1, dirtyMarks);
        live.splitStack(3);
        input.putStack(ItemStack.EMPTY);
        input.onSlotChangedReal(ItemStack.EMPTY, false, true, false);
        input.onSlotChangedReal(ItemStack.EMPTY, false, false, true);
        assertEquals(1, dirtyMarks);
        input.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
        assertEquals(2, dirtyMarks);
    }

    @Test
    void playerInventoryLeavesClearanceForSortButtons() {
        AreaResizer screen = new AreaResizer(new Area(0, 0, 320, 240));
        resize(panel, screen, screen);
        Area inventory = null;
        int bottom = 0;
        for (IWidget widget : panel.getChildren()) {
            if (widget instanceof SlotGroupWidget) inventory = widget.getArea();
            else bottom = Math.max(bottom, widget.getArea().relativeEndY());
        }
        assertNotNull(inventory);
        assertEquals(76, inventory.h());
        assertEquals(70, bottom);
        assertTrue(inventory.ry - bottom >= 13);
    }

    private static void resize(IWidget widget, ResizeNode parent, AreaResizer screen) {
        StandardResizer resizer = widget.resizer();
        resizer.initialize(parent, screen);
        resizer.initResizing(false);
        resizer.resize(false);
        for (IWidget child : widget.getChildren()) resize(child, resizer, screen);
        resizer.postResize();
    }
}
