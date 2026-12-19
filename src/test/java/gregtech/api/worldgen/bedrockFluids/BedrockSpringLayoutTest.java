package gregtech.api.worldgen.bedrockFluids;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockSpringLayoutTest {

    @Test
    void isCenterChunkMatchesVeinGridMidpointOnBothSigns() {
        assertTrue(BedrockSpringLayout.isCenterChunk(4, 4));
        assertTrue(BedrockSpringLayout.isCenterChunk(12, 4));
        assertTrue(BedrockSpringLayout.isCenterChunk(-4, -4));
        assertTrue(BedrockSpringLayout.isCenterChunk(-12, 4));
        assertFalse(BedrockSpringLayout.isCenterChunk(3, 4));
        assertFalse(BedrockSpringLayout.isCenterChunk(4, 5));
        assertFalse(BedrockSpringLayout.isCenterChunk(0, 0));
        assertFalse(BedrockSpringLayout.isCenterChunk(-5, -4));
        assertFalse(BedrockSpringLayout.isCenterChunk(-4, -3));
    }

    @Test
    void springSeedMatchesExpectedDeterministicFormula() {
        long seed = 9876543210L;
        long expected = 31L * 31 * (-3) + 5 * 31L + Long.hashCode(seed);
        assertEquals(expected, BedrockSpringLayout.springSeed(seed, -3, 5));
        assertNotEquals(
                BedrockSpringLayout.springSeed(seed, 1, 2),
                BedrockSpringLayout.springSeed(seed, 2, 1));
    }

    @Test
    void sampleSpringCountSpansClosedIntervalTwelveToSixteen() {
        Random random = new Random(42L);
        int minSeen = Integer.MAX_VALUE;
        int maxSeen = Integer.MIN_VALUE;
        for (int i = 0; i < 200; i++) {
            int count = BedrockSpringLayout.sampleSpringCount(random);
            assertTrue(count >= BedrockSpringLayout.MIN_SPRINGS);
            assertTrue(count <= BedrockSpringLayout.MAX_SPRINGS);
            minSeen = Math.min(minSeen, count);
            maxSeen = Math.max(maxSeen, count);
        }
        assertEquals(12, minSeen);
        assertEquals(16, maxSeen);
    }

    @Test
    void sampleGaussianOffsetRejectsValuesOutsideBoundsAndAcceptsBoundaries() {
        Random scripted = new Random(0L) {
            private final double[] values = { 5.0, -5.0, 2.34, -2.34 };
            private int idx;

            @Override
            public double nextGaussian() {
                return values[idx++];
            }
        };
        assertEquals(7, BedrockSpringLayout.sampleGaussianOffset(scripted));
        assertEquals(-7, BedrockSpringLayout.sampleGaussianOffset(scripted));
    }

    @Test
    void generateUniqueOffsetsRejectsDuplicateCoordsAndValidatesCount() {
        Random scripted = new Random(0L) {
            private final double[] values = { 0.0, 0.0, 0.0, 0.0, 1.0, -1.0 };
            private int idx;

            @Override
            public double nextGaussian() {
                return values[idx++];
            }
        };
        long[] offsets = BedrockSpringLayout.generateUniqueOffsets(scripted, 2);
        assertEquals(2, offsets.length);
        assertEquals(0, BedrockSpringLayout.unpackDx(offsets[0]));
        assertEquals(0, BedrockSpringLayout.unpackDz(offsets[0]));
        assertEquals(3, BedrockSpringLayout.unpackDx(offsets[1]));
        assertEquals(-3, BedrockSpringLayout.unpackDz(offsets[1]));

        assertEquals(0, BedrockSpringLayout.generateUniqueOffsets(new Random(1L), 0).length);
        assertThrows(IllegalArgumentException.class, () -> BedrockSpringLayout.generateUniqueOffsets(new Random(1L), -1));
        assertThrows(IllegalArgumentException.class, () -> BedrockSpringLayout.generateUniqueOffsets(new Random(1L), 226));
    }

    @Test
    void generateUniqueOffsetsFillsAllCellsAndStaysDeterministic() {
        long[] first = BedrockSpringLayout.generateUniqueOffsets(new Random(7L), 16);
        long[] second = BedrockSpringLayout.generateUniqueOffsets(new Random(7L), 16);
        assertArrayEquals(first, second);

        LongSet unique = new LongOpenHashSet();
        for (long packed : first) {
            int dx = BedrockSpringLayout.unpackDx(packed);
            int dz = BedrockSpringLayout.unpackDz(packed);
            assertTrue(dx >= -7 && dx <= 7);
            assertTrue(dz >= -7 && dz <= 7);
            assertTrue(unique.add(packed));
        }
        assertEquals(16, unique.size());
    }

    @Test
    void packAndUnpackPreserveSignedEndpoints() {
        int[] samples = { -7, -1, 0, 1, 7, Integer.MIN_VALUE, Integer.MAX_VALUE };
        for (int dx : samples) {
            for (int dz : samples) {
                long packed = (long) dx << 32 | (dz & 0xFFFFFFFFL);
                assertEquals(dx, BedrockSpringLayout.unpackDx(packed));
                assertEquals(dz, BedrockSpringLayout.unpackDz(packed));
            }
        }
    }
}
