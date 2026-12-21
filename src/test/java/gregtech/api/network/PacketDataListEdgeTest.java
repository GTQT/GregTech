package gregtech.api.network;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketDataListEdgeTest {

    @Test
    void rejectsNullPayloadAndNullSourceListFailFast() {
        PacketDataList list = new PacketDataList();
        assertThrows(NullPointerException.class, () -> list.add(1, null));
        assertThrows(NullPointerException.class, () -> list.addAll(null));
        assertTrue(list.isEmpty());
    }

    @Test
    void selfAddAllDuplicatesEntriesInOrderAcrossResizeBoundary() {
        PacketDataList list = new PacketDataList();
        list.add(10, new byte[] { 1 });
        list.add(20, new byte[] { 2, 3 });
        list.add(30, new byte[] { 4 });
        list.addAll(list);
        assertEquals(6, list.size());

        NBTTagList dumped = list.dumpToNbt();
        assertEquals(6, dumped.tagCount());
        assertArrayEquals(new byte[] { 1 }, dumped.getCompoundTagAt(0).getByteArray("10"));
        assertArrayEquals(new byte[] { 2, 3 }, dumped.getCompoundTagAt(1).getByteArray("20"));
        assertArrayEquals(new byte[] { 4 }, dumped.getCompoundTagAt(2).getByteArray("30"));
        assertArrayEquals(new byte[] { 1 }, dumped.getCompoundTagAt(3).getByteArray("10"));
        assertArrayEquals(new byte[] { 2, 3 }, dumped.getCompoundTagAt(4).getByteArray("20"));
        assertArrayEquals(new byte[] { 4 }, dumped.getCompoundTagAt(5).getByteArray("30"));
    }

    @Test
    void exactInitialCapacityRequiresNoGrowthUntilFifthElement() {
        PacketDataList list = new PacketDataList();
        for (int i = 0; i < 4; i++) {
            list.add(i, new byte[] { (byte) i });
        }
        assertEquals(4, list.size());
        list.add(4, new byte[] { 4 });
        assertEquals(5, list.size());
        NBTTagList dumped = list.dumpToNbt();
        assertEquals(5, dumped.tagCount());
        for (int i = 0; i < 5; i++) {
            NBTTagCompound tag = dumped.getCompoundTagAt(i);
            assertArrayEquals(new byte[] { (byte) i }, tag.getByteArray(Integer.toString(i)));
        }
    }

    @Test
    void addAllIntoEmptyListGrowsDirectlyBeyondInitialCapacity() {
        PacketDataList src = new PacketDataList();
        for (int i = 0; i < 6; i++) {
            src.add(i + 10, new byte[] { (byte) i });
        }
        PacketDataList dest = new PacketDataList();
        dest.addAll(src);
        assertEquals(6, dest.size());
        NBTTagList dumped = dest.dumpToNbt();
        assertEquals(6, dumped.tagCount());
        for (int i = 0; i < 6; i++) {
            assertArrayEquals(new byte[] { (byte) i }, dumped.getCompoundTagAt(i).getByteArray(Integer.toString(i + 10)));
        }
    }

    @Property(tries = 80)
    void dumpPreservesArbitraryOrderDuplicatesAndEmptiesList(
            @ForAll @Size(min = 0, max = 20) List<@IntRange(min = -50, max = 50) Integer> ids) {
        PacketDataList list = new PacketDataList();
        for (int i = 0; i < ids.size(); i++) {
            list.add(ids.get(i), new byte[] { (byte) i, (byte) (ids.get(i) & 0xFF) });
        }
        assertEquals(ids.size(), list.size());
        assertEquals(ids.isEmpty(), list.isEmpty());
        NBTTagList nbt = list.dumpToNbt();
        assertEquals(ids.size(), nbt.tagCount());
        assertTrue(list.isEmpty());
        for (int i = 0; i < ids.size(); i++) {
            byte[] expected = new byte[] { (byte) i, (byte) (ids.get(i) & 0xFF) };
            assertArrayEquals(expected, nbt.getCompoundTagAt(i).getByteArray(Integer.toString(ids.get(i))));
        }
    }
}
