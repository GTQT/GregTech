package gregtech.core.network.packets;

import gregtech.common.gui.widget.prospector.ProspectorMode;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProspectingCodecTest {

    @Test
    void savedMapsContainOnlyWrittenBytesAndPreserveModeAndOreNames() {
        for (ProspectorMode mode : ProspectorMode.VALUES) {
            PacketProspecting packet = new PacketProspecting(-2, 5, 3, 0, 21, -3, mode);
            packet.addBlock(0, 1, 0, "iron");
            NBTTagCompound saved = packet.writePacketData();
            assertEquals(32 + packet.map.length * packet.map.length + 7, saved.getByteArray("buffer").length);
            PacketProspecting read = PacketProspecting.readPacketData(saved);
            assertEquals(mode, read.mode);
            assertEquals(-2, read.chunkX);
            assertEquals("iron", read.map[0][0].get(1));
            assertTrue(read.ores.contains("iron"));
            assertEquals(saved, read.writePacketData());
        }
    }

    @Test
    void rejectTruncationUnknownModeAndMismatchedEntryCount() {
        NBTTagCompound saved = new NBTTagCompound();
        assertNull(PacketProspecting.readPacketData(saved));
        saved.setByteArray("buffer", new byte[6]);
        assertNull(PacketProspecting.readPacketData(saved));
        byte[] bytes = new byte[33];
        bytes[27] = (byte) ProspectorMode.VALUES.length;
        saved.setByteArray("buffer", bytes);
        assertNull(PacketProspecting.readPacketData(saved));
        bytes[27] = 1;
        bytes[32] = 1;
        assertNull(PacketProspecting.readPacketData(saved));
    }

    @Test
    void bedrockMetadataIsSeparatedFromActualOreNames() {
        for (ProspectorMode mode : ProspectorMode.VALUES) {
            PacketProspecting packet = new PacketProspecting(0, 0, 0, 0, 0, 0, mode);
            packet.addBlock(0, 0, 0, "metadata");
            packet.addBlock(0, 1, 0, "water");
            PacketProspecting read = PacketProspecting.readPacketData(packet.writePacketData());
            assertEquals(mode == ProspectorMode.ORE, packet.ores.contains("metadata"));
            assertEquals(packet.ores, read.ores);
            assertFalse(read.ores.isEmpty());
            assertTrue(read.ores.contains("water"));
            assertEquals("metadata", read.map[0][0].get(0));
        }
    }

    @Test
    void supportsExtendedHeightColumnsAtOrAbove256Entries() {
        PacketProspecting packet = new PacketProspecting(1, 2, 1, 2, 0, 0, ProspectorMode.ORE);
        for (int y = 0; y < 260; y++) {
            packet.addBlock(0, y, 0, "ore_" + y);
        }
        PacketProspecting read = PacketProspecting.readPacketData(packet.writePacketData());
        assertEquals(260, read.map[0][0].size());
        assertEquals("ore_259", read.map[0][0].get(259));
    }

    @Test
    void rejectsTrailingBytesInSavedProspectorBuffer() {
        PacketProspecting packet = new PacketProspecting(0, 0, 0, 0, 0, 0, ProspectorMode.ORE);
        packet.addBlock(0, 1, 0, "iron");
        NBTTagCompound saved = packet.writePacketData();
        byte[] original = saved.getByteArray("buffer");
        byte[] trailing = new byte[original.length + 1];
        System.arraycopy(original, 0, trailing, 0, original.length);
        saved.setByteArray("buffer", trailing);
        assertNull(PacketProspecting.readPacketData(saved));
    }
}
