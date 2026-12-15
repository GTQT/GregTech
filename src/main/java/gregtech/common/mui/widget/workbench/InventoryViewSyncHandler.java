package gregtech.common.mui.widget.workbench;

import net.minecraft.inventory.Slot;
import net.minecraft.network.PacketBuffer;

import com.cleanroommc.modularui.api.IPacketWriter;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.value.sync.ItemSlotSH;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

/**
 * 库存虚拟滚动视图的同步器。
 * <p>
 * 职责：
 * <ul>
 *   <li>客户端→服务端：滚动行变更</li>
 *   <li>服务端→客户端：总行数同步（用于客户端滚动条计算）</li>
 * </ul>
 * <p>
 * 搜索文本同步由 {@link com.cleanroommc.modularui.value.sync.StringSyncValue} 处理。
 * slot 内容同步由 {@link com.cleanroommc.modularui.widgets.slot.ModularSlot} 的
 * Minecraft Container 机制自动处理。
 */
public class InventoryViewSyncHandler extends SyncHandler {

    // ==================== 协议 ID ====================
    /** 客户端→服务端：滚动行变更 */
    private static final int SCROLL_ROW = 1;
    private static final int SYNC_VIEW = 2;
    private static final int SEARCH_TEXT = 3;
    private static final int SYNC_VIEW_COMPLETE = 4;
    private static final int ACK_VIEW = 5;
    private static final int MAX_SEARCH_LENGTH = 64;

    private final InventoryViewHandler viewHandler;
    private final int columns;
    private final int viewportSize;
    @Nullable
    private final IntConsumer clientBackingResizer;
    @Nullable
    private final Runnable onClientViewportOpen;
    @Nullable
    private final Runnable onClientViewportClose;
    private boolean clientViewportRegistered = false;
    @Nullable
    private BiConsumer<Integer, PacketBuffer> outboundPacketObserver;

    // ==================== 服务端变化检测缓存 ====================
    private int lastSyncedBackingSlots = -1;
    /** 上一次同步的总行数 */
    private int lastSyncedTotalRows = -1;
    private int lastSyncedScrollRow = -1;
    private int[] lastSyncedSlotMapping = new int[0];
    private int serverViewRevision = 0;
    private int serverAckedRevision = 0;
    private int lastSentViewRevision = 0;
    private int serverLatestReqSeq = 0;
    private boolean serverAckDirty = false;
    private boolean clientAckProtocolActive = false;
    @Nullable
    private String pendingStringSyncDedupe = null;

    // ==================== 客户端状态 ====================
    /** 客户端缓存的总行数 */
    private int clientTotalRows = 0;
    /** 客户端当前滚动行 */
    private int clientScrollRow = 0;
    private int clientSentReqSeq = 0;
    private int clientAckedReqSeq = 0;
    private boolean readingServerSearchEcho = false;

    public InventoryViewSyncHandler(InventoryViewHandler viewHandler, int viewportSize, int columns) {
        this(viewHandler, viewportSize, columns, null);
    }

    public InventoryViewSyncHandler(InventoryViewHandler viewHandler, int viewportSize, int columns,
                                    @Nullable IntConsumer clientBackingResizer) {
        this(viewHandler, viewportSize, columns, clientBackingResizer, null, null);
    }

    public InventoryViewSyncHandler(InventoryViewHandler viewHandler, int viewportSize, int columns,
                                    @Nullable IntConsumer clientBackingResizer,
                                    @Nullable Runnable onClientViewportOpen,
                                    @Nullable Runnable onClientViewportClose) {
        this.viewHandler = viewHandler;
        this.viewportSize = viewportSize;
        this.columns = columns;
        this.clientBackingResizer = clientBackingResizer;
        this.onClientViewportOpen = onClientViewportOpen;
        this.onClientViewportClose = onClientViewportClose;
    }

    @Override
    public void init(String key, PanelSyncManager syncManager) {
        super.init(key, syncManager);
        if (syncManager != null && syncManager.isClient() && !clientViewportRegistered &&
                onClientViewportOpen != null) {
            clientViewportRegistered = true;
            onClientViewportOpen.run();
        }
    }

    @Override
    public void dispose() {
        viewHandler.setInteractionLocked(false);
        if (clientViewportRegistered && onClientViewportClose != null) {
            clientViewportRegistered = false;
            onClientViewportClose.run();
        }
        super.dispose();
    }

