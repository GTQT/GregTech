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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;

import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.openSide;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchInFlightProtocolTest {

    @BeforeAll static void initCaps() { WorkbenchClientSyncTestSupport.initCaps(); }
    @AfterAll static void restoreCaps() { WorkbenchClientSyncTestSupport.restoreCaps(); }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void realWirePacketsVerifyZeroRedundantSyncOnUnchangedSearchScrollAndRescan(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        chestA.setStackInSlot(1, new ItemStack(Items.PAPER, 4).setStackDisplayName("abc"));
        WireSession s = openWired(useCover, chestA, chestB);
        try {
            s.client.search.setStringValue("abc", true, false);
            assertTrue(s.client.view.isInteractionLocked());
            assertEquals(1, s.drainC2S());
            assertTrue(s.server.view.isInteractionLocked());
            List<Integer> ids = s.serverTickAndCapture();
            assertEquals(2, ids.size()); assertEquals(2, ids.get(0)); assertEquals(4, ids.get(1));
            assertSyncComplete(s.lastS2C(), 1, 1);
            assertTrue(s.server.forceSyncs.get() > 0);
            s.deliverAllS2CAndAck();
            assertFalse(s.client.view.isInteractionLocked()); assertFalse(s.server.view.isInteractionLocked());

            s.client.search.setStringValue("ab", true, false);
            assertTrue(s.client.view.isInteractionLocked()); assertEquals(1, s.drainC2S());
            assertTrue(s.server.view.isInteractionLocked());
            s.server.container.slotClick(0, 1, ClickType.THROW, s.server.player); assertTrue(s.server.dropped.isEmpty());
            ids = s.serverTickAndCapture();
            assertEquals(1, ids.size()); assertEquals(4, ids.get(0)); assertEquals(0, s.server.forceSyncs.get());
            assertSyncComplete(s.lastS2C(), 2, 2);
            s.deliverAllS2CAndAck();
            assertFalse(s.client.view.isInteractionLocked()); assertFalse(s.server.view.isInteractionLocked());

            s.client.sync.sendScrollRow(0);
            assertTrue(s.client.view.isInteractionLocked()); assertEquals(1, s.drainC2S());
            assertTrue(s.server.view.isInteractionLocked());
            s.server.container.slotClick(0, 1, ClickType.THROW, s.server.player); assertTrue(s.server.dropped.isEmpty());
            ids = s.serverTickAndCapture();
            assertEquals(1, ids.size()); assertEquals(4, ids.get(0)); assertEquals(0, s.server.forceSyncs.get());
            assertSyncComplete(s.lastS2C(), 3, 3);
            s.deliverAllS2CAndAck();
            assertFalse(s.client.view.isInteractionLocked()); assertFalse(s.server.view.isInteractionLocked());

            s.server.container.slotClick(0, 0, ClickType.PICKUP, s.server.player);
            assertEquals("abc", s.server.player.inventory.getItemStack().getDisplayName());

            assertTrue(s.serverHolder.refreshConnectedInventoryForClick());
            ids = s.serverTickAndCapture();
            assertTrue(ids.isEmpty()); assertEquals(0, s.server.forceSyncs.get());
        } finally { s.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void rapidScrollsOverRealWireQueueStayLockedUntilFinalReplyAndAck(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        for (int i = 0; i < 27; i++) chestA.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
        for (int i = 0; i < 21; i++) chestB.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
        chestB.setStackInSlot(21, new ItemStack(Items.DIAMOND, 8));
        WireSession s = openWired(useCover, chestA, chestB);
        try {
            s.client.sync.sendScrollRow(1); s.client.sync.sendScrollRow(0);
            assertEquals(2, s.client.sync.getClientSentRequestSeq()); assertEquals(2, s.c2s.size());

            s.deliverOneC2S();
            assertEquals(2, s.serverTickAndCapture().size());
            List<Packet> reply1 = new ArrayList<>(s.s2c); s.s2c.clear();

            s.deliverOneC2S();
            assertEquals(2, s.server.sync.getServerViewRevision()); assertEquals(2, s.server.sync.getServerLatestRequestSeq());

            for (Packet p : reply1) s.deliverToClient(p);
            assertTrue(s.client.view.isInteractionLocked()); assertEquals(1, s.drainC2S());
            assertTrue(s.server.view.isInteractionLocked());

            assertEquals(2, s.serverTickAndCapture().size());
            s.deliverAllS2CAndAck();
            assertFalse(s.client.view.isInteractionLocked()); assertFalse(s.server.view.isInteractionLocked());
        } finally { s.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void serverSearchEchoDisposeAndServerOnlySessionNeverSpuriouslyLock(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        chestA.setStackInSlot(0, new ItemStack(Items.DIAMOND, 4));
        WireSession s = openWired(useCover, chestA, chestB);
        try {
            s.client.sync.beginServerSearchEcho();
            try { s.client.search.setStringValue("Echo", true, false); } finally { s.client.sync.endServerSearchEcho(); }
            assertEquals("echo", s.client.view.getSearchText());
            assertFalse(s.client.view.isInteractionLocked()); assertTrue(s.c2s.isEmpty());

            s.client.sync.sendScrollRow(1);
            assertTrue(s.client.view.isInteractionLocked());
            s.client.sync.dispose();
            assertFalse(s.client.view.isInteractionLocked());
        } finally { s.close(); }

        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        tiles.put(BlockPos.ORIGIN.north(), WorkbenchClientSyncTestSupport.chestTile(chestA));
        IWorkbenchHolder sh = WorkbenchClientSyncTestSupport.placeServerHolder(WorkbenchClientSyncTestSupport.simpleWorld(tiles), tiles, useCover);
        sh.refreshInventoryCache();
        Side serverOnly = openSide(sh, false);
        try {
            serverOnly.container.detectAndSendChanges();
            serverOnly.search.setStringValue("diamond", true, false);
            serverOnly.container.detectAndSendChanges();
            assertFalse(serverOnly.view.isInteractionLocked());
            serverOnly.container.slotClick(0, 0, ClickType.PICKUP, serverOnly.player);
            assertEquals(Items.DIAMOND, serverOnly.player.inventory.getItemStack().getItem());
        } finally { serverOnly.close(); }
    }

    private static WireSession openWired(boolean useCover, ItemStackHandler chestA, ItemStackHandler chestB) {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        tiles.put(BlockPos.ORIGIN.north(), WorkbenchClientSyncTestSupport.chestTile(chestA));
        tiles.put(BlockPos.ORIGIN.south(), WorkbenchClientSyncTestSupport.chestTile(chestB));
        IWorkbenchHolder sh = WorkbenchClientSyncTestSupport.placeServerHolder(WorkbenchClientSyncTestSupport.simpleWorld(tiles), tiles, useCover);
        sh.refreshInventoryCache();
        IWorkbenchHolder ch = WorkbenchClientSyncTestSupport.newClientHolder(useCover);
        WireSession s = new WireSession(sh, openSide(sh, false), openSide(ch, true));
        s.server.container.detectAndSendChanges();
        s.deliverAllS2CAndAck();
        return s;
    }

    private static final class Packet {
        final int id; final byte[] bytes;
        Packet(int id, PacketBuffer buf) { this.id = id; bytes = new byte[buf.readableBytes()]; buf.getBytes(buf.readerIndex(), bytes); }
    }

    private static final class WireSession {
        final IWorkbenchHolder serverHolder; final Side server, client;
        final Queue<Packet> c2s = new ArrayDeque<>(), s2c = new ArrayDeque<>();
        WireSession(IWorkbenchHolder sh, Side s, Side c) {
            serverHolder = sh; server = s; client = c;
            c.sync.setOutboundPacketObserver((id, buf) -> c2s.add(new Packet(id, buf)));
            s.sync.setOutboundPacketObserver((id, buf) -> s2c.add(new Packet(id, buf)));
        }
        int drainC2S() { int n = 0; while (!c2s.isEmpty()) { deliverOneC2S(); n++; } return n; }
        void deliverOneC2S() {
            Packet p = c2s.remove(); PacketBuffer b = new PacketBuffer(Unpooled.wrappedBuffer(p.bytes));
            try { server.sync.readOnServer(p.id, b); } finally { b.release(); }
        }
        List<Integer> serverTickAndCapture() {
            server.forcedSlots.clear(); server.forceSyncs.set(0); s2c.clear();
            server.container.detectAndSendChanges();
            List<Integer> ids = new ArrayList<>(); for (Packet p : s2c) ids.add(p.id); return ids;
        }
        void deliverToClient(Packet p) {
            PacketBuffer b = new PacketBuffer(Unpooled.wrappedBuffer(p.bytes));
            try { client.sync.readOnClient(p.id, b); } finally { b.release(); }
        }
        void deliverAllS2CAndAck() { while (!s2c.isEmpty()) deliverToClient(s2c.remove()); drainC2S(); }
        Packet lastS2C() { Packet last = null; for (Packet p : s2c) last = p; return last; }
        void close() { client.close(); server.close(); }
    }

    private static void assertSyncComplete(Packet p, int expectedRev, int expectedAckReq) {
        PacketBuffer b = new PacketBuffer(Unpooled.wrappedBuffer(p.bytes));
        try { assertEquals(expectedRev, b.readVarInt()); assertEquals(expectedAckReq, b.readVarInt()); } finally { b.release(); }
    }
}
