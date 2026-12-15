package gregtech.common.mui.widget.workbench;

import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.SyncFixture;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchClientMappingAuthorityTest {

    @BeforeAll static void initCaps() { WorkbenchClientSyncTestSupport.initCaps(); }
    @AfterAll static void restoreCaps() { WorkbenchClientSyncTestSupport.restoreCaps(); }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void removingPrecedingChestThenWideningSearchKeepsClientAndServerAligned(boolean useCover) {
        DualSide ui = openNamedPair(useCover);
        try {
            ui.setSearch("abc");
            assertPair(ui, 28, -1);
            ui.tiles.remove(BlockPos.ORIGIN.north());
            assertTrue(ui.serverHolder.refreshConnectedInventoryForClick());
            ui.sync(false);
            assertEquals(27, ui.clientHolder.getConnectedInventory().getSlots());
            ui.setSearch("ab");
            assertPair(ui, 1, -1);
            assertEquals("abc", ui.client.view.getStackInSlot(0).getDisplayName());
            assertEquals("abc", ui.server.slots[0].decrStackSize(1).getDisplayName());
            ui.forceSyncs.set(0);
            for (int i = 0; i < 2; i++) { assertTrue(ui.serverHolder.refreshConnectedInventoryForClick()); ui.sync(false); }
            assertEquals(0, ui.forceSyncs.get());
            assertPair(ui, 1, -1);
        } finally { ui.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void unobserved54To0To54SwapWithSearchAbcThenAbThenClearNeverResurrectsAbd(boolean useCover) {
        DualSide ui = openNamedPair(useCover);
        try {
            ui.setSearch("abc");
            ui.replaceNorthWithEmptyViaZero();
            ui.setSearch("ab");
            assertPair(ui, 28, -1);
            assertEquals("abc", ui.client.view.getStackInSlot(0).getDisplayName());
            assertEquals("abc", ui.server.slots[0].decrStackSize(1).getDisplayName());
            ui.setSearch("");
            assertTrue(ui.clientHolder.getConnectedInventory().getStackInSlot(0).isEmpty());
        } finally { ui.close(); }
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void unobserved54To0To54WithActiveSearchAbdClearsDisappearedMatch(boolean useCover) {
        DualSide ui = openNamedPair(useCover);
        try {
            ui.setSearch("abd");
            assertEquals(0, ui.client.view.getBackingSlot(0));
            assertEquals("abd", ui.client.view.getStackInSlot(0).getDisplayName());
            ui.replaceNorthWithEmptyViaZero();
            assertPair(ui, -1, -1);
            assertTrue(ui.client.view.getStackInSlot(0).isEmpty());
        } finally { ui.close(); }
    }

    private static void assertPair(DualSide ui, int s0, int s1) {
        assertEquals(s0, ui.server.view.getBackingSlot(0)); assertEquals(s1, ui.server.view.getBackingSlot(1));
        assertEquals(s0, ui.client.view.getBackingSlot(0)); assertEquals(s1, ui.client.view.getBackingSlot(1));
    }

    private static DualSide openNamedPair(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27);
        chestA.setStackInSlot(0, new ItemStack(Items.PAPER).setStackDisplayName("abd"));
        ItemStackHandler chestB = new ItemStackHandler(27);
        chestB.setStackInSlot(1, new ItemStack(Items.PAPER).setStackDisplayName("abc"));
        return openDual(useCover, chestA, chestB);
    }

    @ParameterizedTest @ValueSource(booleans = { false, true })
    void clientSendScrollRowWaitsForServerSyncAndClearsEmptiedHiddenSlot(boolean useCover) {
        ItemStackHandler chestA = new ItemStackHandler(27);
        ItemStackHandler chestB = new ItemStackHandler(27);
        for (int i = 0; i < 27; i++) chestA.setStackInSlot(i, new ItemStack(Blocks.STONE, 1));
        for (int i = 0; i < 21; i++) chestB.setStackInSlot(i, new ItemStack(Blocks.STONE, 1));
        chestB.setStackInSlot(21, new ItemStack(Items.DIAMOND, 8));
        DualSide ui = openDual(useCover, chestA, chestB);
        try {
            ui.deliverScrollToServer(1);
            assertEquals(Items.DIAMOND, ui.client.view.getStackInSlot(40).getItem());
            ui.deliverScrollToServer(0);
            chestB.setStackInSlot(21, ItemStack.EMPTY);
            int[] beforeScroll = ui.client.view.copySlotMapping();
            ui.client.sync.sendScrollRow(1);
            assertEquals(1, ui.client.sync.getClientScrollRow());
            assertArrayEquals(beforeScroll, ui.client.view.copySlotMapping());
            ui.deliverScrollToServer(1);
            assertEquals(48, ui.client.view.getBackingSlot(40));
            assertTrue(ui.client.view.getStackInSlot(40).isEmpty());
            assertTrue(ui.clientHolder.getConnectedInventory().getStackInSlot(48).isEmpty());
        } finally { ui.close(); }
    }

    private static DualSide openDual(boolean useCover, ItemStackHandler chestA, ItemStackHandler chestB) {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        tiles.put(BlockPos.ORIGIN.north(), WorkbenchClientSyncTestSupport.chestTile(chestA));
        tiles.put(BlockPos.ORIGIN.south(), WorkbenchClientSyncTestSupport.chestTile(chestB));
        World world = WorkbenchClientSyncTestSupport.simpleWorld(tiles);
        IWorkbenchHolder sh = WorkbenchClientSyncTestSupport.placeServerHolder(world, tiles, useCover);
        sh.refreshInventoryCache();
        IWorkbenchHolder ch = WorkbenchClientSyncTestSupport.newClientHolder(useCover);
        AtomicInteger fs = new AtomicInteger();
        SyncFixture s = WorkbenchClientSyncTestSupport.openUiFixture(sh, false, fs);
        SyncFixture c = WorkbenchClientSyncTestSupport.openUiFixture(ch, true, new AtomicInteger());
        DualSide ui = new DualSide(tiles, chestB, sh, ch, s, c, fs);
        ui.sync(true);
        return ui;
    }

    private static final class DualSide {
        final Map<BlockPos, TileEntity> tiles; final ItemStackHandler southChest;
        final IWorkbenchHolder serverHolder; final IWorkbenchHolder clientHolder;
        final SyncFixture server; final SyncFixture client; final AtomicInteger forceSyncs;
        int lastBacking = -1, lastRows = -1, lastScroll = -1;
        int[] lastMap = new int[0];
        final ItemStack[] lastSent = new ItemStack[48];

        DualSide(Map<BlockPos, TileEntity> t, ItemStackHandler sb, IWorkbenchHolder sh, IWorkbenchHolder ch,
                 SyncFixture s, SyncFixture c, AtomicInteger fs) {
            tiles = t; southChest = sb; serverHolder = sh; clientHolder = ch; server = s; client = c; forceSyncs = fs;
            Arrays.fill(lastSent, ItemStack.EMPTY);
        }

        void replaceNorthWithEmptyViaZero() {
            tiles.remove(BlockPos.ORIGIN.north()); tiles.remove(BlockPos.ORIGIN.south());
            assertTrue(serverHolder.refreshConnectedInventoryForClick());
            tiles.put(BlockPos.ORIGIN.north(), WorkbenchClientSyncTestSupport.chestTile(new ItemStackHandler(27)));
            tiles.put(BlockPos.ORIGIN.south(), WorkbenchClientSyncTestSupport.chestTile(southChest));
            assertTrue(serverHolder.refreshConnectedInventoryForClick());
            sync(false);
        }

        void setSearch(String text) {
            client.search.setStringValue(text, true, false);
            server.search.setStringValue(text, true, false);
            sync(false);
        }

        void deliverScrollToServer(int row) {
            PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
            try { buf.writeVarInt(row); server.sync.readOnServer(1, buf); } finally { buf.release(); }
            sync(false);
        }

        void sync(boolean init) {
            server.forcedSlots.clear();
            server.msm.detectAndSendChanges(init);
            int b = server.view.getBackingSlotCount(), r = (server.view.getTotalFilteredSlots() + 7) / 8;
            int sc = server.view.getScrollRow();
            int[] map = server.view.copySlotMapping();
            Set<Integer> forced = new HashSet<>(server.forcedSlots);
            if (init || !forced.isEmpty() || b != lastBacking || r != lastRows || sc != lastScroll ||
                    !Arrays.equals(map, lastMap)) {
                lastBacking = b; lastRows = r; lastScroll = sc; lastMap = map;
                WorkbenchClientSyncTestSupport.deliverSyncView(client.sync, b, r, sc, map);
            }
            for (int i = 0; i < 48; i++) {
                ItemStack cur = server.view.getStackInSlot(i);
                if (forced.contains(i) || !ItemStack.areItemStacksEqual(cur, lastSent[i])) {
                    lastSent[i] = cur.isEmpty() ? ItemStack.EMPTY : cur.copy();
                    if (client.view.getBackingSlot(i) >= 0) client.view.setStackInSlot(i, lastSent[i].copy());
                }
            }
        }

        void close() { client.close(); server.close(); }
    }
}
