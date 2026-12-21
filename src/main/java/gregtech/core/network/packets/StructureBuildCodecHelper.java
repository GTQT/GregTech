package gregtech.core.network.packets;

import net.minecraft.network.PacketBuffer;

import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;

/**
 * Pure Java 8 validation, cooldown, and wire-codec helper for structure build request/response packets.
 */
public final class StructureBuildCodecHelper {

    private StructureBuildCodecHelper() {}

    public static boolean isValidOverrideOffset(int x, int y, int z, int maxOffset) {
        if (maxOffset < 0) {
            return false;
        }
        return x >= -maxOffset && x <= maxOffset
                && y >= -maxOffset && y <= maxOffset
                && z >= -maxOffset && z <= maxOffset;
    }

    public static boolean isBuildCooldownReady(@Nullable long[] lastBuild, long currentDimension,
                                               long currentWorldTime, int cooldownTicks) {
        if (lastBuild == null || lastBuild.length < 2 || lastBuild[0] != currentDimension) {
            return true;
        }
        long elapsed = currentWorldTime - lastBuild[1];
        return elapsed < 0L || elapsed >= cooldownTicks;
    }

    public static int validateCount(int count, int maxCount, @NotNull String label) {
        if (count < 0 || count > maxCount) {
            throw new DecoderException("Invalid " + label + " count: " + count);
        }
        return count;
    }

    @NotNull
    public static String readChannelKey(@NotNull PacketBuffer buf) {
        int byteLength = 0;
        for (int i = 0; i < 2; i++) {
            int next = buf.readUnsignedByte();
            byteLength |= (next & 0x7F) << (i * 7);
            if ((next & 0x80) == 0) {
                if (byteLength > buf.readableBytes()) {
                    throw new DecoderException("Channel key length exceeds remaining buffer bytes");
                }
                String value = buf.toString(buf.readerIndex(), byteLength, StandardCharsets.UTF_8);
                buf.skipBytes(byteLength);
                return value;
            }
        }
        throw new DecoderException("Channel key length prefix exceeds 2 bytes");
    }
}
