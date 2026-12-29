package gregtech.common.mui.prospector;

import gregtech.core.network.packets.PacketProspecting;

import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProspectorResultsTest {

    @Test
    void latePacketsCannotShiftTheGridOrReplaceScannedChunks() {
        PacketProspecting first = new PacketProspecting(-7, -4, -2, 1, -17, 30, ProspectorMode.ORE);
        ProspectorResults results = new ProspectorResults(5, first);
        assertEquals(0, results.add(first, key -> key));
        PacketProspecting moved = new PacketProspecting(-6, -4, -1, 0, -9, 8, ProspectorMode.ORE);
        assertEquals(-1, results.add(moved, key -> key));
        assertNull(results.chunk(1));
        PacketProspecting second = new PacketProspecting(-6, -4, -2, 1, -17, 30, ProspectorMode.ORE);
        assertEquals(1, results.add(second, key -> key));
        assertEquals(-1, results.add(second, key -> key));
        assertEquals(-17, results.grid.blockX);
        assertEquals(30, results.grid.blockZ);
        assertEquals(-6, results.chunk(1).chunkX);
        assertEquals(-4, results.chunk(1).chunkZ);
    }

    @Test
    void localSearchMatchesRegistryAndDisplayNamesInRootLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            PacketProspecting first = new PacketProspecting(0, 0, 0, 0, 0, 0, ProspectorMode.ORE);
            first.addBlock(0, 0, 0, "oreIRON");
            first.addBlock(1, 0, 0, "oreCu");
            ProspectorResults results = new ProspectorResults(5, first);
            results.add(first, key -> key.equals("oreCu") ? "Copper" : "IRON");
            assertEquals("[all]", results.row(0));
            assertEquals("oreCu", results.row(1));
            assertEquals("oreIRON", results.row(2));
            results.filter("OREiron");
            assertEquals("oreIRON", results.row(1));
            results.filter("copPEr");
            assertEquals(2, results.size());
            assertEquals("oreCu", results.row(1));
            results.filter("absent");
            assertEquals(1, results.size());
            assertNull(results.row(1));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void selectedOreUsesSignedAverageIncludingZeroAndMissingIsDistinct() {
        PacketProspecting packet = new PacketProspecting(-1, -1, -1, -1, -1, -1, ProspectorMode.ALL_ORES);
        packet.addBlock(0, 0, 1, "oreIron");
        packet.addBlock(0, -64, 1, "oreCopper");
        packet.addBlock(15, -32, 15, "oreCopper");
        ProspectorResults results = new ProspectorResults(5, packet);
        int index = results.add(PacketProspecting.readPacketData(packet.writePacketData()), key -> key);
        assertEquals(OptionalInt.of(-32), results.sample(index).height());
        assertTrue(results.select("oreIron"));
        assertEquals(OptionalInt.of(0), results.sample(index).height());
        assertTrue(results.select("oreCopper"));
        assertEquals(OptionalInt.of(-48), results.sample(index).height());
        assertEquals(2, results.sample(index).ores().get("oreCopper").count());
        assertEquals(OptionalInt.empty(), results.sample(index + 1).height());
        assertTrue(results.select(ProspectorResults.ALL));
        assertEquals(2, results.sample(index).ores().size());
    }

    @Test
    void doubleClickNeedsSameScannedChunkAndSelectionWithinFourHundredMillis() {
        PacketProspecting packet = new PacketProspecting(1, 0, 0, 0, 8, 7, ProspectorMode.BEDROCK_FLUID);
        packet.addBlock(0, 1, 0, "oil");
        ProspectorResults results = new ProspectorResults(5, packet);
        int index = results.add(packet, key -> key);
        assertFalse(results.doubleClick(index, 10));
        assertFalse(results.doubleClick(index, 410));
        assertTrue(results.doubleClick(index, 809));
        assertFalse(results.doubleClick(index, 810));
        assertTrue(results.select("oil"));
        assertFalse(results.doubleClick(index, 830));
        assertFalse(results.doubleClick(index + 1, 840));
        assertFalse(results.doubleClick(index, 850));
        assertTrue(results.doubleClick(index, 900));
    }

    @Test
    void pollutionAmountsAndChunkMetadataAreNotSearchableResources() {
        for (ProspectorMode mode : new ProspectorMode[] { ProspectorMode.BEDROCK_ORE, ProspectorMode.POLLUTION }) {
            PacketProspecting packet = new PacketProspecting(0, 0, 0, 0, 8, 8, mode);
            packet.addBlock(0, 1, 0, mode == ProspectorMode.POLLUTION ? "55" : "iron,copper");
            packet.addBlock(0, 2, 0, "42");
            packet.addBlock(0, 3, 0, "98");
            packet.addBlock(0, 4, 0, "id");
            ProspectorResults results = new ProspectorResults(5, packet);
            int index = results.add(packet, key -> key);
            assertEquals(mode == ProspectorMode.POLLUTION ? 1 : 2, results.size());
            assertEquals(OptionalInt.empty(), results.sample(index).height());
            assertFalse(results.select("id"));
        }
    }
}
