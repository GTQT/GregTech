package gregtech.common.covers.ender;

import gregtech.common.covers.ender.EnderSelectorSyncHandler.PageSnapshot;
import gregtech.common.covers.ender.EnderSelectorSyncHandler.RowSnapshot;

import io.netty.buffer.Unpooled;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class EnderSelectorCodecR3GapTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void writeStringSafeTruncatesOverLimit() {
        StringBuilder huge = new StringBuilder(32800);
        for (int i = 0; i < 32800; i++) {
            huge.append('x');
        }
        RowSnapshot row = new RowSnapshot(1L, 0x10, "EFLink#00000010", huge.toString(), 1, true,
                EnderSelectorSyncHandler.PREVIEW_FLUID, ItemStack.EMPTY, 0, null);
        PageSnapshot snap = new PageSnapshot(0, 1, 1, 0x10, true, false, Collections.singletonList(row));

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            EnderSelectorSyncHandler.writePageSnapshot(buf, snap);
            PageSnapshot decoded = EnderSelectorSyncHandler.readPageSnapshot(buf);
            assertEquals(32767, decoded.rows.get(0).description.length());
        } finally {
            buf.release();
        }
    }

    @Test
    void readFluidStackReturnsNullOnIoException() {
        PacketBuffer bad = new PacketBuffer(Unpooled.buffer()) {
            @Override public NBTTagCompound readCompoundTag() throws IOException {
                throw new IOException("corrupt fluid tag");
            }
        };
        try {
            bad.writeInt(0);
            bad.writeInt(1);
            bad.writeInt(1);
            bad.writeInt(0x10);
            bad.writeBoolean(true);
            bad.writeBoolean(false);
            bad.writeVarInt(1);
            bad.writeLong(1L);
            bad.writeInt(0x10);
            bad.writeVarInt(0);
            bad.writeVarInt(0);
            bad.writeInt(0);
            bad.writeBoolean(false);
            bad.writeByte(EnderSelectorSyncHandler.PREVIEW_FLUID);
            bad.writeBoolean(false);
            assertNull(EnderSelectorSyncHandler.readPageSnapshot(bad).rows.get(0).previewFluid);
        } finally {
            bad.release();
        }
    }
}