    @Override
    public void detectAndSendChanges(boolean init) {
        // init=true（GUI 首次打开）时强制重建（包括排序）
        boolean structureChanged = init
                ? viewHandler.forceRebuild()
                : viewHandler.refreshFilterIfChanged();
        int backingSlots = viewHandler.getBackingSlotCount();
        int totalFiltered = viewHandler.getTotalFilteredSlots();
        int totalRows = (totalFiltered + columns - 1) / columns;
        int scrollRow = viewHandler.getScrollRow();
        int[] slotMapping = viewHandler.copySlotMapping();
        boolean backingSizeChanged = backingSlots != lastSyncedBackingSlots;
        boolean mappingChanged = !Arrays.equals(slotMapping, lastSyncedSlotMapping);
        boolean viewChanged = init || structureChanged || backingSizeChanged || totalRows != lastSyncedTotalRows
                || scrollRow != lastSyncedScrollRow || mappingChanged;
        if (viewChanged) {
            if (!init && clientAckProtocolActive && (structureChanged || backingSizeChanged || mappingChanged)
                    && serverViewRevision <= lastSentViewRevision) {
                serverViewRevision++;
                updateServerInteractionLock();
            }
            lastSyncedBackingSlots = backingSlots;
            lastSyncedTotalRows = totalRows;
            lastSyncedScrollRow = scrollRow;
            lastSyncedSlotMapping = slotMapping;
            sendPacketToClient(SYNC_VIEW, buf -> writeSyncView(buf, backingSlots, totalRows, scrollRow, slotMapping));
            if (structureChanged || backingSizeChanged || mappingChanged) {
                forceSyncViewportSlots();
            }
        }
        if (init || viewChanged || serverAckDirty) {
            int rev = serverViewRevision;
            int ackReq = serverLatestReqSeq;
            lastSentViewRevision = rev;
            serverAckDirty = false;
            sendPacketToClient(SYNC_VIEW_COMPLETE, buf -> writeSyncViewComplete(buf, rev, ackReq));
        }
    }

    void writeSyncView(PacketBuffer buf, int backingSlots, int totalRows, int scrollRow, int[] slotMapping) {
        buf.writeVarInt(backingSlots);
        buf.writeVarInt(totalRows);
        buf.writeVarInt(scrollRow);
        for (int slot : slotMapping) {
            buf.writeVarInt(slot);
        }
    }

    void writeSyncViewComplete(PacketBuffer buf, int viewRev, int ackReqSeq) {
        buf.writeVarInt(viewRev);
        buf.writeVarInt(ackReqSeq);
    }

    void writeAckView(PacketBuffer buf, int viewRev) {
        buf.writeVarInt(viewRev);
    }

    void writeScrollRow(PacketBuffer buf, int row, int reqSeq) {
        buf.writeVarInt(row);
        buf.writeVarInt(reqSeq);
    }

    void writeSearchText(PacketBuffer buf, int reqSeq, String text) {
        buf.writeVarInt(reqSeq);
        buf.writeString(text);
    }

    void setOutboundPacketObserver(@Nullable BiConsumer<Integer, PacketBuffer> observer) {
        this.outboundPacketObserver = observer;
    }

    int getClientSentRequestSeq() {
        return clientSentReqSeq;
    }

    int getServerViewRevision() {
        return serverViewRevision;
    }

    int getServerLatestRequestSeq() {
        return serverLatestReqSeq;
    }

    private void sendPacketToClient(int id, IPacketWriter writer) {
        notifyObserver(id, writer);
        syncToClient(id, writer);
    }

    private void sendPacketToServer(int id, IPacketWriter writer) {
        notifyObserver(id, writer);
        syncToServer(id, writer);
    }

