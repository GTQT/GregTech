package gregtech.common.network;

import net.minecraft.network.PacketBuffer;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WirelessInfoPacketCodecTest {

    @Test
    void networkInfoRoundTripsZeroSignBoundariesAndLargeBigIntegers() {
        assertNetworkInfoRoundTrip(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO);
        assertNetworkInfoRoundTrip(BigInteger.valueOf(-1), BigInteger.valueOf(-128), BigInteger.valueOf(-129));
        assertNetworkInfoRoundTrip(BigInteger.valueOf(127), BigInteger.valueOf(128), BigInteger.valueOf(Long.MAX_VALUE));
        assertNetworkInfoRoundTrip(
                BigInteger.valueOf(Long.MIN_VALUE),
                BigInteger.ONE.shiftLeft(256).add(BigInteger.valueOf(987654321L)),
                BigInteger.ONE.shiftLeft(512).negate().subtract(BigInteger.TEN));
    }

    @Test
    void networkInfoDecodesHandCraftedWireBytesAndOverwritesExistingState() {
        BigInteger stored = BigInteger.TEN.pow(60).add(BigInteger.valueOf(42));
        BigInteger input = BigInteger.valueOf(-65536);
        BigInteger output = BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.valueOf(3));
        PacketBuffer incoming = new PacketBuffer(Unpooled.buffer());
        PacketBuffer reencoded = new PacketBuffer(Unpooled.buffer());
        try {
            writeBigInt(incoming, stored);
            writeBigInt(incoming, input);
            writeBigInt(incoming, output);
            SPacketWirelessNetworkInfo packet = new SPacketWirelessNetworkInfo(
                    BigInteger.ONE, BigInteger.valueOf(2), BigInteger.valueOf(3));
            packet.fromBytes(incoming);
            assertFalse(incoming.isReadable());
            packet.toBytes(reencoded);
            assertNetworkFields(reencoded, stored, input, output);
        } finally {
            incoming.release();
            reencoded.release();
        }
    }

    @Test
    void networkInfoRejectsMalformedLengthsAndTruncatedPayloads() {
        PacketBuffer zeroLen = new PacketBuffer(Unpooled.buffer());
        PacketBuffer negativeLen = new PacketBuffer(Unpooled.buffer());
        PacketBuffer truncated = new PacketBuffer(Unpooled.buffer());
        PacketBuffer oversized = new PacketBuffer(Unpooled.buffer());
        try {
            zeroLen.writeInt(0);
            assertThrows(DecoderException.class, () -> new SPacketWirelessNetworkInfo().fromBytes(zeroLen));
            negativeLen.writeInt(-1);
            assertThrows(DecoderException.class, () -> new SPacketWirelessNetworkInfo().fromBytes(negativeLen));
            truncated.writeInt(8).writeShort(0x1234);
            assertThrows(DecoderException.class, () -> new SPacketWirelessNetworkInfo().fromBytes(truncated));
            oversized.writeInt(Integer.MAX_VALUE).writeByte(1);
            assertThrows(DecoderException.class, () -> new SPacketWirelessNetworkInfo().fromBytes(oversized));
        } finally {
            zeroLen.release();
            negativeLen.release();
            truncated.release();
            oversized.release();
        }
    }

    @Test
    void computationInfoRoundTripsZeroDistinctAndExtremeIntBoundaries() {
        assertComputationInfoRoundTrip(0, 0, 0, 0);
        assertComputationInfoRoundTrip(65536, 12345, 246900, 14);
        assertComputationInfoRoundTrip(Integer.MAX_VALUE, Integer.MIN_VALUE, -1, 0);
        assertComputationInfoRoundTrip(Integer.MIN_VALUE, -42, Integer.MAX_VALUE, -7);
    }

    @Test
    void computationInfoOverwritesFromHandCraftedBufferAndRejectsTruncation() {
        PacketBuffer incoming = new PacketBuffer(Unpooled.buffer());
        PacketBuffer reencoded = new PacketBuffer(Unpooled.buffer());
        PacketBuffer truncated = new PacketBuffer(Unpooled.buffer());
        try {
            incoming.writeInt(4096).writeInt(1024).writeInt(20480).writeInt(5);
            SPacketWirelessComputationInfo packet = new SPacketWirelessComputationInfo(1, 2, 3, 4);
            packet.fromBytes(incoming);
            assertFalse(incoming.isReadable());
            packet.toBytes(reencoded);
            assertComputationFields(reencoded, 4096, 1024, 20480, 5);
            truncated.writeBytes(new byte[15]);
            assertThrows(IndexOutOfBoundsException.class, () -> new SPacketWirelessComputationInfo().fromBytes(truncated));
        } finally {
            incoming.release();
            reencoded.release();
            truncated.release();
        }
    }

    @Test
    void consecutiveWirelessPacketsPreserveFramingInSharedPacketBuffer() {
        BigInteger stored = BigInteger.ONE.shiftLeft(128).add(BigInteger.valueOf(77));
        BigInteger input = BigInteger.valueOf(8192);
        BigInteger output = BigInteger.valueOf(-512);
        PacketBuffer wire = new PacketBuffer(Unpooled.buffer());
        PacketBuffer verifyNet = new PacketBuffer(Unpooled.buffer());
        PacketBuffer verifyComp = new PacketBuffer(Unpooled.buffer());
        try {
            new SPacketWirelessNetworkInfo(stored, input, output).toBytes(wire);
            new SPacketWirelessComputationInfo(9000, 4500, 90000, 12).toBytes(wire);
            SPacketWirelessNetworkInfo netDecoded = new SPacketWirelessNetworkInfo();
            SPacketWirelessComputationInfo compDecoded = new SPacketWirelessComputationInfo();
            netDecoded.fromBytes(wire);
            compDecoded.fromBytes(wire);
            assertFalse(wire.isReadable());
            netDecoded.toBytes(verifyNet);
            assertNetworkFields(verifyNet, stored, input, output);
            compDecoded.toBytes(verifyComp);
            assertComputationFields(verifyComp, 9000, 4500, 90000, 12);
        } finally {
            wire.release();
            verifyNet.release();
            verifyComp.release();
        }
    }

    private static void assertNetworkInfoRoundTrip(BigInteger stored, BigInteger input, BigInteger output) {
        PacketBuffer encoded = new PacketBuffer(Unpooled.buffer());
        PacketBuffer reencoded = new PacketBuffer(Unpooled.buffer());
        try {
            new SPacketWirelessNetworkInfo(stored, input, output).toBytes(encoded);
            SPacketWirelessNetworkInfo decoded = new SPacketWirelessNetworkInfo();
            decoded.fromBytes(encoded);
            assertFalse(encoded.isReadable());
            decoded.toBytes(reencoded);
            encoded.readerIndex(0);
            assertEquals(encoded, reencoded);
            assertNetworkFields(reencoded, stored, input, output);
        } finally {
            encoded.release();
            reencoded.release();
        }
    }

    private static void assertComputationInfoRoundTrip(int maxCWUt, int allocatedCWUt, int allocatedPerSecond,
                                                       int nodeCount) {
        PacketBuffer encoded = new PacketBuffer(Unpooled.buffer());
        PacketBuffer reencoded = new PacketBuffer(Unpooled.buffer());
        try {
            new SPacketWirelessComputationInfo(maxCWUt, allocatedCWUt, allocatedPerSecond, nodeCount).toBytes(encoded);
            assertEquals(16, encoded.readableBytes());
            SPacketWirelessComputationInfo decoded = new SPacketWirelessComputationInfo();
            decoded.fromBytes(encoded);
            assertFalse(encoded.isReadable());
            decoded.toBytes(reencoded);
            encoded.readerIndex(0);
            assertEquals(encoded, reencoded);
            assertComputationFields(reencoded, maxCWUt, allocatedCWUt, allocatedPerSecond, nodeCount);
        } finally {
            encoded.release();
            reencoded.release();
        }
    }

    private static void assertNetworkFields(PacketBuffer buf, BigInteger stored, BigInteger input, BigInteger output) {
        assertEquals(stored, readBigInt(buf));
        assertEquals(input, readBigInt(buf));
        assertEquals(output, readBigInt(buf));
        assertFalse(buf.isReadable());
    }

    private static void assertComputationFields(PacketBuffer buf, int max, int allocated, int perSecond, int nodes) {
        assertEquals(16, buf.readableBytes());
        assertEquals(max, buf.readInt());
        assertEquals(allocated, buf.readInt());
        assertEquals(perSecond, buf.readInt());
        assertEquals(nodes, buf.readInt());
        assertFalse(buf.isReadable());
    }

    private static void writeBigInt(PacketBuffer buf, BigInteger value) {
        byte[] bytes = value.toByteArray();
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    private static BigInteger readBigInt(PacketBuffer buf) {
        byte[] bytes = new byte[buf.readInt()];
        buf.readBytes(bytes);
        return new BigInteger(bytes);
    }
}
