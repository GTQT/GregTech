package gregtech.common.covers.ender;

import gregtech.api.util.FluidStackHashStrategy;
import gregtech.api.util.GTLog;
import gregtech.api.util.NetworkUtil;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.api.util.virtualregistry.entries.VirtualTank;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.value.StringValue;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

final class EnderSelectorSyncHandler<T extends VirtualEntry> extends SyncHandler {

    static final int PAGE_SIZE = 4;

    private static final int C2S_SET_PAGE = 1;
    private static final int C2S_SELECT_CHANNEL = 2;
    private static final int C2S_DELETE_CHANNEL = 3;
    private static final int C2S_EDIT_DESCRIPTION = 4;

    private static final int S2C_PAGE_SNAPSHOT = 10;
    private static final int S2C_EDIT_RESULT = 11;
    private static final int S2C_DELETE_RESULT = 12;

    static final byte PREVIEW_EMPTY = 0;
    static final byte PREVIEW_ITEM = 1;
    static final byte PREVIEW_FLUID = 2;

    private final CoverAbstractEnderLink<T> cover;
    private final EntryTypes<T> type;
    private final @Nullable UUID viewerUuid;

    // Server tracking & sorted list cache
    private int serverPage;
    private boolean forceRefresh;
    private long lastMetadataRev = -1L;
    private long lastContentRev = -1L;
    private boolean lastPrivate;
    private @Nullable UUID lastOwner;
    private int lastCoverColor = VirtualEntry.DEFAULT_COLOR_INT;
    private boolean lastCanEdit;
    private boolean lastCorrupted;
    private @Nullable PageSnapshot lastSentSnapshot;

    private long cachedListMetadataRev = -1L;
    private boolean cachedListPrivate;
    private @Nullable UUID cachedListOwner;
    private List<String> cachedNames = Collections.emptyList();
    private List<T> cachedEntries = Collections.emptyList();

    // Client display & inline edit state
    private PageSnapshot clientSnapshot = PageSnapshot.empty();
    private boolean editing;
    private long editingEntryId;
    private String editingName = "";
    private int editingColor = VirtualEntry.DEFAULT_COLOR_INT;
    private int editingBaseRevision;
    private final StringValue draftValue = new StringValue("");
    private @Nullable String statusLangKey;
    private @Nullable String statusArg;
    private boolean statusIsError;

    EnderSelectorSyncHandler(CoverAbstractEnderLink<T> cover, EntryTypes<T> type, @Nullable UUID viewerUuid) {
        this.cover = cover;
        this.type = type;
        this.viewerUuid = viewerUuid;
    }

    @Override
    public void detectAndSendChanges(boolean init) {
        if (getSyncManager().isClient()) return;
        sendPageSnapshotIfNeeded(init);
    }

    private void sendPageSnapshotIfNeeded(boolean force) {
        if (!cover.isAttachedToHost()) {
            PageSnapshot closed = PageSnapshot.empty();
            if (!closed.sameAs(this.lastSentSnapshot)) {
                this.lastSentSnapshot = closed;
                syncToClient(S2C_PAGE_SNAPSHOT, buf -> writePageSnapshot(buf, closed));
            }
            return;
        }

        boolean isPriv = cover.isPrivate();
        UUID owner = cover.getOwner();
        int coverColor = cover.getColor();
        boolean canEdit = cover.canAccess(viewerUuid);
        boolean corrupted = VirtualEnderRegistry.isCorrupted();

        if (isPriv != lastPrivate || !Objects.equals(owner, lastOwner)) {
            serverPage = 0;
            force = true;
        }
        if (canEdit != lastCanEdit || coverColor != lastCoverColor || corrupted != lastCorrupted) {
            force = true;
        }

        long metaRev = VirtualEnderRegistry.getMetadataRevision();
        long contentRev = VirtualEnderRegistry.getContentRevision();
        if (!force && !forceRefresh && lastSentSnapshot != null &&
                metaRev == lastMetadataRev && contentRev == lastContentRev) {
            return;
        }

        PageSnapshot snapshot = computeServerPageSnapshot(serverPage);
        this.serverPage = snapshot.page;
        this.lastPrivate = isPriv;
        this.lastOwner = owner;
        this.lastCoverColor = coverColor;
        this.lastCanEdit = canEdit;
        this.lastCorrupted = corrupted;
        this.lastMetadataRev = metaRev;
        this.lastContentRev = contentRev;
        this.forceRefresh = false;

        if (force || !snapshot.sameAs(this.lastSentSnapshot)) {
            this.lastSentSnapshot = snapshot;
            syncToClient(S2C_PAGE_SNAPSHOT, buf -> writePageSnapshot(buf, snapshot));
        }
    }

