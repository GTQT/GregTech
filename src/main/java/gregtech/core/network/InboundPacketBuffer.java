package gregtech.core.network;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ReportedException;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

/** Translates malformed VarInts, VarLongs, and NBT payloads into Netty {@link DecoderException}. */
public final class InboundPacketBuffer extends PacketBuffer {

    private static final long MAX_NBT_BYTES = 2097152L;
    private static final int MAX_NBT_DEPTH = 512;

    public InboundPacketBuffer(ByteBuf source) {
        super(source);
    }

    @Override
    public int readVarInt() {
        int value = 0;
        for (int shift = 0; ; shift += 7) {
            int next = readUnsignedByte();
            if (shift == 28 && (next & 0xF0) != 0) throw new DecoderException("Invalid fifth VarInt byte");
            value |= (next & 0x7F) << shift;
            if ((next & 0x80) == 0) return value;
        }
    }

    @Override
    public long readVarLong() {
        long value = 0L;
        for (int shift = 0; ; shift += 7) {
            int next = readUnsignedByte();
            if (shift >= 63 && (next & 0xFE) != 0) {
                throw new DecoderException("VarLong too big");
            }
            value |= (long) (next & 0x7F) << shift;
            if ((next & 0x80) == 0) {
                return value;
            }
        }
    }

    @Override
    public @Nullable NBTTagCompound readCompoundTag() throws IOException {
        if (!isReadable()) {
            throw new DecoderException("Truncated NBT compound header");
        }
        if (getByte(readerIndex()) == 0) {
            readByte();
            return null;
        }
        ByteBuf view = duplicate();
        byte rootType = readCheckedByte(view);
        if (rootType != 10) {
            throw new DecoderException("Expected root TAG_Compound, got " + rootType);
        }
        skipCheckedBytes(view, readCheckedUnsignedShort(view));
        validateNbtPayload(view, rootType, 0);
        try {
            return CompressedStreamTools.read(new ByteBufInputStream(this), new NBTSizeTracker(MAX_NBT_BYTES) {

                private long readBytes;

                @Override
                public void read(long bits) {
                    readBytes += bits / 8L;
                    if (readBytes > MAX_NBT_BYTES) {
                        throw new DecoderException("NBT tag exceeded " + MAX_NBT_BYTES + " byte limit");
                    }
                }
            });
        } catch (IOException | ReportedException ex) {
            throw new DecoderException("Invalid NBT compound in inbound packet", ex);
        }
    }

    private static void validateNbtPayload(ByteBuf view, byte tagType, int depth) {
        if (depth > MAX_NBT_DEPTH) {
            throw new DecoderException("NBT nesting depth exceeded " + MAX_NBT_DEPTH);
        }
        switch (tagType) {
            case 1 -> skipCheckedBytes(view, 1);
            case 2 -> skipCheckedBytes(view, 2);
            case 3, 5 -> skipCheckedBytes(view, 4);
            case 4, 6 -> skipCheckedBytes(view, 8);
            case 7 -> skipCheckedBytes(view, readCheckedLength(view, 1));
            case 8 -> skipCheckedBytes(view, readCheckedUnsignedShort(view));
            case 9 -> {
                byte elementType = readCheckedByte(view);
                int count = readCheckedInt(view);
                if (count < 0 || (elementType == 0 && count > 0)) {
                    throw new DecoderException("Invalid NBT list header");
                }
                for (int i = 0; i < count; i++) {
                    validateNbtPayload(view, elementType, depth + 1);
                }
            }
            case 10 -> {
                while (true) {
                    byte entryType = readCheckedByte(view);
                    if (entryType == 0) {
                        return;
                    }
                    skipCheckedBytes(view, readCheckedUnsignedShort(view));
                    validateNbtPayload(view, entryType, depth + 1);
                }
            }
            case 11 -> skipCheckedBytes(view, readCheckedLength(view, 4));
            case 12 -> skipCheckedBytes(view, readCheckedLength(view, 8));
            default -> throw new DecoderException("Invalid NBT tag type: " + tagType);
        }
    }

    private static byte readCheckedByte(ByteBuf view) {
        if (view.readableBytes() < 1) {
            throw new DecoderException("Truncated NBT byte");
        }
        return view.readByte();
    }

    private static int readCheckedUnsignedShort(ByteBuf view) {
        if (view.readableBytes() < 2) {
            throw new DecoderException("Truncated NBT unsigned short");
        }
        return view.readUnsignedShort();
    }

    private static int readCheckedInt(ByteBuf view) {
        if (view.readableBytes() < 4) {
            throw new DecoderException("Truncated NBT int");
        }
        return view.readInt();
    }

    private static int readCheckedLength(ByteBuf view, int elementBytes) {
        int count = readCheckedInt(view);
        long byteLen = (long) count * elementBytes;
        if (count < 0 || byteLen > view.readableBytes()) {
            throw new DecoderException("Invalid NBT array length: " + count);
        }
        return (int) byteLen;
    }

    private static void skipCheckedBytes(ByteBuf view, int count) {
        if (count < 0 || view.readableBytes() < count) {
            throw new DecoderException("Truncated NBT payload");
        }
        view.skipBytes(count);
    }
}
