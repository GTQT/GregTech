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

import static gregtech.common.mui.widget.workbench.WorkbenchInFlightTestSupport.openSide;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchProtocolEdgeCasesTest {

    @BeforeAll static void initCaps() { WorkbenchClientSyncTestSupport.initCaps(); }
    @AfterAll static void restoreCaps() { WorkbenchClientSyncTestSupport.restoreCaps(); }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void dottedCapitalISearchTextDoesNotThrowDecoderExceptionAndUnlocks(boolean useCover) {
        EdgeSession s = openEdge(useCover, new ItemStackHandler(27), new ItemStackHandler(27));
        try {
            StringBuilder sb = new StringBuilder(33);
            for (int i = 0; i < 33; i++) sb.append('\u0130');
            String dottedI = sb.toString();
            s.client.search.setStringValue(dottedI, true, false);
            assertTrue(s.client.view.isInteractionLocked());
            assertEquals(1, s.c2s.size());
            assertDoesNotThrow(s::drainC2S);
            assertEquals(1, s.server.sync.getServerLatestRequestSeq());
            assertEquals(dottedI.toLowerCase(), s.server.view.getSearchText());
            s.serverTickAndDeliverAll();
            assertFalse(s.client.view.isInteractionLocked() || s.server.view.isInteractionLocked());
        } finally { s.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void legacyOneVarIntScrollRowDoesNotPermanentlyLockServer(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        for (int i = 0; i < 27; i++) chestA.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
        for (int i = 0; i < 27; i++) chestB.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        tiles.put(BlockPos.ORIGIN.north(), WorkbenchClientSyncTestSupport.chestTile(chestA));
        tiles.put(BlockPos.ORIGIN.south(), WorkbenchClientSyncTestSupport.chestTile(chestB));
        IWorkbenchHolder sh = WorkbenchClientSyncTestSupport.placeServerHolder(WorkbenchClientSyncTestSupport.simpleWorld(tiles), tiles, useCover);
        sh.refreshInventoryCache();
        Side serverOnly = openSide(sh, false);
        try {
            serverOnly.container.detectAndSendChanges();
            PacketBuffer legacy = new PacketBuffer(Unpooled.buffer());
            try { legacy.writeVarInt(1); serverOnly.sync.readOnServer(1, legacy); } finally { legacy.release(); }
            assertEquals(1, serverOnly.view.getScrollRow());
            assertEquals(8, serverOnly.view.getBackingSlot(0));
            assertFalse(serverOnly.view.isInteractionLocked());
        } finally { serverOnly.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void explicitSameKeywordReSearchRefiltersExternalInsertAndEmptyBlurStaysNoOp(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        EdgeSession s = openEdge(useCover, chestA, chestB);
        try {
            s.client.search.setStringValue("", true, false);
            assertTrue(s.c2s.isEmpty());
            assertFalse(s.client.view.isInteractionLocked());

            s.client.search.setStringValue("diamond", true, false);
            assertEquals(1, s.drainC2S());
            s.server.search.setStringValue("diamond", true, false);
            s.serverTickAndDeliverAll();
            assertEquals(-1, s.client.view.getBackingSlot(0));
            assertFalse(s.client.view.isInteractionLocked() || s.server.view.isInteractionLocked());

            chestA.setStackInSlot(0, new ItemStack(Items.DIAMOND, 6));
            s.client.search.setStringValue("diamond", true, false);
            assertTrue(s.client.view.isInteractionLocked());
            assertEquals(1, s.drainC2S());
            s.server.search.setStringValue("diamond", true, false);
            assertEquals(0, s.server.view.getBackingSlot(0));
            s.serverTickAndDeliverAll();
            assertEquals(0, s.client.view.getBackingSlot(0));
            assertEquals(Items.DIAMOND, s.client.view.getStackInSlot(0).getItem());
            assertEquals(6, s.client.view.getStackInSlot(0).getCount());
            assertFalse(s.client.view.isInteractionLocked() || s.server.view.isInteractionLocked());
        } finally { s.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void emptySearchBlurTrailingStringSyncKeepsScrollRowAndEmitsNoPackets(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27), chestB = new ItemStackHandler(27);
        for (int i = 0; i < 27; i++) {
            chestA.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
            chestB.setStackInSlot(i, new ItemStack(Items.PAPER, 1));
        }
        EdgeSession s = openEdge(useCover, chestA, chestB);
        try {
            s.client.sync.sendScrollRow(1);
            assertEquals(1, s.drainC2S());
            s.serverTickAndDeliverAll();
            assertEquals(8, s.server.view.getBackingSlot(0));
            assertEquals(8, s.client.view.getBackingSlot(0));

            s.client.search.setStringValue("", true, false);
            assertTrue(s.c2s.isEmpty());
            s.server.search.setStringValue("", true, false);

            assertEquals(8, s.server.view.getBackingSlot(0));
            assertFalse(s.server.view.isInteractionLocked() || s.client.view.isInteractionLocked());
            s.server.container.slotClick(0, 0, ClickType.PICKUP, s.server.player);
            assertEquals(1, s.server.player.inventory.getItemStack().getCount());
            assertTrue(chestA.getStackInSlot(8).isEmpty());
            s.server.forceSyncs.set(0); s.s2c.clear();
            s.server.container.detectAndSendChanges();
            assertTrue(s.s2c.isEmpty());
            assertEquals(0, s.server.forceSyncs.get());
        } finally { s.close(); }
    }

    private static EdgeSession openEdge(boolean useCover, ItemStackHandler chestA, ItemStackHandler chestB) {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        tiles.put(BlockPos.ORIGIN.north(), WorkbenchClientSyncTestSupport.chestTile(chestA));
        tiles.put(BlockPos.ORIGIN.south(), WorkbenchClientSyncTestSupport.chestTile(chestB));
        IWorkbenchHolder sh = WorkbenchClientSyncTestSupport.placeServerHolder(WorkbenchClientSyncTestSupport.simpleWorld(tiles), tiles, useCover);
        sh.refreshInventoryCache();
        IWorkbenchHolder ch = WorkbenchClientSyncTestSupport.newClientHolder(useCover);
        EdgeSession s = new EdgeSession(openSide(sh, false), openSide(ch, true));
        s.serverTickAndDeliverAll();
        return s;
    }

    private static final class WirePkt {
        final int id; final byte[] bytes;
        WirePkt(int id, PacketBuffer buf) { this.id = id; bytes = new byte[buf.readableBytes()]; buf.getBytes(buf.readerIndex(), bytes); }
    }

    private static final class EdgeSession {
        final Side server, client; final Queue<WirePkt> c2s = new ArrayDeque<>(), s2c = new ArrayDeque<>();
        EdgeSession(Side s, Side c) {
            server = s; client = c;
            c.sync.setOutboundPacketObserver((id, buf) -> c2s.add(new WirePkt(id, buf)));
            s.sync.setOutboundPacketObserver((id, buf) -> s2c.add(new WirePkt(id, buf)));
        }
        int drainC2S() {
            int n = 0;
            while (!c2s.isEmpty()) {
                WirePkt p = c2s.remove(); PacketBuffer b = new PacketBuffer(Unpooled.wrappedBuffer(p.bytes));
                try { server.sync.readOnServer(p.id, b); } finally { b.release(); }
                n++;
            }
            return n;
        }
        void serverTickAndDeliverAll() {
            server.container.detectAndSendChanges();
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
