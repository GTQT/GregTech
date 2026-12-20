package gregtech.api.pattern.element;

import gregtech.api.pattern.StructurePieceKey;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FormedStructureMetadataTest {

    @Test
    void defensivelyFreezesMutableBlockPosAndClonesRepeatArrays() {
        int[] reps = new int[]{2, 4};
        Map<String, int[]> repeatsMap = new HashMap<>();
        repeatsMap.put("wing", reps);
        BlockPos.MutableBlockPos mutableCenter = new BlockPos.MutableBlockPos(1, 2, 3);
        Map<String, BlockPos> centers = new HashMap<>();
        centers.put("wing", mutableCenter);
        Map<String, Integer> channels = new HashMap<>();
        channels.put("height", 5);

        FormedStructureMetadata meta = FormedStructureMetadata.fromCheckResult(repeatsMap, channels, centers);
        reps[0] = 99;
        mutableCenter.setPos(9, 9, 9);

        StructurePieceKey key = StructurePieceKey.of("wing");
        assertArrayEquals(new int[]{2, 4}, meta.getPieceRepeats(key));
        assertEquals(4, meta.getPieceRepeat(key, 1));
        assertEquals(0, meta.getPieceRepeat(key, -1));
        assertEquals(0, meta.getPieceRepeat(key, 5));
        assertEquals(new BlockPos(1, 2, 3), meta.getPieceCenter(key));
        assertNull(meta.getPieceCenter("absent"));
        assertEquals(5, meta.getChannelValue("height"));
        assertEquals(0, meta.getChannelValue("absent"));
    }

    @Test
    void rejectsNullKeysAndValuesFailFast() {
        Map<String, int[]> nullRepVal = new HashMap<>();
        nullRepVal.put("a", null);
        assertThrows(NullPointerException.class,
                () -> new FormedStructureMetadata(nullRepVal, Collections.emptyMap()));

        Map<String, Integer> nullChanVal = new HashMap<>();
        nullChanVal.put("c", null);
        assertThrows(NullPointerException.class,
                () -> new FormedStructureMetadata(Collections.emptyMap(), nullChanVal));

        Map<String, BlockPos> nullCenterVal = new HashMap<>();
        nullCenterVal.put("p", null);
        assertThrows(NullPointerException.class,
                () -> new FormedStructureMetadata(Collections.emptyMap(), Collections.emptyMap(), nullCenterVal));
    }

    @Test
    void equalsAndHashCodeCompareArrayAndMapValues() {
        FormedStructureMetadata a = new FormedStructureMetadata(
                Collections.singletonMap("p", new int[]{1, 2}),
                Collections.singletonMap("c", 3),
                Collections.singletonMap("p", new BlockPos(4, 5, 6)));
        FormedStructureMetadata b = new FormedStructureMetadata(
                Collections.singletonMap("p", new int[]{1, 2}),
                Collections.singletonMap("c", 3),
                Collections.singletonMap("p", new BlockPos(4, 5, 6)));
        FormedStructureMetadata c = new FormedStructureMetadata(
                Collections.singletonMap("p", new int[]{1, 9}),
                Collections.singletonMap("c", 3),
                Collections.singletonMap("p", new BlockPos(4, 5, 6)));

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertNotEquals(a, "other");
    }

    @Test
    void twoArgFactoryNbtRoundTripAndEqualityDifferences() {
        FormedStructureMetadata twoArg = FormedStructureMetadata.fromCheckResult(
                Collections.singletonMap("p", new int[]{2, 3}),
                Collections.singletonMap("c", 7));
        NBTTagCompound tag = twoArg.writeToNBT();
        FormedStructureMetadata restored = FormedStructureMetadata.readFromNBT(tag);
        assertEquals(twoArg, restored);
        assertEquals(twoArg, twoArg);
        assertEquals(0, twoArg.getPieceRepeat("missing", 0));
        assertArrayEquals(new int[0], twoArg.getPieceRepeats("missing"));
        assertEquals(Collections.singletonMap("c", 7), twoArg.getChannelValues());

        FormedStructureMetadata diffSize = FormedStructureMetadata.fromCheckResult(
                Collections.emptyMap(), Collections.singletonMap("c", 7));
        FormedStructureMetadata diffChan = FormedStructureMetadata.fromCheckResult(
                Collections.singletonMap("p", new int[]{2, 3}), Collections.singletonMap("c", 9));
        FormedStructureMetadata diffKey = FormedStructureMetadata.fromCheckResult(
                Collections.singletonMap("q", new int[]{2, 3}), Collections.singletonMap("c", 7));
        FormedStructureMetadata withCenter = FormedStructureMetadata.fromCheckResult(
                Collections.singletonMap("p", new int[]{2, 3}),
                Collections.singletonMap("c", 7),
                Collections.singletonMap("p", new BlockPos(1, 2, 3)));
        assertNotEquals(twoArg, diffSize);
        assertNotEquals(twoArg, diffChan);
        assertNotEquals(twoArg, diffKey);
        assertNotEquals(twoArg, withCenter);
        assertEquals(new BlockPos(1, 2, 3), withCenter.getPieceCenter("p"));
    }
}
