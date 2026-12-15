package gregtech.common.mui.widget.workbench;

import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowItems;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import com.cleanroommc.modularui.core.mixins.early.minecraft.ContainerAccessor;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.ItemSlotSH;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

final class WorkbenchInFlightTestSupport {

    static final int PLAYER_BASE = 48;

    private WorkbenchInFlightTestSupport() {}

    static DualUi openDual(boolean useCover, ItemStackHandler chestA, ItemStackHandler chestB) {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        tiles.put(BlockPos.ORIGIN.north(), WorkbenchClientSyncTestSupport.chestTile(chestA));
        tiles.put(BlockPos.ORIGIN.south(), WorkbenchClientSyncTestSupport.chestTile(chestB));
        IWorkbenchHolder sh = WorkbenchClientSyncTestSupport.placeServerHolder(WorkbenchClientSyncTestSupport.simpleWorld(tiles), tiles, useCover);
        sh.refreshInventoryCache();
        IWorkbenchHolder ch = WorkbenchClientSyncTestSupport.newClientHolder(useCover);
        DualUi ui = new DualUi(sh, ch, openSide(sh, false), openSide(ch, true));
        ui.deliverReply(ui.captureReply(true, 0, 0)); ui.deliverAck(0);
        return ui;
    }

    static Side openSide(IWorkbenchHolder holder, boolean isClient) {
        List<ItemStack> dropped = new ArrayList<>();
        EntityPlayer player = createPlayer(isClient, dropped);
        PanelSyncManager probe = new PanelSyncManager(new ModularSyncManager(isClient), true);
        WorkbenchUI.createInventoryPage(holder, probe);
        var sync = (InventoryViewSyncHandler) probe.findSyncHandlerNullable("inventory_view", 0);
        var search = (StringSyncValue) probe.findSyncHandlerNullable("inventory_search", 0);
        InventoryViewHandler view = sync.getViewHandler();
        ModularSyncManager msm = new ModularSyncManager(isClient);
        PanelSyncManager psm = new PanelSyncManager(msm, true);
        SlotGroup vg = new SlotGroup("connected_inventory", 8, 100, true);
        SlotGroup pg = new SlotGroup("player_inventory", 9, 0, true);
        psm.registerSlotGroup(vg); psm.registerSlotGroup(pg); psm.syncValue("inventory_view", sync);
        AtomicInteger forceSyncs = new AtomicInteger(); List<Integer> forced = new ArrayList<>();
        for (int i = 0; i < 48; i++) {
            int idx = i;
            var slot = (InventoryViewSlot) new InventoryViewSlot(view, i).slotGroup(vg);
            psm.syncValue("vslot_" + i, new ItemSlotSH(slot) {
                @Override public void forceSyncItem() { forceSyncs.incrementAndGet(); forced.add(idx); super.forceSyncItem(); }
            });
        }
        PlayerMainInvWrapper inv = new PlayerMainInvWrapper(player.inventory);
        for (int i = 0; i < 36; i++) psm.syncValue("pslot_" + i, new ItemSlotSH(new ModularSlot(inv, i).slotGroup(pg)));
        List<Packet<?>> packets = new ArrayList<>();
        TestContainer container = new TestContainer(player, isClient ? null : packets);
        container.construct(player, msm, new UISettings(), "main", null); msm.onOpen();
        return new Side(player, dropped, packets, container, msm, view, sync, search, forced, forceSyncs);
    }

