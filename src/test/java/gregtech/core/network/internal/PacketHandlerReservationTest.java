package gregtech.core.network.internal;

import gregtech.api.metatileentity.MachineBlockHighlighter;
import gregtech.api.network.IClientExecutor;
import gregtech.api.network.INetworkHandler;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.core.CoreModule;
import gregtech.core.network.packets.PacketBlockParticle;
import gregtech.core.network.packets.PacketClipboard;
import gregtech.core.network.packets.PacketClipboardNBTUpdate;
import gregtech.core.network.packets.PacketFluidVeinList;
import gregtech.core.network.packets.PacketItemMouseEvent;
import gregtech.core.network.packets.PacketKeysPressed;
import gregtech.core.network.packets.PacketMultiblockMover;
import gregtech.core.network.packets.PacketNotifyCapeChange;
import gregtech.core.network.packets.PacketPluginSynced;
import gregtech.core.network.packets.PacketRecoverMTE;
import gregtech.core.network.packets.PacketReloadShaders;
import gregtech.core.network.packets.PacketStructureBuildRequest;
import gregtech.core.network.packets.PacketStructureBuildResponse;
import gregtech.core.network.packets.PacketToolbeltSelectionChange;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.mock;

class PacketHandlerReservationTest {

    private static PacketHandler corePackets() {
        PacketHandler handler = new PacketHandler(10);
        CoreModule.registerCorePackets(mock(INetworkHandler.class, delegatesTo(handler)));
        return handler;
    }

    @Test
    void coreRegistrationKeepsEveryLiveWireIdAndLeavesNextIdForAddons() {
        PacketHandler handler = corePackets();
        assertPacket(handler, 4, PacketBlockParticle.class);
        assertPacket(handler, 5, PacketClipboard.class);
        assertPacket(handler, 7, PacketPluginSynced.class);
        assertPacket(handler, 8, PacketRecoverMTE.class);
        assertPacket(handler, 9, PacketKeysPressed.class);
        assertPacket(handler, 10, PacketFluidVeinList.class);
        assertPacket(handler, 11, PacketNotifyCapeChange.class);
        assertPacket(handler, 12, PacketReloadShaders.class);
        assertPacket(handler, 13, PacketClipboardNBTUpdate.class);
        assertPacket(handler, 14, MachineBlockHighlighter.PacketMachineHighlight.class);
        assertPacket(handler, 15, PacketToolbeltSelectionChange.Server.class);
        assertPacket(handler, 16, PacketToolbeltSelectionChange.Client.class);
        assertPacket(handler, 17, PacketMultiblockMover.Server.class);
        assertPacket(handler, 18, PacketMultiblockMover.Client.class);
        assertPacket(handler, 19, PacketStructureBuildRequest.class);
        assertPacket(handler, 20, PacketStructureBuildResponse.class);
        assertPacket(handler, 21, PacketItemMouseEvent.class);
        handler.reservePacketId(22);
    }

    private static void assertPacket(PacketHandler handler, int id, Class<? extends IPacket> packet) {
        assertEquals(NetworkPacketCodecHelper.VALIDATION_OK,
                NetworkPacketCodecHelper.validateRegistration(false, packet));
        assertEquals(id, handler.getPacketId(packet));
        assertSame(packet, handler.getPacketClass(id));
    }

    @Test
    void retiredSlotsStayUnmappedAndRejectBothDirectionsAcrossRegistryGrowth() {
        PacketHandler handler = corePackets();
        for (int id : new int[] { 1, 2, 3, 6 }) {
            assertNull(handler.getPacketClass(id));
            ByteBuf wire = Unpooled.buffer().writeByte(id);
            try {
                assertThrows(IllegalArgumentException.class,
                        () -> NetworkPacketCodecHelper.decodePacket(handler, wire.duplicate(), IServerExecutor.class));
                assertThrows(IllegalArgumentException.class,
                        () -> NetworkPacketCodecHelper.decodePacket(handler, wire.duplicate(), IClientExecutor.class));
            } finally {
                wire.release();
            }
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
