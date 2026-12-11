package gregtech.core.network.packets;

import gregtech.api.network.IPacket;
import gregtech.api.pattern.StructureBuildResult;
import gregtech.core.network.InboundPacketBuffer;
import gregtech.core.network.NetworkUtils;

import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import codechicken.lib.vec.Vector3;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketCodecTest {

    @Test
    void preserveWireValuesForDimensionAndClientActions() {
        BlockPos edge = new BlockPos(-29999999, 255, 29999999);
        UUID id = new UUID(Long.MIN_VALUE, Long.MAX_VALUE);
        roundTrip(new PacketRecoverMTE(-1, edge), new PacketRecoverMTE());
        roundTrip(new PacketNotifyCapeChange(id, null), new PacketNotifyCapeChange());
        roundTrip(new PacketNotifyCapeChange(id, new ResourceLocation("gt:test")), new PacketNotifyCapeChange());
        roundTrip(new PacketToolbeltSelectionChange.Server(-1), new PacketToolbeltSelectionChange.Server());
        roundTrip(new PacketToolbeltSelectionChange.Client(6, 255), new PacketToolbeltSelectionChange.Client());
        roundTrip(PacketMultiblockMover.Server.rotate(id, -1), new PacketMultiblockMover.Server());
        roundTrip(PacketMultiblockMover.Server.switchMode(EnumHand.OFF_HAND), new PacketMultiblockMover.Server());
    }

    @Test
    void nestedPacketsAreIndependentAndCanBeEncodedAgain() {
        PacketBuffer data = new PacketBuffer(Unpooled.wrappedBuffer(new byte[] { 1, 7, 9 }));
        BlockPos pos = new BlockPos(1, 2, 3);
        data.readByte();
        roundTrip(new PacketClipboardNBTUpdate(-7, pos, 1, data), new PacketClipboardNBTUpdate());
        roundTrip(new PacketClipboardUIWidgetUpdate(1, pos, 2, data), new PacketClipboardUIWidgetUpdate());
        roundTrip(new PacketPluginSynced(32, pos, 7, data), new PacketPluginSynced());
        roundTrip(new PacketUIClientAction(999, 23, data), new PacketUIClientAction());
        PacketUIWidgetUpdate update = new PacketUIWidgetUpdate(27, 42, data);
        roundTrip(update, new PacketUIWidgetUpdate());
        roundTrip(new PacketUIOpen(26, data, 27, Collections.singletonList(update)), new PacketUIOpen());
        assertEquals(2, data.readableBytes());
        data.release();
    }

    @Test
    void rejectNegativeTruncatedAndOversizedNestedBuffersBeforeAllocation() {
        for (int length : new int[] { -1, 2, Integer.MAX_VALUE }) {
            PacketBuffer data = new PacketBuffer(Unpooled.buffer());
            try {
                data.writeVarInt(length);
                data.writeByte(0);
                assertThrows(DecoderException.class, () -> NetworkUtils.readPacketBuffer(data));
                assertEquals(1, data.readableBytes());
            } finally {
                data.release();
            }
        }
    }

    @Test
    void tileInteractionRequiresLocalDimensionAndReach() {
        int dimension = -1;
        double reach = 8.0D;
        assertTrue(ServerPacketTarget.inReach(dimension, dimension, 0));
        assertTrue(ServerPacketTarget.inReach(dimension, dimension, reach * reach));
        assertFalse(ServerPacketTarget.inReach(dimension, dimension, Math.nextUp(reach * reach)));
        assertFalse(ServerPacketTarget.inReach(dimension, 0, 0));
        assertFalse(ServerPacketTarget.inReach(0, dimension, Double.POSITIVE_INFINITY));
        assertFalse(ServerPacketTarget.inReach(0, 0, Double.NaN));
    }

    @Test
    void resolveInteractionReturnsTileOnlyWhenInReachAndLoaded() {
        BlockPos pos = new BlockPos(1, 64, 2);
        TileEntity expected = new TileEntity() {};
        TileEntity found = ServerPacketTarget.resolveInteraction(
                0, 0, 16.0D, "tester", pos, () -> true, () -> expected);
        assertSame(expected, found);
    }

    @Test
    void resolveInteractionRejectsUnloadedOrOutOfReachWithoutLoadingTile() {
        BlockPos pos = new BlockPos(100, 64, 100);
        boolean[] probed = { false, false };
        assertNull(ServerPacketTarget.resolveInteraction(0, 1, 0.0D, "tester", pos,
                () -> {
                    probed[0] = true;
                    return true;
                },
                () -> {
                    probed[1] = true;
                    return new TileEntity() {};
                }));
        assertFalse(probed[0]);
        assertFalse(probed[1]);
        assertNull(ServerPacketTarget.resolveInteraction(0, 0, 4.0D, "tester", pos,
                () -> false,
                () -> {
                    probed[1] = true;
                    return new TileEntity() {};
                }));
        assertFalse(probed[1]);
    }

    @Test
    void structureRequestsAndBothBillKindsPreserveTheirWireFormat() {
        BlockPos pos = new BlockPos(-63, 75, 124);
        Map<String, Integer> channels = Collections.singletonMap("coil", 5);
        StructureBuildResult result = StructureBuildResult.empty();
        roundTrip(PacketStructureBuildRequest.evaluate(pos, 31, channels, null, true), new PacketStructureBuildRequest());
        roundTrip(PacketStructureBuildRequest.execute(pos, channels, null, false), new PacketStructureBuildRequest());
        roundTrip(PacketStructureBuildRequest.encode(pos, null, null, true), new PacketStructureBuildRequest());
        roundTrip(PacketStructureBuildRequest.dismantle(pos), new PacketStructureBuildRequest());
        roundTrip(PacketStructureBuildResponse.bill(31, result, true), new PacketStructureBuildResponse());
        roundTrip(PacketStructureBuildResponse.result(result, false), new PacketStructureBuildResponse());
        roundTrip(new PacketBlockParticle(pos, new Vector3(-1.5, 4, 8.25), 9), new PacketBlockParticle());
        roundTrip(new PacketClipboard("GTQT \u26a1\n123"), new PacketClipboard());
        roundTrip(PacketMultiblockMover.Client.clear(new UUID(1, 2)), new PacketMultiblockMover.Client());
    }

    @Test
    void preserveAllSignedValuesAndRejectInvalidVarIntsBeforeWidgetDispatch() {
        PacketBuffer buf = new InboundPacketBuffer(Unpooled.buffer());
        try {
            for (int value : new int[] { 0, 127, 128, -1, 16384, Integer.MIN_VALUE, Integer.MAX_VALUE }) {
                buf.writeVarInt(value);
                assertEquals(value, buf.readVarInt());
            }
            buf.writeBytes(new byte[] { -1, -1, -1, -1, 16 });
            assertThrows(DecoderException.class, buf::readVarInt);
            buf.writeBytes(new byte[] { -1, -1, -1, -1, -1, 0 });
            assertThrows(DecoderException.class, buf::readVarInt);
            assertEquals(1, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test
    void nestedPayloadDoesNotBorrowTheNetworkAllocationAcrossThreads() {
        PacketBuffer frame = new PacketBuffer(PooledByteBufAllocator.DEFAULT.directBuffer());
        frame.writeVarInt(2);
        frame.writeShort(0xABCD);
        PacketBuffer payload = NetworkUtils.readPacketBuffer(frame);
        try {
            assertTrue(frame.release());
            assertTrue(payload.hasArray());
            assertEquals(0xABCD, payload.readUnsignedShort());
            assertFalse(payload.isReadable());
        } finally {
            payload.release();
        }
    }

    private static void roundTrip(IPacket original, IPacket decoded) {
        PacketBuffer first = new PacketBuffer(Unpooled.buffer());
        PacketBuffer second = new PacketBuffer(Unpooled.buffer());
        try {
            original.encode(first);
            decoded.decode(first);
            assertFalse(first.isReadable());
            decoded.encode(second);
            first.readerIndex(0);
            assertEquals(first, second);
        } finally {
            first.release();
            second.release();
        }
    }
}
