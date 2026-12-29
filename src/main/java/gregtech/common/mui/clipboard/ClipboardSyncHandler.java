package gregtech.common.mui.clipboard;

import gregtech.common.items.behaviors.ItemBehaviorMath;
import gregtech.common.metatileentities.MetaTileEntityClipboard;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import org.jetbrains.annotations.Nullable;

final class ClipboardSyncHandler extends SyncHandler {

    private static final int EDIT = 0;
    private static final int SNAPSHOT = 1;
    private final ItemStack stack;
    private final MetaTileEntityClipboard placed;
    private final String[] draft = new String[ClipboardData.TASK_COUNT + 1];
    private ClipboardData.Page page;
    private short buttons;
    private long revision;
    private long placedRevision;
    private boolean ready;
    private boolean turning;
    private Runnable resetFields;

    ClipboardSyncHandler(ItemStack stack, @Nullable MetaTileEntityClipboard placed) {
        this.stack = stack;
        this.placed = placed;
        this.placedRevision = placed == null ? 0 : placed.clipboardRevision();
        setPage(ClipboardData.page(stack));
    }

    private void setPage(ClipboardData.Page snapshot) {
        page = snapshot;
        buttons = snapshot.buttons();
        draft[0] = snapshot.title();
        for (int i = 0; i < ClipboardData.TASK_COUNT; i++) draft[i + 1] = snapshot.task(i);
    }

    void onReset(Runnable resetFields) {
        this.resetFields = resetFields;
    }

    String text(int field) {
        return draft[field];
    }

    int button(int row) {
        return ItemBehaviorMath.getButtonBits(buttons, row);
    }

    String pageNumber() {
        return (page.index() + 1) + " / " + ClipboardData.MAX_PAGES;
    }

    boolean editable() {
        return ready && !turning && isValid();
    }

    @SideOnly(Side.CLIENT)
    void commit(int field, String text) {
        if (!editable() || draft[field].equals(text)) return;
        int limit = field == 0 ? ClipboardData.TITLE_LIMIT : ClipboardData.TASK_LIMIT;
        if (text.length() > limit) return;
        draft[field] = text;
        send(field, text, 0);
    }

    @SideOnly(Side.CLIENT)
    void cycle(int row, int step) {
        if (!editable()) return;
        buttons = ItemBehaviorMath.setButtonBits(buttons, row, (button(row) + step) & 3);
        send(ClipboardEdit.CHECK + row, null, step);
    }

    @SideOnly(Side.CLIENT)
    void turn(int step) {
        if (!editable()) return;
        if (ItemBehaviorMath.clampPage(page.index(), step, ClipboardData.MAX_PAGES) == page.index()) return;
        turning = true;
        send(ClipboardEdit.TURN, null, step);
    }

    @SideOnly(Side.CLIENT)
    private void send(int field, @Nullable String text, int step) {
        int displayedPage = page.index();
        long expectedRevision = revision++;
        syncToServer(EDIT, buf -> ClipboardEdit.write(buf, displayedPage, expectedRevision, field, text, step));
    }

    @Override
    public void readOnClient(int id, PacketBuffer buf) {
        if (id != SNAPSHOT) return;
        long incoming = buf.readLong();
        int index = buf.readUnsignedByte();
        short states = buf.readShort();
        String title = buf.readString(ClipboardData.TITLE_LIMIT);
        String[] tasks = new String[ClipboardData.TASK_COUNT];
        for (int i = 0; i < tasks.length; i++) tasks[i] = buf.readString(ClipboardData.TASK_LIMIT);
        if (incoming < revision || index >= ClipboardData.MAX_PAGES || buf.isReadable()) return;

        boolean reset = !ready || turning || incoming != revision || index != page.index();
        ready = false;
        setPage(new ClipboardData.Page(index, title, tasks, states));
        revision = incoming;
        if (reset) resetFields.run();
        turning = false;
        ready = true;
    }

    @Override
    public void detectAndSendChanges(boolean init) {
        if (init) {
            publish();
        } else if (placed != null && placedRevision != placed.clipboardRevision()) {
            invalidateDraft();
        }
    }

    @Override
    public void readOnServer(int id, PacketBuffer buf) {
        if (id != EDIT || !isValid()) return;
        PanelSyncManager manager = getSyncManager();
        EntityPlayer player = manager.getPlayer();
        if (manager.isClient() || player == null || player.openContainer != manager.getContainer() ||
                !manager.getContainer().canInteractWith(player)) return;

        if ((placed != null && placedRevision != placed.clipboardRevision()) ||
                !ClipboardEdit.apply(stack, page, revision, buf)) {
            invalidateDraft();
            return;
        }
        if (placed == null) player.inventory.markDirty();
        else placed.clipboardChanged();
        revision++;
        publish();
    }

    private void invalidateDraft() {
        // Queued edits from the old view must never catch up after a concurrent change.
        revision += 1L << 32;
        publish();
    }

    private void publish() {
        page = ClipboardData.page(stack);
        if (placed != null) placedRevision = placed.clipboardRevision();
        syncToClient(SNAPSHOT, buf -> {
            buf.writeLong(revision);
            buf.writeByte(page.index());
            buf.writeShort(page.buttons());
            buf.writeString(page.title());
            for (int i = 0; i < ClipboardData.TASK_COUNT; i++) buf.writeString(page.task(i));
        });
    }
}