    PageSnapshot computeServerPageSnapshot(int requestedPage) {
        boolean corrupted = VirtualEnderRegistry.isCorrupted();
        int coverColor = cover.getColor();
        if (!cover.isAttachedToHost()) {
            return new PageSnapshot(0, 1, 0, coverColor, false, corrupted, Collections.emptyList());
        }

        boolean isPriv = cover.isPrivate();
        boolean canEdit = !corrupted && cover.canAccess(viewerUuid);
        if (corrupted || (isPriv && !canEdit)) {
            return new PageSnapshot(0, 1, 0, coverColor, false, corrupted, Collections.emptyList());
        }

        UUID owner = cover.getOwner();
        long metaRev = VirtualEnderRegistry.getMetadataRevision();
        refreshSortedCacheIfNeeded(owner, isPriv, metaRev);

        int totalEntries = cachedEntries.size();
        int totalPages = Math.max(1, (totalEntries + PAGE_SIZE - 1) / PAGE_SIZE);
        int clampedPage = Math.max(0, Math.min(requestedPage, totalPages - 1));
        int start = clampedPage * PAGE_SIZE;
        int end = Math.min(totalEntries, start + PAGE_SIZE);

        List<RowSnapshot> rows = new ArrayList<>(end - start);
        for (int i = start; i < end; i++) {
            T entry = cachedEntries.get(i);
            String name = cachedNames.get(i);
            if (entry.isInvalidated()) continue;
            boolean canDelete = canEdit && entry.getColor() != coverColor && entry.isEmpty();
            rows.add(buildRowSnapshot(name, entry, canDelete));
        }

        return new PageSnapshot(clampedPage, totalPages, totalEntries, coverColor, canEdit, false, rows);
    }

    private void refreshSortedCacheIfNeeded(@Nullable UUID owner, boolean isPriv, long metaRev) {
        if (cachedListMetadataRev == metaRev && cachedListPrivate == isPriv && Objects.equals(cachedListOwner, owner)) {
            return;
        }
        String prefix = cover.identifier();
        Set<String> sortedNames = VirtualEnderRegistry.getEntryNames(owner, type);
        List<String> names = new ArrayList<>(sortedNames.size());
        List<T> entries = new ArrayList<>(sortedNames.size());
        for (String name : sortedNames) {
            if (!name.startsWith(prefix)) continue;
            T entry = VirtualEnderRegistry.getEntry(owner, type, name);
            if (entry != null && !entry.isInvalidated()) {
                names.add(name);
                entries.add(entry);
            }
        }
        this.cachedNames = names;
        this.cachedEntries = entries;
        this.cachedListMetadataRev = metaRev;
        this.cachedListPrivate = isPriv;
        this.cachedListOwner = owner;
    }

