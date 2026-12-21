package gregtech.common.network;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;

/**
 * Pure Java 8 BigInteger wire codec with upfront length bounds validation for wireless info packets.
 */
public final class WirelessPacketCodecHelper {

    private WirelessPacketCodecHelper() {}

    public static void writeBigInteger(@NotNull ByteBuf buf, @Nullable BigInteger value) {
        if (value == null) {
            throw new IllegalArgumentException("BigInteger packet field cannot be null");
        }
        byte[] bytes = value.toByteArray();
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    @NotNull
    public static BigInteger readBigInteger(@NotNull ByteBuf buf) {
        if (buf.readableBytes() < 4) {
            throw new DecoderException("Truncated BigInteger length prefix");
        }
        int length = buf.readInt();
        if (length <= 0 || length > buf.readableBytes()) {
            throw new DecoderException(
                    "Invalid BigInteger byte length " + length + ", available " + buf.readableBytes());
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new BigInteger(bytes);
    }
}
