package gregtech.common.metatileentities.storage;

import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.drawable.text.LangKey;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.sizer.Area;
import com.cleanroommc.modularui.widget.sizer.AreaResizer;
import com.cleanroommc.modularui.widgets.ProgressWidget;
import com.cleanroommc.modularui.widgets.TextWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static com.cleanroommc.modularui.widget.WidgetTree.findChildAt;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LockedSafeUiTest {

    private int dirtyWrites;
    private final MetaTileEntityLockedSafe safe = new MetaTileEntityLockedSafe(
            new ResourceLocation("gregtech", "locked_safe")) {
        @Override
        public void markDirty() {
            dirtyWrites++;
        }
    };
    private final PanelSyncManager sync = new PanelSyncManager(new ModularSyncManager(false), true);
    private final ModularPanel panel = safe.buildUI(null, sync, new UISettings());
    private final IWidget locked = findChildAt(panel, "locked");
    private final IWidget loot = findChildAt(panel, "loot");
    private final ProgressWidget bar = (ProgressWidget) panel.getChildren().get(0);

    @Test
    void syncedValuesSwitchTheOpenPanelBetweenAllThreeStates() {
        assertTrue(safe.usesMui2());
        IntSyncValue progress = sync.findSyncHandler("unlock_progress", IntSyncValue.class);
        BooleanSyncValue unlocked = sync.findSyncHandler("unlocked", BooleanSyncValue.class);
        assertTrue(locked.isEnabled());
        assertFalse(loot.isEnabled());
        assertEquals(0.192f, bar.getCurrentProgress(), 0.00001f);
        progress.setIntValue(0, false, false);
        assertFalse(locked.isEnabled());
        assertFalse(loot.isEnabled());
        assertEquals(0.2f, bar.getCurrentProgress(), 0.00001f);
        progress.setIntValue(50, false, false);
        assertEquals(0.6f, bar.getCurrentProgress(), 0.00001f);
        progress.setIntValue(100, false, false);
        assertEquals(1.0f, bar.getCurrentProgress());
        assertFalse(loot.isEnabled());
        unlocked.setBoolValue(true, false, false);
        assertTrue(loot.isEnabled());
        progress.setIntValue(-1, false, false);
        assertFalse(locked.isEnabled());
    }

    @Test
    void onlyInputsReceiveItemsAndOnlyLootCanBeTaken() {
        assertEquals(6, locked.getChildren().size());
        assertEquals("gregtech.machine.locked_safe.malfunctioning", labelKey(0));
        assertEquals("gregtech.machine.locked_safe.requirements", labelKey(1));
        for (int i = 0; i < 2; i++) {
            ModularSlot input = slot(locked, 2 + i * 2);
            ModularSlot display = slot(locked, 3 + i * 2);
            assertEquals(i, input.getSlotIndex());
            assertEquals(i, display.getSlotIndex());
            assertNotSame(input.getItemHandler(), display.getItemHandler());
            assertTrue(input.isCanPut());
            assertFalse(input.isCanTake());
            assertTrue(input.getSlotGroup().allowShiftTransfer());
            assertFalse(display.isCanPut());
            assertFalse(display.isCanTake());
            assertFalse(display.canDragIntoSlot());
        }
        assertEquals(27, loot.getChildren().size());
        for (int i = 0; i < 27; i++) {
            ModularSlot output = slot(loot, i);
            assertEquals(i, output.getSlotIndex());
            assertSame(slot(loot, 0).getItemHandler(), output.getItemHandler());
            assertFalse(output.isCanPut());
            assertTrue(output.isCanTake());
        }
    }

    @Test
    void serverChecksTheLiveLockEvenBeforeThePanelRefreshes() {
        ModularSlot input = slot(locked, 2);
        ModularSlot output = slot(loot, 26);
        ItemStack diamond = new ItemStack(Items.DIAMOND);
        output.putStack(diamond);
        assertTrue(input.getFilter().test(diamond));
        assertFalse(output.canTakeStack(null));
        safe.setSafeUnlocked(true);
        assertFalse(input.isItemValid(diamond));
        assertTrue(output.canTakeStack(null));
        assertTrue(sync.findSyncHandler("unlocked", BooleanSyncValue.class).updateCacheFromSource(false));
        assertTrue(loot.isEnabled());
        assertFalse(locked.isEnabled());
    }

    @Test
    void inPlaceChangesNotifyBothInventoriesOnlyOnTheServer() {
        for (ModularSlot slot : new ModularSlot[] { slot(locked, 4), slot(loot, 26) }) {
            int before = dirtyWrites;
            slot.onSlotChangedReal(ItemStack.EMPTY, false, true, false);
            slot.onSlotChangedReal(ItemStack.EMPTY, false, false, true);
            assertEquals(before, dirtyWrites);
            slot.onSlotChangedReal(new ItemStack(Items.DIAMOND), true, false, false);
            assertEquals(before + 1, dirtyWrites);
            slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
            assertEquals(before + 2, dirtyWrites);
        }
    }

    @Test
    void bothLayoutsLeaveRoomForPlayerInventorySortButtons() {
        AreaResizer screen = new AreaResizer(new Area(0, 0, 640, 360));
        panel.resizer().initialize(screen, screen);
        panel.resizer().resize(false);
        for (IWidget widget : panel.getChildren()) measure(widget, panel, screen);
        assertEquals(ProgressWidget.Direction.UP, bar.getDirection());
        assertEquals(74, bar.getImageSize());
        assertEquals(new ResourceLocation("gregtech", "textures/gui/progress_bar/progress_bar_unlock.png"),
                bar.getFullTexture()[0].getLocation());
        assertBounds(bar, 5, 5, 166, 74);
        assertBounds(locked, 0, 0, 176, 79);
        assertBounds(loot, 0, 0, 176, 79);
        assertBounds(locked.getChildren().get(0), 5, 20, 166, 9);
        assertBounds(locked.getChildren().get(1), 5, 30, 166, 9);
        for (int i = 0; i < 4; i++) {
            assertBounds(locked.getChildren().get(2 + i), 70 + i / 2 * 18, 40 + i % 2 * 18, 18, 18);
        }
        for (int i = 0; i < 27; i++) {
            assertBounds(loot.getChildren().get(i), 8 + i % 9 * 18, 15 + i / 9 * 18, 18, 18);
        }
        Area inventory = findChildAt(panel, "player_inventory").getArea();
        assertEquals(76, inventory.height);
        assertTrue(inventory.ry - bar.getArea().relativeEndY() >= 13);
    }

    private String labelKey(int index) {
        return ((LangKey) ((TextWidget<?>) locked.getChildren().get(index)).getKey()).getKeySupplier().get();
    }

    private static ModularSlot slot(IWidget group, int index) {
        return ((ItemSlot) group.getChildren().get(index)).getSlot();
    }

    private static void assertBounds(IWidget widget, int x, int y, int width, int height) {
        Area a = widget.getArea();
        assertArrayEquals(new int[] { x, y, width, height }, new int[] { a.rx, a.ry, a.width, a.height });
    }

    private static void measure(IWidget widget, IWidget parent, AreaResizer screen) {
        widget.resizer().initialize(parent.resizer(), screen);
        widget.resizer().resize(parent.resizer().isLayout());
        for (IWidget child : widget.getChildren()) measure(child, widget, screen);
        widget.resizer().layoutChildren();
        widget.resizer().postResize();
        widget.resizer().postLayoutChildren();
        widget.resizer().postResize();
    }
}