    private static RowSnapshot buildRowSnapshot(String name, VirtualEntry entry, boolean canDelete) {
        if (entry instanceof VirtualChest chest) {
            ItemStack first = chest.getFirstNonEmptyStack();
            int occupied = chest.getOccupiedSlotCount();
            if (!first.isEmpty() && occupied > 0) {
                return new RowSnapshot(entry.getEntryId(), entry.getColor(), name, entry.getDescription(),
                        entry.getDescriptionRevision(), canDelete, PREVIEW_ITEM, first.copy(), occupied, null);
            }
            return new RowSnapshot(entry.getEntryId(), entry.getColor(), name, entry.getDescription(),
                    entry.getDescriptionRevision(), canDelete, PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        }
        if (entry instanceof VirtualTank tank) {
            FluidStack fluid = tank.getFluid();
            if (fluid != null && fluid.amount > 0) {
                return new RowSnapshot(entry.getEntryId(), entry.getColor(), name, entry.getDescription(),
                        entry.getDescriptionRevision(), canDelete, PREVIEW_FLUID, ItemStack.EMPTY, 0, fluid.copy());
            }
            return new RowSnapshot(entry.getEntryId(), entry.getColor(), name, entry.getDescription(),
                    entry.getDescriptionRevision(), canDelete, PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        }
        return new RowSnapshot(entry.getEntryId(), entry.getColor(), name, entry.getDescription(),
                entry.getDescriptionRevision(), canDelete, PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
    }

    @Override
    public void readOnServer(int id, PacketBuffer buf) {
        switch (id) {
            case C2S_SET_PAGE -> {
                this.serverPage = Math.max(0, buf.readInt());
                this.forceRefresh = true;
                sendPageSnapshotIfNeeded(true);
            }
            case C2S_SELECT_CHANNEL -> {
                long entryId = buf.readLong();
                int color = buf.readInt();
                String name = readStringSafe(buf);
                handleSelect(entryId, color, name);
                this.forceRefresh = true;
                sendPageSnapshotIfNeeded(true);
            }
            case C2S_DELETE_CHANNEL -> {
                long entryId = buf.readLong();
                String name = readStringSafe(buf);
                byte status = handleDelete(entryId, name);
                syncToClient(S2C_DELETE_RESULT, out -> out.writeByte(status));
                this.forceRefresh = true;
                sendPageSnapshotIfNeeded(true);
            }
            case C2S_EDIT_DESCRIPTION -> {
                long entryId = buf.readLong();
                String name = readStringSafe(buf);
                int baseRev = buf.readInt();
                String newDesc = readStringSafe(buf);
                VirtualEnderRegistry.DescriptionEditResult res = handleEditDescription(entryId, name, baseRev, newDesc);
                syncToClient(S2C_EDIT_RESULT, out -> {
                    out.writeByte(res.getStatus().ordinal());
                    out.writeLong(entryId);
                    out.writeInt(res.getAuthoritativeRevision());
                    writeStringSafe(out, res.getAuthoritativeDescription());
                });
                this.forceRefresh = true;
                sendPageSnapshotIfNeeded(true);
            }
        }
    }

    boolean handleSelect(long entryId, int color, @Nullable String name) {
        if (!cover.isAttachedToHost() || VirtualEnderRegistry.isCorrupted() || !cover.canAccess(viewerUuid)) {
            return false;
        }
        String expectedName = cover.identifier() + VirtualEntry.formatColor(color);
        if (!expectedName.equals(name)) {
            return false;
        }
        T entry = VirtualEnderRegistry.getEntry(cover.getOwner(), type, expectedName);
        if (entry == null || entry.isInvalidated() || entry.getEntryId() != entryId) {
            return false;
        }
        return cover.applyServerBindingChange(color, cover.isPrivate(), cover.getPlayerUUID(), false);
    }

    byte handleDelete(long entryId, @Nullable String name) {
        if (!cover.isAttachedToHost() || !cover.canAccess(viewerUuid)) return 2;
        if (VirtualEnderRegistry.isCorrupted()) return 1;
        String canonical = VirtualEntry.canonicalizeChannelName(name);
        if (canonical == null || !canonical.startsWith(cover.identifier()) || canonical.equals(cover.createName())) {
            return 1;
        }
        boolean deleted = VirtualEnderRegistry.tryDeleteEntry(cover.getOwner(), type, canonical,
                entry -> entry.getEntryId() == entryId && entry.isEmpty());
        return deleted ? (byte) 0 : (byte) 1;
    }

    VirtualEnderRegistry.DescriptionEditResult handleEditDescription(long entryId, @Nullable String name,
                                                                     int baseRevision, String newDescription) {
        if (!cover.isAttachedToHost() || VirtualEnderRegistry.isCorrupted() || !cover.canAccess(viewerUuid)) {
            return VirtualEnderRegistry.DescriptionEditResult.denied();
        }
        if (name == null || !name.startsWith(cover.identifier())) {
            return VirtualEnderRegistry.DescriptionEditResult.denied();
        }
        return VirtualEnderRegistry.updateDescription(cover.getOwner(), type, name, entryId, baseRevision,
                newDescription);
    }

    @Override
    public void readOnClient(int id, PacketBuffer buf) {
        switch (id) {
            case S2C_PAGE_SNAPSHOT -> applyClientPageSnapshot(readPageSnapshot(buf));
            case S2C_EDIT_RESULT -> {
                int ordinal = buf.readByte() & 0xFF;
                VirtualEnderRegistry.EditStatus[] values = VirtualEnderRegistry.EditStatus.values();
                VirtualEnderRegistry.EditStatus status = ordinal < values.length ? values[ordinal]
                        : VirtualEnderRegistry.EditStatus.INVALID;
                long entryId = buf.readLong();
                int authRev = buf.readInt();
                String authDesc = readStringSafe(buf);
                applyClientEditResult(status, entryId, authRev, authDesc);
            }
            case S2C_DELETE_RESULT -> {
                byte status = buf.readByte();
                if (status == 2) {
                    setStatus("cover.generic.ender.edit_denied", null, true);
                } else if (status == 0) {
                    clearStatus();
                }
            }
        }
    }

    void applyClientPageSnapshot(PageSnapshot snapshot) {
        this.clientSnapshot = snapshot;
        if (!snapshot.canEdit && this.editing) {
            cancelEdit();
        }
        if (snapshot.corrupted) {
            setStatus("cover.generic.ender.corrupted_warning", null, true);
        }
    }

    void applyClientEditResult(VirtualEnderRegistry.EditStatus status, long entryId,
                               int authoritativeRevision, String authoritativeDescription) {
        if (!this.editing || this.editingEntryId != entryId) return;
        switch (status) {
            case UPDATED, UNCHANGED -> {
                cancelEdit();
                clearStatus();
            }
            case CONFLICT -> {
                this.editingBaseRevision = authoritativeRevision;
                setStatus("cover.generic.ender.edit_conflict", authoritativeDescription, true);
            }
            case NOT_FOUND -> {
                cancelEdit();
                setStatus("cover.generic.ender.edit_not_found", null, true);
            }
            case DENIED -> {
                cancelEdit();
                setStatus("cover.generic.ender.edit_denied", null, true);
            }
            case INVALID -> setStatus("cover.generic.ender.edit_invalid", null, true);
        }
    }

    // Client UI helpers
    int getClientPage() {
        return clientSnapshot.page;
    }

    int getClientTotalPages() {
        return clientSnapshot.totalPages;
    }

    boolean isClientCanEdit() {
        return clientSnapshot.canEdit;
    }

    boolean isClientCorrupted() {
        return clientSnapshot.corrupted;
    }

    boolean hasRow(int index) {
        return index >= 0 && index < clientSnapshot.rows.size();
    }

    @Nullable
    RowSnapshot getRow(int index) {
        return hasRow(index) ? clientSnapshot.rows.get(index) : null;
    }

    boolean canDeleteRow(int index) {
        RowSnapshot row = getRow(index);
        return row != null && row.canDelete;
    }

    boolean isEditing() {
        return editing;
    }

    int getEditingColor() {
        return editingColor;
    }

    int getEditingBaseRevision() {
        return editingBaseRevision;
    }

    StringValue getDraftValue() {
        return draftValue;
    }

    @Nullable
    String getStatusLangKey() {
        return statusLangKey;
    }

    @Nullable
    String getStatusArg() {
        return statusArg;
    }

    boolean isStatusError() {
        return statusIsError;
    }

    void requestPageChange(int delta) {
        int next = Math.max(0, Math.min(clientSnapshot.totalPages - 1, clientSnapshot.page + delta));
        if (next != clientSnapshot.page) {
            syncToServer(C2S_SET_PAGE, buf -> buf.writeInt(next));
        }
    }

    void requestSelect(int index) {
        RowSnapshot row = getRow(index);
        if (row == null || !clientSnapshot.canEdit) return;
        syncToServer(C2S_SELECT_CHANNEL, buf -> {
            buf.writeLong(row.entryId);
            buf.writeInt(row.color);
            writeStringSafe(buf, row.name);
        });
    }

    void requestDelete(int index) {
        RowSnapshot row = getRow(index);
        if (row == null || !row.canDelete) return;
        if (editing && editingEntryId == row.entryId) {
            cancelEdit();
        }
        syncToServer(C2S_DELETE_CHANNEL, buf -> {
            buf.writeLong(row.entryId);
            writeStringSafe(buf, row.name);
        });
    }

    void beginEdit(int index) {
        RowSnapshot row = getRow(index);
        if (row == null || !clientSnapshot.canEdit) return;
        this.editing = true;
        this.editingEntryId = row.entryId;
        this.editingName = row.name;
        this.editingColor = row.color;
        this.editingBaseRevision = row.descriptionRevision;
        this.draftValue.setStringValue(row.description);
        clearStatus();
    }

    void submitEdit(@NotNull String rawText) {
        if (!this.editing || !clientSnapshot.canEdit) return;
        this.draftValue.setStringValue(rawText);
        if (!VirtualEntry.isValidDescription(rawText)) {
            setStatus("cover.generic.ender.edit_invalid", null, true);
            return;
        }
        final long id = this.editingEntryId;
        final String name = this.editingName;
        final int baseRev = this.editingBaseRevision;
        syncToServer(C2S_EDIT_DESCRIPTION, buf -> {
            buf.writeLong(id);
            writeStringSafe(buf, name);
            buf.writeInt(baseRev);
            writeStringSafe(buf, rawText);
        });
    }

    void cancelEdit() {
        this.editing = false;
        this.editingEntryId = 0L;
        this.editingName = "";
        this.editingColor = VirtualEntry.DEFAULT_COLOR_INT;
        this.editingBaseRevision = 0;
        this.draftValue.setStringValue("");
    }

    private void setStatus(String langKey, @Nullable String arg, boolean error) {
        this.statusLangKey = langKey;
        this.statusArg = arg;
        this.statusIsError = error;
    }

    private void clearStatus() {
        this.statusLangKey = null;
        this.statusArg = null;
        this.statusIsError = false;
    }

    static void writePageSnapshot(PacketBuffer buf, PageSnapshot snapshot) {
        buf.writeInt(snapshot.page);
        buf.writeInt(snapshot.totalPages);
        buf.writeInt(snapshot.totalEntries);
        buf.writeInt(snapshot.activeColor);
        buf.writeBoolean(snapshot.canEdit);
        buf.writeBoolean(snapshot.corrupted);
        buf.writeVarInt(snapshot.rows.size());
        for (RowSnapshot row : snapshot.rows) {
            buf.writeLong(row.entryId);
            buf.writeInt(row.color);
            writeStringSafe(buf, row.name);
            writeStringSafe(buf, row.description);
            buf.writeInt(row.descriptionRevision);
            buf.writeBoolean(row.canDelete);
            buf.writeByte(row.previewKind);
            if (row.previewKind == PREVIEW_ITEM) {
                NetworkUtil.writeItemStack(buf, row.previewItem);
                buf.writeVarInt(row.occupiedSlots);
            } else if (row.previewKind == PREVIEW_FLUID) {
                writeFluidStack(buf, row.previewFluid);
            }
        }
    }

    static PageSnapshot readPageSnapshot(PacketBuffer buf) {
        int page = buf.readInt();
        int totalPages = Math.max(1, buf.readInt());
        int totalEntries = Math.max(0, buf.readInt());
        int activeColor = buf.readInt();
        boolean canEdit = buf.readBoolean();
        boolean corrupted = buf.readBoolean();
        int count = Math.min(PAGE_SIZE, Math.max(0, buf.readVarInt()));
        List<RowSnapshot> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            long entryId = buf.readLong();
            int color = buf.readInt();
            String name = readStringSafe(buf);
            String desc = readStringSafe(buf);
            int descRev = buf.readInt();
            boolean canDelete = buf.readBoolean();
            byte previewKind = buf.readByte();
            ItemStack item = ItemStack.EMPTY;
            int occupied = 0;
            FluidStack fluid = null;
            if (previewKind == PREVIEW_ITEM) {
                item = NetworkUtil.readItemStack(buf);
                occupied = buf.readVarInt();
            } else if (previewKind == PREVIEW_FLUID) {
                fluid = readFluidStack(buf);
            }
            rows.add(new RowSnapshot(entryId, color, name, desc, descRev, canDelete,
                    previewKind, item, occupied, fluid));
        }
        return new PageSnapshot(page, totalPages, totalEntries, activeColor, canEdit, corrupted, rows);
    }

    private static void writeStringSafe(PacketBuffer buf, @Nullable String value) {
        if (value == null) {
            buf.writeVarInt(32768);
            return;
        }
        if (value.isEmpty()) {
            buf.writeVarInt(0);
            return;
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 32767) {
            byte[] truncated = new byte[32767];
            System.arraycopy(bytes, 0, truncated, 0, 32767);
            GTLog.logger.error("EnderSelectorSyncHandler synced string exceeded 32767 bytes (actual {}); truncating",
                    bytes.length);
            bytes = truncated;
        }
        buf.writeVarInt(bytes.length);
        buf.writeBytes(bytes);
    }

    private static @Nullable String readStringSafe(PacketBuffer buf) {
        int length = buf.readVarInt();
        if (length > 32767) {
            return null;
        }
        if (length < 0 || length > buf.readableBytes()) {
            GTLog.logger.error("EnderSelectorSyncHandler received invalid string length {} (readableBytes={})",
                    length, buf.readableBytes());
            return null;
        }
        if (length == 0) {
            return "";
        }
        int readerIndex = buf.readerIndex();
        String value = buf.toString(readerIndex, length, StandardCharsets.UTF_8);
        buf.readerIndex(readerIndex + length);
        return value;
    }

    private static void writeFluidStack(PacketBuffer buf, @Nullable FluidStack stack) {
        if (stack == null) {
            buf.writeBoolean(true);
            return;
        }
        buf.writeBoolean(false);
        buf.writeCompoundTag(stack.writeToNBT(new NBTTagCompound()));
    }

    private static @Nullable FluidStack readFluidStack(PacketBuffer buf) {
        if (buf.readBoolean()) {
            return null;
        }
        try {
            return FluidStack.loadFluidStackFromNBT(buf.readCompoundTag());
        } catch (IOException e) {
            GTLog.logger.error("EnderSelectorSyncHandler failed reading FluidStack from PacketBuffer", e);
            return null;
        }
    }

    static final class PageSnapshot {

        final int page;
        final int totalPages;
        final int totalEntries;
        final int activeColor;
        final boolean canEdit;
        final boolean corrupted;
        final List<RowSnapshot> rows;

        PageSnapshot(int page, int totalPages, int totalEntries, int activeColor,
                     boolean canEdit, boolean corrupted, List<RowSnapshot> rows) {
            this.page = page;
            this.totalPages = totalPages;
            this.totalEntries = totalEntries;
            this.activeColor = activeColor;
            this.canEdit = canEdit;
            this.corrupted = corrupted;
            this.rows = rows;
        }

        static PageSnapshot empty() {
            return new PageSnapshot(0, 1, 0, VirtualEntry.DEFAULT_COLOR_INT, false, false, Collections.emptyList());
        }

        boolean sameAs(@Nullable PageSnapshot other) {
            if (other == null) return false;
            if (page != other.page || totalPages != other.totalPages || totalEntries != other.totalEntries ||
                    activeColor != other.activeColor || canEdit != other.canEdit || corrupted != other.corrupted ||
                    rows.size() != other.rows.size()) {
                return false;
            }
            for (int i = 0; i < rows.size(); i++) {
                if (!rows.get(i).sameAs(other.rows.get(i))) {
                    return false;
                }
            }
            return true;
        }
    }

    static final class RowSnapshot {

        final long entryId;
        final int color;
        final String name;
        final String description;
        final int descriptionRevision;
        final boolean canDelete;
        final byte previewKind;
        final ItemStack previewItem;
        final int occupiedSlots;
        final @Nullable FluidStack previewFluid;

        RowSnapshot(long entryId, int color, String name, String description, int descriptionRevision,
                    boolean canDelete, byte previewKind, ItemStack previewItem, int occupiedSlots,
                    @Nullable FluidStack previewFluid) {
            this.entryId = entryId;
            this.color = color;
            this.name = name;
            this.description = description;
            this.descriptionRevision = descriptionRevision;
            this.canDelete = canDelete;
            this.previewKind = previewKind;
            this.previewItem = previewItem;
            this.occupiedSlots = occupiedSlots;
            this.previewFluid = previewFluid;
        }

        boolean sameAs(RowSnapshot other) {
            return entryId == other.entryId &&
                    color == other.color &&
                    descriptionRevision == other.descriptionRevision &&
                    canDelete == other.canDelete &&
                    previewKind == other.previewKind &&
                    occupiedSlots == other.occupiedSlots &&
                    Objects.equals(name, other.name) &&
                    Objects.equals(description, other.description) &&
                    ItemStack.areItemStacksEqual(previewItem, other.previewItem) &&
                    FluidStackHashStrategy.comparingAll().equals(previewFluid, other.previewFluid);
        }
    }
}
