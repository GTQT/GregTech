package gregtech.common.mui.clipboard;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.Nullable;

final class ClipboardEdit {

    static final int CHECK = ClipboardData.TASK_COUNT + 1;
    static final int TURN = CHECK + ClipboardData.TASK_COUNT;
    private static final int HEADER_BYTES = 1 + Long.BYTES + 1;

    private ClipboardEdit() {}

    static void write(PacketBuffer buf, int displayedPage, long revision, int field, @Nullable String text, int step) {
        buf.writeByte(displayedPage);
        buf.writeLong(revision);
        buf.writeByte(field);
        if (text != null) buf.writeString(text);
        else buf.writeByte(step);
    }

    static boolean apply(ItemStack stack, ClipboardData.Page page, long revision, PacketBuffer buf) {
        int size = buf.readableBytes() - HEADER_BYTES;
        if (size < 1 || size > 1 + ClipboardData.TITLE_LIMIT * 4) return false;
        if (buf.readUnsignedByte() != page.index() || buf.readLong() != revision ||
                !page.equals(ClipboardData.page(stack))) return false;
        int field = buf.readUnsignedByte();
        int index = page.index();
        if (field < CHECK) {
            // Every valid string here has a one-byte UTF-8 length prefix.
            if (buf.getUnsignedByte(buf.readerIndex()) != size - 1) return false;
            String value;
            try {
                value = buf.readString(field == 0 ? ClipboardData.TITLE_LIMIT : ClipboardData.TASK_LIMIT);
            } catch (DecoderException | IndexOutOfBoundsException ex) {
                return false;
            }
            if (buf.isReadable() || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) return false;
            return field == 0 ? ClipboardData.setTitle(stack, index, value) :
                    ClipboardData.setTask(stack, index, field - 1, value);
        }
        if (buf.readableBytes() != 1 || field > TURN) return false;
        int step = buf.readByte();
        if (field == TURN) return ClipboardData.changePage(stack, index, step);
        if (step != -1 && step != 1) return false;
        int row = field - CHECK;
        return ClipboardData.setButton(stack, index, row, (page.button(row) + step) & 3);
    }
}
