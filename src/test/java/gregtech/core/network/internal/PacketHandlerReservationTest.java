package gregtech.core.network.internal;

import gregtech.api.network.IServerExecutor;
import gregtech.core.network.packets.PacketClipboard;
import gregtech.core.network.packets.PacketClipboardNBTUpdate;
import gregtech.core.network.packets.PacketPluginSynced;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PacketHandlerReservationTest {

    @Test
    void retiredClipboardSlotStaysUnmappedAcrossRegistryGrowth() {
        PacketHandler handler = new PacketHandler(10);
        for (int id = 1; id <= 4; id++) handler.reservePacketId(id);
        handler.registerPacket(PacketClipboard.class);
        handler.reservePacketId(6);
        handler.registerPacket(PacketPluginSynced.class);
        for (int id = 8; id <= 12; id++) handler.reservePacketId(id);
        handler.registerPacket(PacketClipboardNBTUpdate.class);

        assertEquals(5, handler.getPacketId(PacketClipboard.class));
        assertNull(handler.getPacketClass(6));
        assertEquals(7, handler.getPacketId(PacketPluginSynced.class));
        assertSame(PacketClipboardNBTUpdate.class, handler.getPacketClass(13));
        ByteBuf wire = Unpooled.buffer().writeByte(6);
        try {
            assertThrows(IllegalArgumentException.class,
                    () -> NetworkPacketCodecHelper.decodePacket(handler, wire, IServerExecutor.class));
        } finally {
            wire.release();
        }
    }

    @Test
    void rejectedReservationLeavesNextIdUnchanged() {
        PacketHandler handler = new PacketHandler(4);
        assertThrows(IllegalStateException.class, () -> handler.reservePacketId(2));
        handler.registerPacket(PacketClipboard.class);
        assertEquals(1, handler.getPacketId(PacketClipboard.class));
        assertThrows(IllegalStateException.class, () -> handler.reservePacketId(1));
        handler.reservePacketId(2);
        assertThrows(IllegalStateException.class, () -> handler.reservePacketId(2));
        handler.registerPacket(PacketPluginSynced.class);
        assertNull(handler.getPacketClass(2));
        assertEquals(3, handler.getPacketId(PacketPluginSynced.class));
    }
}
