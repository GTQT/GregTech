package gregtech.api.capability.impl.miner;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static gregtech.api.capability.impl.miner.MinerScanMath.canMineThisTick;
import static gregtech.api.capability.impl.miner.MinerScanMath.chunkOriginCoord;
import static gregtech.api.capability.impl.miner.MinerScanMath.clampedDropCount;
import static gregtech.api.capability.impl.miner.MinerScanMath.nextCursorX;
import static gregtech.api.capability.impl.miner.MinerScanMath.nextCursorY;
import static gregtech.api.capability.impl.miner.MinerScanMath.nextCursorZ;
import static gregtech.api.capability.impl.miner.MinerScanMath.parseBlockSpecId;
import static gregtech.api.capability.impl.miner.MinerScanMath.parseBlockSpecMeta;
import static gregtech.api.capability.impl.miner.MinerScanMath.shouldScanCell;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinerScanMathTest {

    @Property
    void chunkOriginCoordIsAlignedAndMatchesChunkOffset(
            @ForAll @IntRange(min = -1_000_000, max = 1_000_000) int originBlock,
            @ForAll @IntRange(min = 0, max = 10_000) int radius) {
        int start = chunkOriginCoord(originBlock, radius);
        assertEquals(0, Math.floorMod(start, 16));
        int expectedChunk = (originBlock >> 4) - (radius / 16);
        assertEquals(expectedChunk * 16, start);
        assertTrue(start <= originBlock - (radius / 16) * 16);
        assertTrue(start > originBlock - (radius / 16) * 16 - 16);
    }

    @Property
    void clampedDropCountMatchesBigInteger(@ForAll int base, @ForAll int bonus) {
        int actual = clampedDropCount(base, bonus);
        if (base <= 0) {
            assertEquals(0, actual);
        } else if (bonus <= 0) {
            assertEquals(base, actual);
        } else {
            BigInteger expected = BigInteger.valueOf(base)
                    .add(BigInteger.valueOf(base).multiply(BigInteger.valueOf(bonus)));
            assertEquals(expected.min(BigInteger.valueOf(Integer.MAX_VALUE)).intValue(), actual);
        }
    }

    @Test
    void parseBlockSpecIdAndMetaHandleValidAndMalformedSpecs() {
        assertNull(parseBlockSpecId(null));
        assertNull(parseBlockSpecId(""));
        assertNull(parseBlockSpecId("cobblestone"));
        assertNull(parseBlockSpecId(":stone"));
        assertNull(parseBlockSpecId("minecraft:"));
        assertNull(parseBlockSpecId("minecraft::2"));
        assertEquals("minecraft:stone", parseBlockSpecId("minecraft:stone"));
        assertEquals("minecraft:stone", parseBlockSpecId("minecraft:stone:3"));
        assertEquals("minecraft:stone", parseBlockSpecId("minecraft:stone:3:extra"));
        assertEquals(-1, parseBlockSpecMeta(null));
        assertEquals(-1, parseBlockSpecMeta("minecraft:stone"));
        assertEquals(-1, parseBlockSpecMeta("minecraft:stone:"));
        assertEquals(-1, parseBlockSpecMeta("minecraft:stone:abc"));
        assertEquals(-1, parseBlockSpecMeta("minecraft:stone:16"));
        assertEquals(-1, parseBlockSpecMeta("minecraft:stone:-1"));
        assertEquals(0, parseBlockSpecMeta("minecraft:stone:0"));
        assertEquals(15, parseBlockSpecMeta("minecraft:stone:15"));
        assertEquals(3, parseBlockSpecMeta("minecraft:stone:3:extra"));
    }

    @Test
    void cursorSteppingTracesFullTwoLayerWindowWithoutSkippingOrWrapping() {
        int x = 0;
        int y = 2;
        int z = 0;
        int scanned = 0;
        int steps = 0;
        while (y > 0 && steps++ < 40) {
            if (shouldScanCell(x, z, 0, 0, 0)) {
                scanned++;
            }
            int nx = nextCursorX(x, z, 0, 0, 0);
            int nz = nextCursorZ(x, z, 0, 0, 0);
            int ny = nextCursorY(x, y, z, 0, 0, 0);
            x = nx;
            z = nz;
            y = ny;
        }
        assertEquals(2, scanned);
        assertEquals(0, y);
        assertEquals(0, x);
        assertEquals(0, z);
    }

    @Test
    void canMineThisTickAndOverflowBoundariesStaySafe() {
        assertFalse(canMineThisTick(0L, 0));
        assertFalse(canMineThisTick(0L, -5));
        assertTrue(canMineThisTick(0L, 20));
        assertTrue(canMineThisTick(40L, 20));
        assertFalse(canMineThisTick(19L, 20));
        assertEquals(Integer.MIN_VALUE, chunkOriginCoord(Integer.MIN_VALUE, Integer.MAX_VALUE));
        assertEquals(-16, chunkOriginCoord(-1, 0));
        assertEquals(0, chunkOriginCoord(16, 16));
        assertEquals(Integer.MAX_VALUE - 1, nextCursorX(Integer.MAX_VALUE, 0, Integer.MAX_VALUE - 1, 0, 1));
        assertEquals(1, nextCursorZ(Integer.MAX_VALUE, 0, Integer.MAX_VALUE - 1, 0, 1));
        assertEquals(Integer.MAX_VALUE - 1, nextCursorZ(Integer.MAX_VALUE, Integer.MAX_VALUE, 0, Integer.MAX_VALUE - 1, 1));
        assertEquals(4, nextCursorY(Integer.MAX_VALUE, 5, Integer.MAX_VALUE, 0, Integer.MAX_VALUE - 1, 1));
        assertEquals(5, nextCursorY(0, 5, Integer.MAX_VALUE, 0, Integer.MAX_VALUE - 1, 1));
        assertEquals(0, nextCursorY(0, 0, 5, 0, 0, 1));
        assertEquals(Integer.MAX_VALUE, clampedDropCount(100, Integer.MAX_VALUE));
    }

    @Test
    void nonZeroOriginsKillWindowAndCursorReturnMutants() {
        assertTrue(shouldScanCell(10, 20, 10, 20, 1));
        assertTrue(shouldScanCell(12, 22, 10, 20, 1));
        assertFalse(shouldScanCell(13, 20, 10, 20, 1));
        assertFalse(shouldScanCell(10, 23, 10, 20, 1));
        assertFalse(shouldScanCell(9, 20, 10, 20, 1));
        assertFalse(shouldScanCell(10, 19, 10, 20, 1));
        assertEquals(11, nextCursorX(11, 23, 10, 20, 1));
        assertEquals(12, nextCursorX(11, 20, 10, 20, 1));
        assertEquals(10, nextCursorX(13, 20, 10, 20, 1));
        assertEquals(20, nextCursorZ(11, 23, 10, 20, 1));
        assertEquals(21, nextCursorZ(13, 20, 10, 20, 1));
        assertEquals(21, nextCursorZ(11, 21, 10, 20, 1));
        assertEquals("a:b", parseBlockSpecId("a:b"));
        assertEquals(0, parseBlockSpecMeta("a:b:0"));
        assertEquals(15, parseBlockSpecMeta("a:b:15"));
        assertEquals(-1, parseBlockSpecMeta("a::1"));
        assertEquals(-1, parseBlockSpecMeta("a:b:"));
    }
}
