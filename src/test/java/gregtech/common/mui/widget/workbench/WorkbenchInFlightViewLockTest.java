package gregtech.common.mui.widget.workbench;

import gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.DualUi;
import gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.ServerReply;
import gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.Side;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.PLAYER_BASE;
import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.countDropped;
import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.dragSlots;
import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.openDual;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchInFlightViewLockTest {

    @BeforeAll static void initCaps() { WorkbenchClientSyncTestSupport.initCaps(); }
    @AfterAll static void restoreCaps() { WorkbenchClientSyncTestSupport.restoreCaps(); }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void scrollInFlightCtrlQNeverDropsHiddenDiamondsAndUnlocksAfterAck(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        for (int i = 0; i < 27; i++) chestA.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
        for (int i = 0; i < 21; i++) chestB.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
        chestB.setStackInSlot(21, new ItemStack(Items.DIAMOND, 8));
        DualUi ui = openDual(useCover, chestA, chestB);
        try {
            assertEquals(Items.PAPER, ui.client.view.getStackInSlot(40).getItem());
            ui.client.sync.sendScrollRow(1);
            ui.deliverScroll(1, 1);
            assertEquals(48, ui.server.view.getBackingSlot(40));

            ui.client.container.slotClick(40, 1, ClickType.THROW, ui.client.player);
            ui.server.container.slotClick(40, 1, ClickType.THROW, ui.server.player);
            assertEquals(0, countDropped(ui.server, Items.DIAMOND));
            assertEquals(0, countDropped(ui.client, Items.PAPER));
            assertEquals(8, chestB.getStackInSlot(21).getCount());
            assertEquals(Items.PAPER, ui.client.view.getStackInSlot(40).getItem());

            ui.deliverReply(ui.captureReply(false, 1, 1));
            ui.deliverAck(1);
            ui.server.container.slotClick(40, 0, ClickType.THROW, ui.server.player);
            assertEquals(1, countDropped(ui.server, Items.DIAMOND));
            assertEquals(7, chestB.getStackInSlot(21).getCount());
            ui.server.container.slotClick(40, 0, ClickType.PICKUP, ui.server.player);
            assertEquals(7, ui.server.player.inventory.getItemStack().getCount());
            assertTrue(chestB.getStackInSlot(21).isEmpty());
        } finally { ui.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void searchInFlightBlocksAllClickTypesAcrossClientAndServer(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        chestA.setStackInSlot(0, new ItemStack(Items.PAPER, 4));
        chestA.setStackInSlot(1, new ItemStack(Items.DIAMOND, 8));
        DualUi ui = openDual(useCover, chestA, chestB);
        try {
            ui.client.search.setStringValue("diamond", true, false);
            ui.deliverSearch(1, "diamond");
            assertEquals(1, ui.server.view.getBackingSlot(0));
            assertEquals(0, ui.client.view.getBackingSlot(0));

            for (Side side : new Side[] { ui.client, ui.server }) {
                side.container.slotClick(0, 0, ClickType.PICKUP, side.player);
                side.container.slotClick(0, 0, ClickType.QUICK_MOVE, side.player);
                side.player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 3));
                side.container.slotClick(PLAYER_BASE, 0, ClickType.QUICK_MOVE, side.player);
                assertEquals(3, side.player.inventory.getStackInSlot(0).getCount());
                side.player.inventory.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 2));
                side.container.slotClick(0, 0, ClickType.SWAP, side.player);
                assertEquals(Items.EMERALD, side.player.inventory.getStackInSlot(0).getItem());
                assertEquals(2, side.player.inventory.getStackInSlot(0).getCount());
                side.container.slotClick(0, 1, ClickType.THROW, side.player);
                side.player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 4));
                dragSlots(side, 0, 2);
                assertEquals(4, side.player.inventory.getItemStack().getCount());
                side.player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 1));
                side.container.slotClick(PLAYER_BASE + 1, 0, ClickType.PICKUP_ALL, side.player);
                assertEquals(1, side.player.inventory.getItemStack().getCount());
                side.player.inventory.setItemStack(new ItemStack(Items.PAPER, 1));
                side.container.slotClick(PLAYER_BASE + 1, 0, ClickType.PICKUP_ALL, side.player);
                assertEquals(1, side.player.inventory.getItemStack().getCount());
                side.container.slotClick(0, 0, ClickType.PICKUP_ALL, side.player);
                assertEquals(1, side.player.inventory.getItemStack().getCount());
                side.player.inventory.setItemStack(ItemStack.EMPTY);
            }
            assertEquals(0, countDropped(ui.server, Items.DIAMOND));
            assertEquals(0, countDropped(ui.client, Items.PAPER));
            assertEquals(4, chestA.getStackInSlot(0).getCount());
            assertEquals(8, chestA.getStackInSlot(1).getCount());
            assertEquals(4, ui.client.view.getStackInSlot(0).getCount());

            ui.deliverReply(ui.captureReply(false, 1, 1));
            ui.deliverAck(1);
            ui.server.container.slotClick(0, 0, ClickType.PICKUP, ui.server.player);
            assertEquals(Items.DIAMOND, ui.server.player.inventory.getItemStack().getItem());
            assertEquals(8, ui.server.player.inventory.getItemStack().getCount());
        } finally { ui.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void rapidScrollsStayLockedAfterFirstReplyAndUnlockOnlyAfterFinalAck(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        for (int i = 0; i < 27; i++) chestA.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
        for (int i = 0; i < 21; i++) chestB.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
        chestB.setStackInSlot(21, new ItemStack(Items.DIAMOND, 8));
        DualUi ui = openDual(useCover, chestA, chestB);
        try {
            ui.client.sync.sendScrollRow(1);
            ui.client.sync.sendScrollRow(0);
            ui.deliverScroll(1, 1);
            ServerReply reply1 = ui.captureReply(false, 1, 1);
            ui.deliverScroll(0, 2);

            ui.deliverReply(reply1);
            ui.deliverAck(1);
            ui.client.container.slotClick(40, 1, ClickType.THROW, ui.client.player);
            ui.server.container.slotClick(40, 1, ClickType.THROW, ui.server.player);
            ui.client.container.slotClick(40, 0, ClickType.PICKUP, ui.client.player);
            ui.server.container.slotClick(40, 0, ClickType.PICKUP, ui.server.player);
            assertEquals(0, countDropped(ui.client, Items.DIAMOND));
            assertEquals(0, countDropped(ui.server, Items.PAPER));
            assertTrue(ui.client.player.inventory.getItemStack().isEmpty());
            assertTrue(ui.server.player.inventory.getItemStack().isEmpty());
            assertEquals(8, chestB.getStackInSlot(21).getCount());
            assertEquals(1, chestB.getStackInSlot(13).getCount());

            ui.deliverReply(ui.captureReply(false, 2, 2));
            ui.deliverAck(2);
            ui.client.container.slotClick(40, 0, ClickType.PICKUP, ui.client.player);
            ui.server.container.slotClick(40, 0, ClickType.PICKUP, ui.server.player);
            assertEquals(Items.PAPER, ui.client.player.inventory.getItemStack().getItem());
            assertEquals(Items.PAPER, ui.server.player.inventory.getItemStack().getItem());
        } finally { ui.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void unchangedSearchAndClampedScrollUnlockCleanlyWithZeroRedundantResync(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        chestA.setStackInSlot(1, new ItemStack(Items.PAPER, 4).setStackDisplayName("abc"));
        DualUi ui = openDual(useCover, chestA, chestB);
        try {
            ui.client.search.setStringValue("abc", true, false);
            ui.deliverSearch(1, "abc");
            ui.deliverReply(ui.captureReply(false, 1, 1));
            ui.deliverAck(1);
            assertEquals(1, ui.server.view.getBackingSlot(0));
            assertEquals(-1, ui.server.view.getBackingSlot(1));

            ui.client.search.setStringValue("ab", true, false);
            ui.client.container.slotClick(0, 0, ClickType.PICKUP, ui.client.player);
            assertTrue(ui.client.player.inventory.getItemStack().isEmpty());
            ui.deliverSearch(2, "ab");
            assertTrue(ui.client.view.isInteractionLocked() && ui.server.view.isInteractionLocked());
            ui.server.container.slotClick(0, 1, ClickType.THROW, ui.server.player);
            assertEquals(0, countDropped(ui.server, Items.PAPER));
            ServerReply unchangedSearch = ui.captureReply(false, 2, 2);
            assertFalse(unchangedSearch.viewChanged);
            assertEquals(0, ui.server.forceSyncs.get());
            ui.deliverReply(unchangedSearch); ui.deliverAck(2);

            ui.client.sync.sendScrollRow(0);
            ui.client.container.slotClick(0, 0, ClickType.PICKUP, ui.client.player);
            assertTrue(ui.client.player.inventory.getItemStack().isEmpty());
            ui.deliverScroll(0, 3);
            assertTrue(ui.client.view.isInteractionLocked() && ui.server.view.isInteractionLocked());
            ui.server.container.slotClick(0, 1, ClickType.THROW, ui.server.player);
            assertEquals(0, countDropped(ui.server, Items.PAPER));
            ServerReply clampedScroll = ui.captureReply(false, 3, 3);
            assertFalse(clampedScroll.viewChanged);
            assertEquals(0, ui.server.forceSyncs.get());
            ui.deliverReply(clampedScroll); ui.deliverAck(3);

            ui.client.container.slotClick(0, 0, ClickType.PICKUP, ui.client.player);
            ui.server.container.slotClick(0, 0, ClickType.PICKUP, ui.server.player);
            assertEquals("abc", ui.client.player.inventory.getItemStack().getDisplayName());
            assertEquals("abc", ui.server.player.inventory.getItemStack().getDisplayName());

            assertTrue(ui.serverHolder.refreshConnectedInventoryForClick());
            ServerReply rescan = ui.captureReply(false, 3, 3);
            assertFalse(rescan.viewChanged);
            assertEquals(0, ui.server.forceSyncs.get());
        } finally { ui.close(); }
    }
}
