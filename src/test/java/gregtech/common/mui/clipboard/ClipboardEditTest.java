package gregtech.common.mui.clipboard;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipboardEditTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void blurIsCommittedBeforeTurnAndCannotOverwriteTheNextPage() {
        ItemStack stack = new ItemStack(Items.PAPER);
        Consumer<PacketBuffer> blur = buf -> ClipboardEdit.write(buf, 0, 0, 8, "before turn", 0);
        assertTrue(apply(stack, 0, blur));
        assertFalse(apply(stack, 1, blur));
        assertTrue(apply(stack, 1, buf -> ClipboardEdit.write(buf, 0, 1, ClipboardEdit.TURN, null, 10)));
        assertFalse(apply(stack, 2, buf -> ClipboardEdit.write(buf, 0, 2, 8, "late", 0)));
        assertEquals("", ClipboardData.page(stack).task(7));
        assertTrue(apply(stack, 2, buf -> ClipboardEdit.write(buf, 10, 2, ClipboardEdit.TURN, null, -10)));
        assertEquals("before turn", ClipboardData.page(stack).task(7));
        assertFalse(apply(stack, 3, buf -> ClipboardEdit.write(buf, 0, 0, 8, "stale revision", 0)));
    }

    @Test
    void reverseCycleWrapsAndAConcurrentWriterInvalidatesTheDisplayedSnapshot() {
        ItemStack stack = new ItemStack(Items.PAPER);
        int last = ClipboardEdit.CHECK + 7;
        assertTrue(apply(stack, 0, buf -> ClipboardEdit.write(buf, 0, 0, last, null, -1)));
        assertEquals(3, ClipboardData.page(stack).button(7));
        assertTrue(apply(stack, 1, buf -> ClipboardEdit.write(buf, 0, 1, last, null, 1)));
        assertEquals(0, ClipboardData.page(stack).button(7));
        assertFalse(apply(stack, 2, buf -> {
            ClipboardData.setTitle(stack, 0, "newer");
            ClipboardEdit.write(buf, 0, 2, 0, "older", 0);
        }));
        assertEquals("newer", ClipboardData.page(stack).title());
    }

    @Test
    void malformedAndTrailingValuesCannotPartiallyApply() {
        ItemStack stack = new ItemStack(Items.PAPER);
        assertFalse(apply(stack, 0, buf -> buf.writeByte(0)));
        assertFalse(apply(stack, 0, buf -> ClipboardEdit.write(buf, 0, 0, 0, null, -1)));
        assertFalse(apply(stack, 0, buf -> ClipboardEdit.write(buf, 0, 0, 1, "abcdefghijklmnopqrstuvwx", 0)));
        assertFalse(apply(stack, 0, buf -> ClipboardEdit.write(buf, 0, 0, 255, null, 1)));
        assertFalse(apply(stack, 0, buf -> ClipboardEdit.write(buf, 0, 0, ClipboardEdit.CHECK, null, 2)));
        assertFalse(apply(stack, 0, buf -> {
            ClipboardEdit.write(buf, 0, 0, ClipboardEdit.TURN, null, 1);
            buf.writeByte(0);
        }));
        assertFalse(stack.hasTagCompound());
    }

    private static boolean apply(ItemStack stack, long revision, Consumer<PacketBuffer> writer) {
        ClipboardData.Page before = ClipboardData.page(stack);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            writer.accept(buf);
            return ClipboardEdit.apply(stack, before, revision, buf);
        } finally {
            buf.release();
        }
    }
}
