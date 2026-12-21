package gregtech.core.network.packets;

import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;

/**
 * Pure Java 8 wire-protocol validation and encoding helper for {@link PacketMultiblockMover}.
 */
public final class MultiblockMoverCodecHelper {

    public static final int MAX_BLOCKS = 16384;
    public static final int MAX_RELATIVE_COORDINATE = 1024;
    public static final int MAX_META_TILE_ID_BYTES = 128;
    public static final int MAX_PAYLOAD_BYTES = 4 * 1024 * 1024;
    public static final int FLAG_CONTROLLER = 1;
    public static final int FLAG_META_TILE = 2;
    public static final int FLAG_PAINTING_COLOR = 4;

    private MultiblockMoverCodecHelper() {}

    public static int normalizeDirection(int direction) {
        return direction < 0 ? -1 : 1;
    }

    public static boolean isValidDirection(int direction) {
        return direction == -1 || direction == 1;
    }

    public static boolean isValidRelativeCoordinate(int coord) {
        return coord >= -MAX_RELATIVE_COORDINATE && coord <= MAX_RELATIVE_COORDINATE;
    }

    public static boolean isValidRelativePosition(int x, int y, int z) {
        return isValidRelativeCoordinate(x) && isValidRelativeCoordinate(y) && isValidRelativeCoordinate(z);
    }

    public static int encodePreviewFlags(boolean controller, boolean hasMetaTile, int paintingColor) {
        int flags = controller ? FLAG_CONTROLLER : 0;
        if (hasMetaTile) {
            flags |= FLAG_META_TILE;
            if (paintingColor >= 0) {
                flags |= FLAG_PAINTING_COLOR;
            }
        }
        return flags;
    }

    public static void validatePreviewFlags(int flags) {
        if ((flags & ~7) != 0 || ((flags & FLAG_PAINTING_COLOR) != 0 && (flags & FLAG_META_TILE) == 0)) {
            throw new IllegalArgumentException("Invalid mover preview flags");
        }
    }

    public static void validateFacing(int facing) {
        if (facing < 0 || facing > 5) {
            throw new IllegalArgumentException("Invalid mover MTE facing");
        }
    }

    public static void validateRotationId(int rotationId) {
        if (rotationId < 0 || rotationId > 3) {
            throw new IllegalArgumentException("Invalid mover preview rotation");
        }
    }

    public static void validatePreviewCount(int count, int readableBytes) {
        if (count < 0 || count > MAX_BLOCKS || readableBytes < count * 11 || readableBytes > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("Invalid mover preview size");
        }
    }

    @NotNull
    public static ResourceLocation readResourceLocation(@NotNull PacketBuffer buf) {
        if (!buf.isReadable()) {
            throw new IllegalArgumentException("Missing mover MTE id");
        }
        int length = buf.readUnsignedByte();
        if (length < 1 || length > MAX_META_TILE_ID_BYTES || buf.readableBytes() < length) {
            throw new IllegalArgumentException("Invalid mover MTE id length");
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new ResourceLocation(new String(bytes, StandardCharsets.UTF_8));
    }

    public static void writeResourceLocation(@NotNull PacketBuffer buf, @NotNull ResourceLocation id) {
        byte[] bytes = id.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 1 || bytes.length > MAX_META_TILE_ID_BYTES) {
            throw new IllegalArgumentException("Mover MTE id exceeds protocol limits");
        }
        buf.writeByte(bytes.length);
        buf.writeBytes(bytes);
    }
}
