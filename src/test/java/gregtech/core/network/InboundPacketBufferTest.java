package gregtech.core.network;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLongArray;
import net.minecraft.network.PacketBuffer;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InboundPacketBufferTest {

    @Property(tries = 100)
    void varIntAndVarLongRoundTripAllSignedValues(@ForAll int iv, @ForAll long lv) {
        InboundPacketBuffer buf = new InboundPacketBuffer(Unpooled.buffer());
        try {
            buf.writeVarInt(iv);
            buf.writeVarLong(lv);
            assertEquals(iv, buf.readVarInt());
            assertEquals(lv, buf.readVarLong());
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    @Test
    void readVarLongRejectsInvalidTenthByteHighBits() {
        InboundPacketBuffer buf = new InboundPacketBuffer(Unpooled.buffer());
        try {
            buf.writeBytes(new byte[] { -1, -1, -1, -1, -1, -1, -1, -1, -1, 0x02 });
            assertThrows(DecoderException.class, buf::readVarLong);
        } finally {
            buf.release();
        }
    }

    @Test
    void readCompoundTagHandlesNullEmptyAndNonCompoundRoot() throws IOException {
        InboundPacketBuffer buf = new InboundPacketBuffer(Unpooled.buffer());
        try {
            assertThrows(DecoderException.class, buf::readCompoundTag);
            buf.writeByte(0);
            assertNull(buf.readCompoundTag());
            assertFalse(buf.isReadable());
            buf.writeByte(1);
            assertThrows(DecoderException.class, buf::readCompoundTag);
        } finally {
            buf.release();
        }
    }

    @Test
    void readCompoundTagValidatesAndRoundTripsAllNbtTypes() throws IOException {
        NBTTagCompound root = buildFullTypeCompound();
        InboundPacketBuffer buf = new InboundPacketBuffer(Unpooled.buffer());
        try {
            buf.writeCompoundTag(root);
            NBTTagCompound decoded = buf.readCompoundTag();
            assertNotNull(decoded);
            assertEquals(root, decoded);
            assertArrayEquals(new int[] { -1, 0x7F010203 }, decoded.getIntArray("ia"));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    private static NBTTagCompound buildFullTypeCompound() {
        NBTTagCompound root = new NBTTagCompound();
        root.setByte("b", (byte) 7);
        root.setShort("s", (short) -300);
        root.setInteger("i", 123456);
        root.setLong("l", -9876543210L);
        root.setFloat("f", 1.5f);
        root.setDouble("d", -2.25d);
        root.setByteArray("ba", new byte[] { 1, 2, 3 });
        root.setString("str", "gtqt");
        root.setIntArray("ia", new int[] { -1, 0x7F010203 });
        root.setTag("la", new NBTTagLongArray(new long[] { -1L, 0x7F01020304050607L }));
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagInt(-1));
        root.setTag("list", list);
        root.setTag("emptyList", new NBTTagList());
        NBTTagCompound nested = new NBTTagCompound();
        nested.setBoolean("ok", true);
        root.setTag("nested", nested);
        return root;
    }

    @Test
    void readCompoundTagRejectsTruncatedHeadersAndInvalidListOrArrayLengths() {
        byte[][] badPayloads = {
                { 10, 0 }, // truncated root name length
                { 10, 0, 5, 'a' }, // truncated root name bytes
                { 10, 0, 0 }, // missing TAG_End
                { 10, 0, 0, 1, 0, 1, 'b' }, // truncated byte value
                { 10, 0, 0, 3, 0, 1, 'i', 0, 1 }, // truncated int
                { 10, 0, 0, 7, 0, 1, 'a', -1, -1, -1, -1 }, // negative byte array len
                { 10, 0, 0, 11, 0, 1, 'a', 0, 0, 0, 5, 0 }, // oversized int array
                { 10, 0, 0, 11, 0, 1, 'a', 0, 0, 0, 1, 0, 0, 0, 1, 99 }, // int array followed by bad tag
                { 10, 0, 0, 12, 0, 1, 'a', 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1, 99 }, // long array + bad tag
                { 10, 0, 0, 9, 0, 1, 'l', 0, 0, 0, 0, 1 }, // TAG_End list with count > 0
                { 10, 0, 0, 9, 0, 1, 'l', 3, -1, -1, -1, -1 }, // negative list count
                { 10, 0, 0, 9, 0, 1, 'l', 99, 0, 0, 0, 1 } // list with invalid element type
        };
        for (byte[] payload : badPayloads) {
            InboundPacketBuffer buf = new InboundPacketBuffer(Unpooled.wrappedBuffer(payload));
            try {
                assertThrows(DecoderException.class, buf::readCompoundTag);
            } finally {
                buf.release();
            }
        }
    }

    @Test
    void readCompoundTagAllowsExactMaxDepth512Rejects513AndRejectsOversizedBytes() throws IOException {
        assertNotNull(decodeNestedDepth(512));
        assertThrows(DecoderException.class, () -> decodeNestedDepth(513));

        NBTTagCompound huge = new NBTTagCompound();
        huge.setByteArray("payload", new byte[2_100_000]);
        InboundPacketBuffer buf = new InboundPacketBuffer(Unpooled.buffer());
        try {
            buf.writeCompoundTag(huge);
            assertThrows(DecoderException.class, buf::readCompoundTag);
        } finally {
            buf.release();
        }
    }

    @Test
    void readCompoundTagValidatesNonEmptyRootNameAndDeepNestedLists() throws IOException {
        InboundPacketBuffer named = new InboundPacketBuffer(Unpooled.buffer());
        InboundPacketBuffer deepList = new InboundPacketBuffer(Unpooled.buffer());
        try {
            named.writeByte(10).writeShort(4).writeBytes(new byte[] { 'r', 'o', 'o', 't', 0 });
            assertNotNull(named.readCompoundTag());

            deepList.writeByte(10).writeShort(0);
            deepList.writeByte(9).writeShort(1).writeByte('l');
            for (int i = 0; i < 513; i++) {
                deepList.writeByte(9).writeInt(1);
            }
            deepList.writeByte(0).writeInt(0).writeByte(0);
            assertThrows(DecoderException.class, deepList::readCompoundTag);
        } finally {
            named.release();
            deepList.release();
        }
    }

    @Test
    void networkUtilsWritesAndReadsEmptyBufferPreservingReaderIndex() {
        PacketBuffer src = new PacketBuffer(Unpooled.buffer());
        PacketBuffer frame = new PacketBuffer(Unpooled.buffer());
        PacketBuffer read = null;
        try {
            NetworkUtils.writePacketBuffer(frame, src);
            read = NetworkUtils.readPacketBuffer(frame);
            assertEquals(0, read.readableBytes());
            assertFalse(frame.isReadable());
        } finally {
            if (read != null) read.release();
            src.release();
            frame.release();
        }
    }

    private static NBTTagCompound decodeNestedDepth(int depth) throws IOException {
        InboundPacketBuffer buf = new InboundPacketBuffer(Unpooled.buffer());
        try {
            buf.writeByte(10).writeShort(0);
            for (int i = 0; i < depth; i++) buf.writeByte(10).writeShort(1).writeByte('a');
            for (int i = 0; i <= depth; i++) buf.writeByte(0);
            return buf.readCompoundTag();
        } finally {
            buf.release();
        }
    }
}