    private void notifyObserver(int id, IPacketWriter writer) {
        if (outboundPacketObserver == null) {
            return;
        }
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            writer.write(buf);
            outboundPacketObserver.accept(id, buf);
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            buf.release();
        }
    }

    private void forceSyncViewportSlots() {
        if (!isValid() || getSyncManager().isClient()) {
            return;
        }
        ModularContainer container = getSyncManager().getContainer();
        if (container == null) {
            return;
        }
        for (Slot slot : container.inventorySlots) {
            if (slot instanceof InventoryViewSlot viewSlot
                    && viewSlot.getItemHandler() == this.viewHandler
                    && viewSlot.isInitialized()
                    && this.viewHandler.getBackingSlot(viewSlot.getSlotIndex()) >= 0) {
                ItemSlotSH slotSync = viewSlot.getSyncHandler();
                if (slotSync.isValid()) {
                    slotSync.forceSyncItem();
                }
            }
        }
    }

    @Override
    public void readOnServer(int id, PacketBuffer buf) {
        if (id == SCROLL_ROW) {
            int row = buf.readVarInt();
            boolean hasReqSeq = buf.isReadable();
            int reqSeq = hasReqSeq ? buf.readVarInt() : 0;
            if (hasReqSeq && reqSeq > 0) {
                clientAckProtocolActive = true;
                if (reqSeq > serverLatestReqSeq) {
                    serverLatestReqSeq = reqSeq;
                }
                serverAckDirty = true;
            }
            int[] beforeMapping = viewHandler.copySlotMapping();
            viewHandler.setScrollRow(row);
            if ((hasReqSeq && reqSeq > 0)
                    || (clientAckProtocolActive && !Arrays.equals(beforeMapping, viewHandler.copySlotMapping()))) {
                serverViewRevision++;
                updateServerInteractionLock();
            }
        } else if (id == SEARCH_TEXT) {
            int reqSeq = buf.readVarInt();
            String text = buf.readString(MAX_SEARCH_LENGTH);
            applyServerSearchText(text, reqSeq);
        } else if (id == ACK_VIEW) {
            int viewRev = buf.readVarInt();
            clientAckProtocolActive = true;
            serverAckedRevision = Math.max(serverAckedRevision, viewRev);
            updateServerInteractionLock();
        }
    }

    @Override
    public void readOnClient(int id, PacketBuffer buf) {
        if (id == SYNC_VIEW) {
            int backingSlots = buf.readVarInt();
            if (clientBackingResizer != null) {
                clientBackingResizer.accept(backingSlots);
            }
            clientTotalRows = buf.readVarInt();
            clientScrollRow = buf.readVarInt();
            int[] slotMapping = new int[viewportSize];
            for (int i = 0; i < viewportSize; i++) {
                slotMapping[i] = buf.readVarInt();
            }
            viewHandler.setSlotMapping(slotMapping);
        } else if (id == SYNC_VIEW_COMPLETE) {
            int viewRev = buf.readVarInt();
            int ackReqSeq = buf.readVarInt();
            clientAckedReqSeq = Math.max(clientAckedReqSeq, ackReqSeq);
            viewHandler.setInteractionLocked(clientAckedReqSeq < clientSentReqSeq);
            if (isValid()) {
                sendPacketToServer(ACK_VIEW, out -> writeAckView(out, viewRev));
            }
        }
    }

    private int beginClientViewRequest() {
        clientSentReqSeq++;
        viewHandler.setInteractionLocked(clientAckedReqSeq < clientSentReqSeq);
        return clientSentReqSeq;
    }

    private void updateServerInteractionLock() {
        viewHandler.setInteractionLocked(serverAckedRevision < serverViewRevision);
    }

    private static String clampSearchText(@Nullable String text) {
        if (text == null) {
            return "";
        }
        return text.length() > MAX_SEARCH_LENGTH ? text.substring(0, MAX_SEARCH_LENGTH) : text;
    }

    private static String normalizeSearchText(@Nullable String text) {
        return text == null ? "" : text.toLowerCase();
    }

    private void applyServerSearchText(@Nullable String text, int reqSeq) {
        String normalized = normalizeSearchText(clampSearchText(text));
        if (reqSeq > 0) {
            clientAckProtocolActive = true;
            serverLatestReqSeq = Math.max(serverLatestReqSeq, reqSeq);
            serverAckDirty = true;
            pendingStringSyncDedupe = normalized;
        }
        int[] beforeMapping = viewHandler.copySlotMapping();
        viewHandler.setSearchText(normalized);
        if (reqSeq > 0 || (clientAckProtocolActive && !Arrays.equals(beforeMapping, viewHandler.copySlotMapping()))) {
            serverViewRevision++;
            updateServerInteractionLock();
        }
    }

    void beginServerSearchEcho() {
        readingServerSearchEcho = true;
    }

    void endServerSearchEcho() {
        readingServerSearchEcho = false;
    }

    void onClientSearchChanged(@Nullable String text) {
        String raw = clampSearchText(text);
        String normalized = normalizeSearchText(raw);
        if (readingServerSearchEcho) {
            viewHandler.setClientSearchText(normalized);
            return;
        }
        if (normalized.isEmpty() && viewHandler.getSearchText().isEmpty()) {
            return;
        }
        viewHandler.setClientSearchText(normalized);
        int reqSeq = beginClientViewRequest();
        sendPacketToServer(SEARCH_TEXT, buf -> writeSearchText(buf, reqSeq, raw));
    }

    void onServerSearchChanged(@Nullable String text) {
        String normalized = normalizeSearchText(clampSearchText(text));
        if (normalized.equals(pendingStringSyncDedupe)) {
            pendingStringSyncDedupe = null;
            return;
        }
        if (normalized.isEmpty() && viewHandler.getSearchText().isEmpty()) {
            return;
        }
        applyServerSearchText(normalized, 0);
    }

    // ==================== 客户端操作方法 ====================

    /**
     * 客户端发送滚动行到服务端，并同时更新客户端本地 viewHandler 映射。
     */
    public void sendScrollRow(int row) {
        this.clientScrollRow = row;
        int reqSeq = beginClientViewRequest();
        sendPacketToServer(SCROLL_ROW, buf -> writeScrollRow(buf, row, reqSeq));
    }

    /**
     * 获取客户端缓存的总行数。
     */
    public int getClientTotalRows() {
        return clientTotalRows;
    }

    /**
     * 获取客户端当前滚动行。
     */
    public int getClientScrollRow() {
        return clientScrollRow;
    }

    /**
     * 获取 viewport 行数。
     */
    public int getViewportRows() {
        return viewportSize / columns;
    }

    public InventoryViewHandler getViewHandler() {
        return viewHandler;
    }
}
