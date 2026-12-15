package gregtech.common.mui.widget.workbench;

import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.Side;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;

import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.PLAYER_BASE;
import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.countDropped;
import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.dragSlots;
import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.openSide;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.applyPackets;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchLockedSyncAndProtocolEdgeTest {

    @BeforeAll static void initCaps() { WorkbenchClientSyncTestSupport.initCaps(); }
    @AfterAll static void restoreCaps() { WorkbenchClientSyncTestSupport.restoreCaps(); }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void pipelinedBagClickAfterLockedSlotRejectKeepsCursorSynced(boolean useCover) {
        Session s = openSession(useCover, new ItemStackHandler(27), new ItemStackHandler(27));
        try {
            s.client.player.inventory.setInventorySlotContents(1, new ItemStack(Items.EMERALD, 3));
            s.server.player.inventory.setInventorySlotContents(1, new ItemStack(Items.EMERALD, 3));
            s.client.sync.sendScrollRow(1);
            s.drainC2S();
            assertTrue(s.client.view.isInteractionLocked() && s.server.view.isInteractionLocked());
            s.server.packets.clear();

            s.client.container.slotClick(0, 0, ClickType.PICKUP, s.client.player);
            s.server.container.slotClick(0, 0, ClickType.PICKUP, s.server.player);
            s.client.container.slotClick(PLAYER_BASE + 1, 0, ClickType.PICKUP, s.client.player);
            s.server.container.slotClick(PLAYER_BASE + 1, 0, ClickType.PICKUP, s.server.player);

            s.replayServerPackets();
            s.serverTickAndDeliverAll();
            s.server.container.detectAndSendChanges();
            assertEquals(Items.EMERALD, s.client.player.inventory.getItemStack().getItem());
            assertEquals(3, s.client.player.inventory.getItemStack().getCount());
            assertEquals(3, s.server.player.inventory.getItemStack().getCount());
            assertTrue(s.client.player.inventory.getStackInSlot(1).isEmpty());
            assertTrue(s.server.player.inventory.getStackInSlot(1).isEmpty());

            s.client.container.slotClick(PLAYER_BASE + 1, 0, ClickType.PICKUP, s.client.player);
            s.server.container.slotClick(PLAYER_BASE + 1, 0, ClickType.PICKUP, s.server.player);
            s.client.container.onContainerClosed(s.client.player);
            s.server.container.onContainerClosed(s.server.player);
            assertEquals(0, countDropped(s.server, Items.EMERALD));
            assertEquals(3, s.client.player.inventory.getStackInSlot(1).getCount());
            assertEquals(3, s.server.player.inventory.getStackInSlot(1).getCount());
        } finally { s.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void serverLocksFirstQuickCraftDragRestoresClientCursorAndSlots(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27);
        Session s = openSession(useCover, chestA, null);
        try {
            s.client.player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 8));
            s.server.player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 8));
            s.client.container.slotClick(PLAYER_BASE, 0, ClickType.PICKUP, s.client.player);
            s.server.container.slotClick(PLAYER_BASE, 0, ClickType.PICKUP, s.server.player);

            s.tiles.put(BlockPos.ORIGIN.south(), WorkbenchClientSyncTestSupport.chestTile(new ItemStackHandler(27)));
            assertTrue(s.serverHolder.refreshConnectedInventoryForClick());
            s.server.container.detectAndSendChanges();
            assertTrue(s.server.view.isInteractionLocked());
            assertFalse(s.client.view.isInteractionLocked());
            s.server.packets.clear();

            dragSlots(s.client, 0, 1);
            dragSlots(s.server, 0, 1);
            s.replayServerPackets();
            s.deliverPendingS2CAndAck();

            assertEquals(Items.DIAMOND, s.client.player.inventory.getItemStack().getItem());
            assertEquals(8, s.client.player.inventory.getItemStack().getCount());
            assertEquals(8, s.server.player.inventory.getItemStack().getCount());
            assertTrue(s.client.view.getStackInSlot(0).isEmpty() && s.client.view.getStackInSlot(1).isEmpty());
            assertTrue(chestA.getStackInSlot(0).isEmpty() && chestA.getStackInSlot(1).isEmpty());
            assertFalse(s.client.view.isInteractionLocked() || s.server.view.isInteractionLocked());
        } finally { s.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void serverLocksFirstPickupAllAndQuickMoveRestoreClientAndServer(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27);
        chestA.setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        Session s = openSession(useCover, chestA, null);
        try {
            s.client.player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 1));
            s.server.player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 1));
            s.client.player.inventory.setInventorySlotContents(2, new ItemStack(Items.EMERALD, 5));
            s.server.player.inventory.setInventorySlotContents(2, new ItemStack(Items.EMERALD, 5));
            s.client.container.slotClick(PLAYER_BASE, 0, ClickType.PICKUP, s.client.player);
            s.server.container.slotClick(PLAYER_BASE, 0, ClickType.PICKUP, s.server.player);

            s.tiles.put(BlockPos.ORIGIN.south(), WorkbenchClientSyncTestSupport.chestTile(new ItemStackHandler(27)));
            assertTrue(s.serverHolder.refreshConnectedInventoryForClick());
            s.server.container.detectAndSendChanges();
            assertTrue(s.server.view.isInteractionLocked() && !s.client.view.isInteractionLocked());

            s.server.packets.clear();
            s.client.container.slotClick(PLAYER_BASE, 0, ClickType.PICKUP_ALL, s.client.player);
            s.server.container.slotClick(PLAYER_BASE, 0, ClickType.PICKUP_ALL, s.server.player);
            s.replayServerPackets();
            assertEquals(1, s.client.player.inventory.getItemStack().getCount());
            assertEquals(1, s.server.player.inventory.getItemStack().getCount());
            assertEquals(8, chestA.getStackInSlot(0).getCount());
            assertEquals(8, s.client.view.getStackInSlot(0).getCount());

            s.client.container.slotClick(PLAYER_BASE, 0, ClickType.PICKUP, s.client.player);
            s.server.container.slotClick(PLAYER_BASE, 0, ClickType.PICKUP, s.server.player);
            s.server.packets.clear();
            s.client.container.slotClick(PLAYER_BASE + 2, 0, ClickType.QUICK_MOVE, s.client.player);
            s.server.container.slotClick(PLAYER_BASE + 2, 0, ClickType.QUICK_MOVE, s.server.player);
            s.replayServerPackets();
            assertEquals(5, s.client.player.inventory.getStackInSlot(2).getCount());
            assertEquals(5, s.server.player.inventory.getStackInSlot(2).getCount());
            assertTrue(chestA.getStackInSlot(1).isEmpty());

            s.server.packets.clear();
            s.client.container.slotClick(0, 0, ClickType.QUICK_MOVE, s.client.player);
            s.server.container.slotClick(0, 0, ClickType.QUICK_MOVE, s.server.player);
            s.replayServerPackets();
            s.deliverPendingS2CAndAck();
            assertEquals(8, chestA.getStackInSlot(0).getCount());
            assertEquals(8, s.client.view.getStackInSlot(0).getCount());
            assertEquals(1, s.client.player.inventory.getStackInSlot(0).getCount());
            assertTrue(s.client.player.inventory.getStackInSlot(1).isEmpty());
        } finally { s.close(); }
    }

    private static Session openSession(boolean useCover, ItemStackHandler chestA, ItemStackHandler chestB) {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        tiles.put(BlockPos.ORIGIN.north(), WorkbenchClientSyncTestSupport.chestTile(chestA));
        if (chestB != null) tiles.put(BlockPos.ORIGIN.south(), WorkbenchClientSyncTestSupport.chestTile(chestB));
        IWorkbenchHolder sh = WorkbenchClientSyncTestSupport.placeServerHolder(WorkbenchClientSyncTestSupport.simpleWorld(tiles), tiles, useCover);
        sh.refreshInventoryCache();
        IWorkbenchHolder ch = WorkbenchClientSyncTestSupport.newClientHolder(useCover);
        Session s = new Session(tiles, sh, openSide(sh, false), openSide(ch, true));
        s.serverTickAndDeliverAll();
        return s;
    }

    private static final class WirePkt {
        final int id; final byte[] bytes;
        WirePkt(int id, PacketBuffer buf) { this.id = id; bytes = new byte[buf.readableBytes()]; buf.getBytes(buf.readerIndex(), bytes); }
    }

    private static final class Session {
        final Map<BlockPos, TileEntity> tiles; final IWorkbenchHolder serverHolder; final Side server, client;
        final Queue<WirePkt> c2s = new ArrayDeque<>(), s2c = new ArrayDeque<>();
        Session(Map<BlockPos, TileEntity> t, IWorkbenchHolder sh, Side s, Side c) {
            tiles = t; serverHolder = sh; server = s; client = c;
            c.sync.setOutboundPacketObserver((id, buf) -> c2s.add(new WirePkt(id, buf)));
            s.sync.setOutboundPacketObserver((id, buf) -> s2c.add(new WirePkt(id, buf)));
        }
        void drainC2S() {
            while (!c2s.isEmpty()) {
                WirePkt p = c2s.remove(); PacketBuffer b = new PacketBuffer(Unpooled.wrappedBuffer(p.bytes));
                try { server.sync.readOnServer(p.id, b); } finally { b.release(); }
            }
        }
        void replayServerPackets() { applyPackets(client.container, client.player.inventory, server.packets); server.packets.clear(); }
        void serverTickAndDeliverAll() { server.container.detectAndSendChanges(); deliverPendingS2CAndAck(); }
        void deliverPendingS2CAndAck() {
            while (!s2c.isEmpty()) {
                WirePkt p = s2c.remove(); PacketBuffer b = new PacketBuffer(Unpooled.wrappedBuffer(p.bytes));
                try { client.sync.readOnClient(p.id, b); } finally { b.release(); }
                if (p.id == 2) for (int i = 0; i < 48; i++) if (client.view.getBackingSlot(i) >= 0) client.view.setStackInSlot(i, server.view.getStackInSlot(i).copy());
            }
            drainC2S();
        }
        void close() { client.close(); server.close(); }
    }
}
