package gregtech.common.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WirelessPacketCodecHelperTest {

    @Property(tries = 100)
    void bigIntegerRoundTripsAcrossArbitrarySignsAndMagnitudes(@ForAll BigInteger value) {
        ByteBuf buf = Unpooled.buffer();
        try {
            WirelessPacketCodecHelper.writeBigInteger(buf, value);
            BigInteger decoded = WirelessPacketCodecHelper.readBigInteger(buf);
            assertEquals(value, decoded);
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    @Test
    void rejectsNullWriteTruncatedHeaderZeroNegativeAndOversizedLength() {
        ByteBuf buf = Unpooled.buffer();
        try {
            assertThrows(IllegalArgumentException.class, () -> WirelessPacketCodecHelper.writeBigInteger(buf, null));
            buf.writeShort(1);
            assertThrows(DecoderException.class, () -> WirelessPacketCodecHelper.readBigInteger(buf));
            buf.clear();
            buf.writeInt(0);
            assertThrows(DecoderException.class, () -> WirelessPacketCodecHelper.readBigInteger(buf));
            buf.clear();
            buf.writeInt(-5);
            assertThrows(DecoderException.class, () -> WirelessPacketCodecHelper.readBigInteger(buf));
            buf.clear();
            buf.writeInt(Integer.MAX_VALUE).writeByte(1);
            assertThrows(DecoderException.class, () -> WirelessPacketCodecHelper.readBigInteger(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void requestPacketsWriteAndReadZeroBytes() {
        ByteBuf buf = Unpooled.buffer();
        try {
            CPacketRequestNetworkInfo netReq = new CPacketRequestNetworkInfo();
            netReq.toBytes(buf);
            netReq.fromBytes(buf);
            CPacketRequestComputationInfo compReq = new CPacketRequestComputationInfo();
            compReq.toBytes(buf);
            compReq.fromBytes(buf);
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }
}
