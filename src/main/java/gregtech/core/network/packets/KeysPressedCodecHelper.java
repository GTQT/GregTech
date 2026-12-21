package gregtech.core.network.packets;

import net.minecraft.network.PacketBuffer;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.NotNull;

/**
 * Pure Java 8 wire-codec and bounds helper for keybind, mouse-event, toolbelt, and fluid-vein packets.
 */
public final class KeysPressedCodecHelper {

    private KeysPressedCodecHelper() {}

    public static void writeKeyEntry(@NotNull PacketBuffer buf, int ordinal, boolean pressed, boolean keyDown) {
        buf.writeByte(ordinal);
        buf.writeBoolean(pressed);
        buf.writeBoolean(keyDown);
    }

    @NotNull
    public static DecodedKeys decodeKeyEntries(@NotNull PacketBuffer buf, int maxKeyCount) {
        int size = buf.readVarInt();
        if (size < 0 || size > maxKeyCount || buf.readableBytes() != size * 3) {
            throw new DecoderException("Invalid key count " + size + " for " + buf.readableBytes() + " bytes");
        }
        int[] keys = new int[size];
        boolean[] pressed = new boolean[size];
        boolean[] down = new boolean[size];
        for (int i = 0; i < size; i++) {
            int key = buf.readUnsignedByte();
            if (key >= maxKeyCount) {
                throw new DecoderException("Invalid key index " + key);
            }
            keys[i] = key;
            pressed[i] = buf.readBoolean();
            down[i] = buf.readBoolean();
        }
        return new DecodedKeys(keys, pressed, down);
    }

    public static int readHandOrdinal(@NotNull ByteBuf buf, int handCount) {
        if (!buf.isReadable()) {
            return -1;
        }
        int ordinal = buf.readUnsignedByte();
        return ordinal >= 0 && ordinal < handCount ? ordinal : -1;
    }

    public static boolean isValidSlotIndex(int index, int slotCount) {
        return index >= 0 && index < slotCount;
    }

    public static int validateVeinListSize(int size, int readableBytes) {
        if (size < 0 || size > readableBytes) {
            throw new DecoderException("Invalid fluid vein list size: " + size);
        }
        return size;
    }

    public static final class DecodedKeys {

        public final int[] keys;
        public final boolean[] pressed;
        public final boolean[] down;

        public DecodedKeys(int[] keys, boolean[] pressed, boolean[] down) {
            this.keys = keys;
            this.pressed = pressed;
            this.down = down;
        }
    }
}
