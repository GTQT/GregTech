package gregtech.core.network.internal;

import gregtech.api.network.IClientExecutor;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;

import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkPacketCodecHelperTest {

    @Test
    void packetHandlerAssignsSequentialIdsAfterReservationsAndRejectsNullOrDuplicateRegistration() {
        assertNotNull(PacketHandler.getInstance());
        PacketHandler handler = new PacketHandler(4);
        for (int id = 1; id <= 3; id++) handler.reservePacketId(id);
        handler.registerPacket(ServerOnlyPacket.class);
        handler.registerPacket(ClientOnlyPacket.class);

        assertEquals(4, handler.getPacketId(ServerOnlyPacket.class));
        assertEquals(5, handler.getPacketId(ClientOnlyPacket.class));
        assertEquals(ServerOnlyPacket.class, handler.getPacketClass(4));
        assertEquals(ClientOnlyPacket.class, handler.getPacketClass(5));
        assertEquals(-1, handler.getPacketId(NoExecutorPacket.class));
        assertNull(handler.getPacketClass(99));

        assertThrows(IllegalArgumentException.class, () -> handler.registerPacket(null));
        assertThrows(IllegalArgumentException.class, () -> handler.registerPacket(ServerOnlyPacket.class));
        assertEquals(4, handler.getPacketId(ServerOnlyPacket.class));
    }

    @Test
    void validateRegistrationEnforcesPreInitAndSingleSideExecutorContract() {
        assertEquals(NetworkPacketCodecHelper.VALIDATION_OK,
                NetworkPacketCodecHelper.validateRegistration(false, ServerOnlyPacket.class));
        assertEquals(NetworkPacketCodecHelper.VALIDATION_OK,
                NetworkPacketCodecHelper.validateRegistration(false, ClientOnlyPacket.class));
        assertEquals(NetworkPacketCodecHelper.VALIDATION_PAST_PRE_INIT,
                NetworkPacketCodecHelper.validateRegistration(true, ServerOnlyPacket.class));
        assertEquals(NetworkPacketCodecHelper.VALIDATION_NULL_CLASS,
                NetworkPacketCodecHelper.validateRegistration(false, null));
        assertEquals(NetworkPacketCodecHelper.VALIDATION_BOTH_EXECUTORS,
                NetworkPacketCodecHelper.validateRegistration(false, DualExecutorPacket.class));
        assertEquals(NetworkPacketCodecHelper.VALIDATION_NO_EXECUTOR,
                NetworkPacketCodecHelper.validateRegistration(false, NoExecutorPacket.class));
    }

    @Test
    void encodeAndDecodeRoundTripValidRegisteredPackets() throws Exception {
        PacketHandler handler = new PacketHandler(4);
        handler.registerPacket(ServerOnlyPacket.class);
        handler.registerPacket(ClientOnlyPacket.class);

        PacketBuffer serverWire = NetworkPacketCodecHelper.encodePacket(handler, new ServerOnlyPacket(42));
        PacketBuffer clientWire = NetworkPacketCodecHelper.encodePacket(handler, new ClientOnlyPacket(-7));
        try {
            IPacket sDecoded = NetworkPacketCodecHelper.decodePacket(handler, serverWire, IServerExecutor.class);
            IPacket cDecoded = NetworkPacketCodecHelper.decodePacket(handler, clientWire, IClientExecutor.class);
            assertTrue(sDecoded instanceof ServerOnlyPacket);
            assertEquals(42, ((ServerOnlyPacket) sDecoded).value);
            assertTrue(cDecoded instanceof ClientOnlyPacket);
            assertEquals(-7, ((ClientOnlyPacket) cDecoded).value);
        } finally {
            serverWire.release();
            clientWire.release();
        }
    }

    @Test
    void encodeRejectsNullUnregisteredAndFailingEncoderCleanly() {
        PacketHandler handler = new PacketHandler(4);
        handler.registerPacket(FailingEncodePacket.class);
        assertThrows(IllegalArgumentException.class, () -> NetworkPacketCodecHelper.encodePacket(handler, null));
        assertThrows(IllegalArgumentException.class,
                () -> NetworkPacketCodecHelper.encodePacket(handler, new ServerOnlyPacket(1)));
        assertThrows(IllegalStateException.class,
                () -> NetworkPacketCodecHelper.encodePacket(handler, new FailingEncodePacket()));
    }

    @Test
    void decodeRejectsUnknownIdWrongExecutorSideAndTrailingBytes() {
        PacketHandler handler = new PacketHandler(4);
        handler.registerPacket(ServerOnlyPacket.class);
        PacketBuffer wire = NetworkPacketCodecHelper.encodePacket(handler, new ServerOnlyPacket(5));
        ByteBuf unknown = Unpooled.buffer();
        try {
            assertThrows(IllegalArgumentException.class,
                    () -> NetworkPacketCodecHelper.decodePacket(handler, wire.duplicate(), IClientExecutor.class));
            wire.writeByte(0x7F);
            assertThrows(DecoderException.class,
                    () -> NetworkPacketCodecHelper.decodePacket(handler, wire, IServerExecutor.class));
            new PacketBuffer(unknown).writeVarInt(999);
            assertThrows(IllegalArgumentException.class,
                    () -> NetworkPacketCodecHelper.decodePacket(handler, unknown, IServerExecutor.class));
        } finally {
            wire.release();
            unknown.release();
        }
    }

    public static final class ServerOnlyPacket implements IPacket, IServerExecutor {

        int value;

        public ServerOnlyPacket() {}

        ServerOnlyPacket(int value) {
            this.value = value;
        }

        @Override
        public void encode(PacketBuffer buf) {
            buf.writeVarInt(value);
        }

        @Override
        public void decode(PacketBuffer buf) {
            value = buf.readVarInt();
        }

        @Override
        public void executeServer(NetHandlerPlayServer handler) {}
    }

    public static final class ClientOnlyPacket implements IPacket, IClientExecutor {

        int value;

        public ClientOnlyPacket() {}

        ClientOnlyPacket(int value) {
            this.value = value;
        }

        @Override
        public void encode(PacketBuffer buf) {
            buf.writeVarInt(value);
        }

        @Override
        public void decode(PacketBuffer buf) {
            value = buf.readVarInt();
        }

        @Override
        public void executeClient(NetHandlerPlayClient handler) {}
    }

    public static final class DualExecutorPacket implements IPacket, IServerExecutor, IClientExecutor {

        @Override
        public void encode(PacketBuffer buf) {}

        @Override
        public void decode(PacketBuffer buf) {}

        @Override
        public void executeServer(NetHandlerPlayServer handler) {}

        @Override
        public void executeClient(NetHandlerPlayClient handler) {}
    }

    public static final class NoExecutorPacket implements IPacket {

        @Override
        public void encode(PacketBuffer buf) {}

        @Override
        public void decode(PacketBuffer buf) {}
    }

    public static final class FailingEncodePacket implements IPacket, IServerExecutor {

        @Override
        public void encode(PacketBuffer buf) {
            throw new IllegalStateException("boom");
        }

        @Override
        public void decode(PacketBuffer buf) {}

        @Override
        public void executeServer(NetHandlerPlayServer handler) {}
    }
}
