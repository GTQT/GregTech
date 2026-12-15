package gregtech.api.network;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.common.util.Constants;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketDataListTest {

    @Test
    void emptyListDefaultsAndDumpProducesEmptyTagList() {
        PacketDataList list = new PacketDataList();
        assertTrue(list.isEmpty());
        assertEquals(0, list.size());

        NBTTagList dumped = list.dumpToNbt();
        assertEquals(0, dumped.tagCount());
        assertTrue(list.isEmpty());

        list.clear();
        assertTrue(list.isEmpty());
        assertEquals(0, list.size());
    }

    @Test
    void preservesDuplicateDiscriminatorsAndFifoOrderAcrossGrowth() {
        PacketDataList list = new PacketDataList();
        int[] discriminators = {
                7, 7, -1, 7, 0, Integer.MIN_VALUE, Integer.MAX_VALUE, -1, 42, 7
        };
        byte[][] payloads = {
                { 1 }, { 2, 3 }, {}, { 4, 5, 6 }, { 0 },
                { -128, 127 }, { 9, 8, 7, 6 }, { 11 }, { 12, 13 }, { 14 }
        };

        for (int i = 0; i < discriminators.length; i++) {
            list.add(discriminators[i], payloads[i]);
        }

        assertFalse(list.isEmpty());
        assertEquals(discriminators.length, list.size());

        NBTTagList dumped = list.dumpToNbt();
        assertEquals(discriminators.length, dumped.tagCount());
        for (int i = 0; i < discriminators.length; i++) {
            assertEntry(dumped.getCompoundTagAt(i), discriminators[i], payloads[i]);
        }
    }

    @Test
    void addAllGrowsDirectlyAndLeavesSourceListIntact() {
        PacketDataList dest = new PacketDataList();
        dest.add(1, new byte[] { 10 });
        dest.add(2, new byte[] { 20 });

        PacketDataList empty = new PacketDataList();
        dest.addAll(empty);
        assertEquals(2, dest.size());

        PacketDataList src = new PacketDataList();
        for (int i = 0; i < 7; i++) {
            src.add(100 + (i % 2), new byte[] { (byte) (30 + i) });
        }

        dest.addAll(src);
        assertEquals(9, dest.size());
        assertEquals(7, src.size());
        assertFalse(src.isEmpty());

        NBTTagList destNbt = dest.dumpToNbt();
        assertEquals(9, destNbt.tagCount());
        assertEntry(destNbt.getCompoundTagAt(0), 1, new byte[] { 10 });
        assertEntry(destNbt.getCompoundTagAt(1), 2, new byte[] { 20 });
        for (int i = 0; i < 7; i++) {
            assertEntry(destNbt.getCompoundTagAt(2 + i), 100 + (i % 2), new byte[] { (byte) (30 + i) });
        }

        NBTTagList srcNbt = src.dumpToNbt();
        assertEquals(7, srcNbt.tagCount());
        for (int i = 0; i < 7; i++) {
            assertEntry(srcNbt.getCompoundTagAt(i), 100 + (i % 2), new byte[] { (byte) (30 + i) });
        }
    }

    @Test
    void clearResetsListAndAllowsCleanReuse() {
        PacketDataList list = new PacketDataList();
        for (int i = 0; i < 6; i++) {
            list.add(i, new byte[] { (byte) i });
        }
        assertEquals(6, list.size());

        list.clear();
        assertTrue(list.isEmpty());
        assertEquals(0, list.size());
        assertEquals(0, list.dumpToNbt().tagCount());

        list.add(55, new byte[] { 7, 8 });
        list.add(55, new byte[] { 9 });
        assertEquals(2, list.size());

        NBTTagList dumped = list.dumpToNbt();
        assertEquals(2, dumped.tagCount());
        assertEntry(dumped.getCompoundTagAt(0), 55, new byte[] { 7, 8 });
        assertEntry(dumped.getCompoundTagAt(1), 55, new byte[] { 9 });
    }

    @Test
    void dumpToNbtEmptiesListRoundTripsThroughPacketBufferAndSupportsReuse() throws IOException {
        PacketDataList list = new PacketDataList();
        list.add(3, new byte[] { 1, 2 });
        list.add(3, new byte[] { 3, 4 });
        list.add(-5, new byte[] { 9 });

        NBTTagCompound packetTag = new NBTTagCompound();
        packetTag.setTag("d", list.dumpToNbt());
        assertTrue(list.isEmpty());
        assertEquals(0, list.size());
        assertEquals(0, list.dumpToNbt().tagCount());

        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
        try {
            buffer.writeCompoundTag(packetTag);
            NBTTagCompound decoded = buffer.readCompoundTag();
            assertNotNull(decoded);
            assertFalse(buffer.isReadable());

            NBTTagList restored = decoded.getTagList("d", Constants.NBT.TAG_COMPOUND);
            assertEquals(3, restored.tagCount());
            assertEntry(restored.getCompoundTagAt(0), 3, new byte[] { 1, 2 });
            assertEntry(restored.getCompoundTagAt(1), 3, new byte[] { 3, 4 });
            assertEntry(restored.getCompoundTagAt(2), -5, new byte[] { 9 });
        } finally {
            buffer.release();
        }

        list.add(99, new byte[] { 0x7F });
        NBTTagList reused = list.dumpToNbt();
        assertEquals(1, reused.tagCount());
        assertEntry(reused.getCompoundTagAt(0), 99, new byte[] { 0x7F });
    }

    private static void assertEntry(NBTTagCompound entryTag, int expectedDiscriminator, byte[] expectedData) {
        String key = Integer.toString(expectedDiscriminator);
        assertEquals(Collections.singleton(key), entryTag.getKeySet());
        assertArrayEquals(expectedData, entryTag.getByteArray(key));
    }
}
