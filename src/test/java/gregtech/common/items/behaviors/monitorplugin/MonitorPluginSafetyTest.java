package gregtech.common.items.behaviors.monitorplugin;

import gregtech.api.gui.IUIHolder;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.Widget;
import gregtech.api.gui.resources.TextureArea;
import gregtech.api.gui.widgets.ImageCycleButtonWidget;
import gregtech.api.gui.widgets.ToggleButtonWidget;
import gregtech.common.gui.impl.FakeModularUIPluginContainer;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitorPluginSafetyTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void fakeGuiSyncIdIncrementsMonotonicallyOnRebuilds() {
        FakeGuiPluginBehavior behavior = new FakeGuiPluginBehavior();
        int firstSyncId = behavior.allocateNextSyncId();
        int secondSyncId = behavior.allocateNextSyncId();
        assertTrue(firstSyncId > 0);
        assertEquals(firstSyncId + 1, secondSyncId);
        assertFalse(firstSyncId == secondSyncId);
    }

    @Test
    void initialGuiSnapshotRoundTripsSlotsAndWidgetUpdates() {
        ItemStack stack = new ItemStack(Items.IRON_INGOT, 5);
        List<FakeGuiPluginBehavior.SlotSnapshot> slots = Collections.singletonList(
                new FakeGuiPluginBehavior.SlotSnapshot(2, stack));
        byte[] payload = new byte[] { 1, 2, 3, 4 };
        List<FakeGuiPluginBehavior.WidgetSyncSnapshot> updates = Collections.singletonList(
                new FakeGuiPluginBehavior.WidgetSyncSnapshot(7, 1, payload));

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            FakeGuiPluginBehavior.writeInitialGuiSnapshotData(buf, slots, updates);
            FakeGuiPluginBehavior.PendingInitialGuiSync parsed = FakeGuiPluginBehavior.readInitialGuiSnapshot(buf);
            assertNotNull(parsed);
            assertEquals(1, parsed.slots.size());
            assertEquals(2, parsed.slots.get(0).slotIndex);
            assertEquals(Items.IRON_INGOT, parsed.slots.get(0).stack.getItem());
            assertEquals(5, parsed.slots.get(0).stack.getCount());
            assertEquals(1, parsed.widgetUpdates.size());
            assertEquals(7, parsed.widgetUpdates.get(0).widgetId);
            assertEquals(1, parsed.widgetUpdates.get(0).updateId);
            assertArrayEquals(payload, parsed.widgetUpdates.get(0).payload);
        } finally {
            buf.release();
        }
    }

    @Test
    void initialGuiSnapshotHandlesMissingContainerAndRejectsCorruptCounts() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeBoolean(false);
            assertNull(FakeGuiPluginBehavior.readInitialGuiSnapshot(buf));

            buf.clear();
            buf.writeBoolean(true);
            buf.writeVarInt(999);
            assertThrows(DecoderException.class, () -> FakeGuiPluginBehavior.readInitialGuiSnapshot(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void advancedMonitorGuardsInteractionAndRefreshesLifecycleGeneration() {
        assertTrue(AdvancedMonitorPluginBehavior.canModifyInteraction(false, true, true));
        assertFalse(AdvancedMonitorPluginBehavior.canModifyInteraction(true, true, true));
        assertFalse(AdvancedMonitorPluginBehavior.canModifyInteraction(false, false, true));
        assertFalse(AdvancedMonitorPluginBehavior.canModifyInteraction(false, true, false));

        assertTrue(AdvancedMonitorPluginBehavior.shouldRefreshFormedPositions(false, 1L, 1L));
        assertFalse(AdvancedMonitorPluginBehavior.shouldRefreshFormedPositions(true, 4L, 4L));
        assertTrue(AdvancedMonitorPluginBehavior.shouldRefreshFormedPositions(true, 5L, 4L));
    }

    @Test
    void fakeGuiPluginActionChecksSpectatorAndBlockModifiability() {
        assertTrue(FakeGuiPluginBehavior.canExecuteFakeGuiAction(true, false, true, true, true));
        assertFalse(FakeGuiPluginBehavior.canExecuteFakeGuiAction(false, false, true, true, true));
        assertFalse(FakeGuiPluginBehavior.canExecuteFakeGuiAction(true, true, true, true, true));
        assertFalse(FakeGuiPluginBehavior.canExecuteFakeGuiAction(true, false, false, true, true));
        assertFalse(FakeGuiPluginBehavior.canExecuteFakeGuiAction(true, false, true, false, true));
        assertFalse(FakeGuiPluginBehavior.canExecuteFakeGuiAction(true, false, true, true, false));
    }

    @Test
    void fakeGuiContainerForceSyncsToggleAndCycleWidgetsAfterClientAction() {
        AtomicBoolean toggled = new AtomicBoolean(false);
        AtomicInteger mode = new AtomicInteger(0);
        TextureArea tex = new TextureArea(null, 0, 0, 1, 1);
        ModularUI ui = new ModularUI.Builder(tex, 100, 100)
                .widget(new ToggleButtonWidget(0, 0, 10, 10, tex, toggled::get, toggled::set))
                .widget(new ImageCycleButtonWidget(10, 0, 10, 10, tex, 3, mode::get, mode::set))
                .build(new IUIHolder() {

                    @Override
                    public boolean isValid() { return true; }

                    @Override
                    public boolean isRemote() { return false; }

                    @Override
                    public void markAsDirty() {}
                }, null);
        List<Integer> syncedUpdates = new ArrayList<>();
        FakeModularUIPluginContainer container = new FakeModularUIPluginContainer(ui, null) {

            @Override
            public void writeUpdateInfo(Widget widget, int updateId, Consumer<PacketBuffer> writer) {
                syncedUpdates.add(ui.guiWidgets.inverse().get(widget));
            }
        };
        PacketBuffer action = new PacketBuffer(Unpooled.buffer());
        try {
            action.writeVarInt(0).writeVarInt(0).writeVarInt(0).writeVarInt(1).writeBoolean(true);
            container.handleClientAction(action);
            action.clear();
            action.writeVarInt(0).writeVarInt(0).writeVarInt(1).writeVarInt(1).writeVarInt(2);
            container.handleClientAction(action);
            assertTrue(toggled.get());
            assertEquals(2, mode.get());
            assertEquals(2, syncedUpdates.size());
            assertEquals(0, syncedUpdates.get(0));
            assertEquals(1, syncedUpdates.get(1));
        } finally {
            action.release();
        }
    }
}