    private static EntityPlayer createPlayer(boolean remote, List<ItemStack> dropped) {
        if (!remote) return ItemHandlerTestSupport.createMinimalPlayer(dropped);
        EntityPlayer base = ItemHandlerTestSupport.createMinimalPlayer();
        World w = new World(null, base.world.getWorldInfo(), base.world.provider, base.world.profiler, true) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        };
        return new EntityPlayer(w, new GameProfile(UUID.randomUUID(), "client")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
            @Override public EntityItem dropItem(@NotNull ItemStack s, boolean u) { if (!s.isEmpty()) dropped.add(s.copy()); return null; }
        };
    }

    static void dragSlots(Side s, int... ids) {
        s.container.slotClick(-999, 0, ClickType.QUICK_CRAFT, s.player);
        for (int id : ids) s.container.slotClick(id, 1, ClickType.QUICK_CRAFT, s.player);
        s.container.slotClick(-999, 2, ClickType.QUICK_CRAFT, s.player);
    }

    static int countDropped(Side s, Item item) { int n = 0; for (ItemStack x : s.dropped) if (x.getItem() == item) n += x.getCount(); return n; }

    static final class Side {
        final EntityPlayer player; final List<ItemStack> dropped; final List<Packet<?>> packets;
        final WorkbenchContainer container; final ModularSyncManager msm; final InventoryViewHandler view;
        final InventoryViewSyncHandler sync; final StringSyncValue search;
        final List<Integer> forcedSlots; final AtomicInteger forceSyncs;
        Side(EntityPlayer p, List<ItemStack> d, List<Packet<?>> pkts, WorkbenchContainer c, ModularSyncManager m,
             InventoryViewHandler v, InventoryViewSyncHandler s, StringSyncValue sr, List<Integer> fs, AtomicInteger fc) {
            player = p; dropped = d; packets = pkts; container = c; msm = m; view = v; sync = s; search = sr; forcedSlots = fs; forceSyncs = fc;
        }
        void close() { msm.onClose(); msm.dispose(); }
    }

    static final class ServerReply {
        final int backing, rows, scroll, rev, ackReq; final int[] mapping; final boolean viewChanged; final Set<Integer> forced; final ItemStack[] stacks;
        ServerReply(int b, int r, int sc, int[] m, boolean vc, Set<Integer> f, ItemStack[] st, int rv, int ack) {
            backing = b; rows = r; scroll = sc; mapping = m; viewChanged = vc; forced = f; stacks = st; rev = rv; ackReq = ack;
        }
    }

    static final class DualUi {
        final IWorkbenchHolder serverHolder, clientHolder; final Side server, client;
        int lastBacking = -1, lastRows = -1, lastScroll = -1; int[] lastMap = new int[0]; final ItemStack[] lastSent = new ItemStack[48];
        DualUi(IWorkbenchHolder sh, IWorkbenchHolder ch, Side s, Side c) {
            serverHolder = sh; clientHolder = ch; server = s; client = c; Arrays.fill(lastSent, ItemStack.EMPTY);
        }
        void deliverScroll(int row, int reqSeq) {
            PacketBuffer b = new PacketBuffer(Unpooled.buffer());
            try { b.writeVarInt(row); b.writeVarInt(reqSeq); server.sync.readOnServer(1, b); } finally { b.release(); }
        }
        void deliverSearch(int reqSeq, String text) {
            PacketBuffer b = new PacketBuffer(Unpooled.buffer());
            try { b.writeVarInt(reqSeq); b.writeString(text); server.sync.readOnServer(3, b); } finally { b.release(); }
            server.search.setStringValue(text, true, false);
        }
        ServerReply captureReply(boolean init, int rev, int ackReq) {
            server.forcedSlots.clear(); server.forceSyncs.set(0); server.container.detectAndSendChanges();
            int b = server.view.getBackingSlotCount(), r = (server.view.getTotalFilteredSlots() + 7) / 8, sc = server.view.getScrollRow();
            int[] map = server.view.copySlotMapping(); Set<Integer> f = new HashSet<>(server.forcedSlots);
            boolean vc = init || !f.isEmpty() || b != lastBacking || r != lastRows || sc != lastScroll || !Arrays.equals(map, lastMap);
            if (vc) { lastBacking = b; lastRows = r; lastScroll = sc; lastMap = map; }
            ItemStack[] st = new ItemStack[48];
            for (int i = 0; i < 48; i++) { ItemStack c = server.view.getStackInSlot(i); st[i] = c.isEmpty() ? ItemStack.EMPTY : c.copy(); }
            return new ServerReply(b, r, sc, map, vc, f, st, rev, ackReq);
        }
        void deliverReply(ServerReply r) {
            if (r.viewChanged) WorkbenchClientSyncTestSupport.deliverSyncView(client.sync, r.backing, r.rows, r.scroll, r.mapping);
            for (int i = 0; i < 48; i++) if (r.forced.contains(i) || !ItemStack.areItemStacksEqual(r.stacks[i], lastSent[i])) {
                lastSent[i] = r.stacks[i].copy(); if (client.view.getBackingSlot(i) >= 0) client.view.setStackInSlot(i, lastSent[i].copy());
            }
            PacketBuffer b = new PacketBuffer(Unpooled.buffer());
            try { b.writeVarInt(r.rev); b.writeVarInt(r.ackReq); client.sync.readOnClient(4, b); } finally { b.release(); }
        }
        void deliverAck(int rev) { PacketBuffer b = new PacketBuffer(Unpooled.buffer()); try { b.writeVarInt(rev); server.sync.readOnServer(5, b); } finally { b.release(); } }
        void close() { client.close(); server.close(); }
    }

    private static final class TestContainer extends WorkbenchContainer implements ContainerAccessor {
        private final EntityPlayer owner; private final @Nullable List<Packet<?>> packets; private int dragEvent;
        TestContainer(EntityPlayer o, @Nullable List<Packet<?>> pkts) { owner = o; packets = pkts; }
        @Override public int getDragEvent() { return dragEvent; }
        @Override protected void resetDrag() { super.resetDrag(); dragEvent = 0; }
        @Override protected Slot findPlayerSlot(EntityPlayer p, int i) { return findExternalPlayerSlot(p, i); }
        @Override boolean canSendSyncPackets(@Nullable EntityPlayer p) { return packets != null && p == owner && !p.world.isRemote; }
        @Override void sendSlotPacket(@NotNull EntityPlayer p, int w, int id, @NotNull ItemStack s) { if (canSendSyncPackets(p)) packets.add(new SPacketSetSlot(w, id, s)); }
        @Override void sendAllContentsPacket(@NotNull EntityPlayer p) {
            if (canSendSyncPackets(p)) { packets.add(new SPacketWindowItems(windowId, getInventory())); packets.add(new SPacketSetSlot(-1, -1, p.inventory.getItemStack())); }
        }
        @Override ItemStack delegateSlotClick(int id, int drag, @NotNull ClickType t, @NotNull EntityPlayer p) {
            if (t == ClickType.QUICK_MOVE && (drag == 0 || drag == 1) && dragEvent == 0 && id >= 0) {
                Slot s = getSlot(id); if (!s.canTakeStack(p)) return ItemStack.EMPTY;
                ItemStack m = handleQuickMove(p, id, s); detectAndSendChanges(); return m;
            }
            return super.delegateSlotClick(id, drag, t, p);
        }
        @Override public @NotNull ItemStack slotClick(int id, int drag, @NotNull ClickType t, @NotNull EntityPlayer p) {
            if (t == ClickType.QUICK_CRAFT && Container.getDragEvent(drag) == 0 && !p.inventory.getItemStack().isEmpty()) dragEvent = 1;
            return super.slotClick(id, drag, t, p);
        }
    }
}
