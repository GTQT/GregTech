package gregtech.api.util.random;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SplitMix64AndUtilTest {

    @Test
    void splitMix64MatchesSeededGoldenSequence() {
        SplitMix64Random sm = new SplitMix64Random(1L);
        assertEquals(2973750756608955175L, sm.nextLong());
        assertEquals(-924848670, sm.nextInt());
        assertEquals(44, sm.nextInt(100));
        assertEquals(41L, sm.nextLong(100L));
        assertEquals(0x1.fa15159b64655p-1, sm.nextDouble());
        assertEquals(0x1.e76c18p-3f, sm.nextFloat());
        assertEquals(true, sm.nextBoolean());
        byte[] bytes = new byte[10];
        sm.nextBytes(bytes);
        assertArrayEquals(new byte[] { -22, 36, 116, -10, -40, 16, 36, 90, -2, -82 }, bytes);
        sm.setState(42L);
        assertEquals(-4767286540954276203L, sm.nextLong());
    }

    @Test
    void splitMix64ReproducesSequenceAndCoversSetStateAndBounds() {
        SplitMix64Random a = new SplitMix64Random(12345L);
        SplitMix64Random b = new SplitMix64Random();
        b.setSeed(12345L);
        assertEquals(a.nextLong(), b.nextLong());
        assertEquals(a.nextInt(), b.nextInt());
        assertEquals(a.nextInt(16), b.nextInt(16));
        assertEquals(a.nextLong(100L), b.nextLong(100L));
        a.setState(99L);
        b.setState(99L);
        byte[] ba = new byte[11];
        byte[] bb = new byte[11];
        a.nextBytes(ba);
        b.nextBytes(bb);
        assertArrayEquals(ba, bb);
        assertThrows(IllegalArgumentException.class, () -> a.nextLong(0L));
        assertThrows(IllegalArgumentException.class, () -> a.nextLong(-5L));
        assertNotEquals(Util.randomSeed(), Util.randomSeed());
    }

    @Test
    void splitMix64CoversPowerOfTwoNonPowerOfTwoAndPrimitives() {
        SplitMix64Random rng = new SplitMix64Random(7L);
        boolean sawTrue = false;
        boolean sawFalse = false;
        for (int i = 0; i < 64; i++) {
            boolean flag = rng.nextBoolean();
            sawTrue |= flag;
            sawFalse |= !flag;
            assertTrue(rng.nextLong(8L) >= 0L && rng.nextLong(8L) < 8L);
            assertTrue(rng.nextLong(Long.MAX_VALUE / 2 + 1) >= 0L);
        }
        assertTrue(sawTrue && sawFalse);
    }

    @Property
    void splitMix64OutputsStayInUnitAndRequestedBounds(@ForAll long seed,
                                                       @ForAll @LongRange(min = 1, max = 1_000_000L) long bound,
                                                       @ForAll @IntRange(min = 1, max = 1000) int intBound) {
        SplitMix64Random rng = new SplitMix64Random(seed);
        long l = rng.nextLong(bound);
        int i = rng.nextInt(intBound);
        double d = rng.nextDouble();
        float f = rng.nextFloat();
        assertTrue(l >= 0L && l < bound);
        assertTrue(i >= 0 && i < intBound);
        assertTrue(d >= 0.0 && d < 1.0);
        assertTrue(f >= 0.0f && f < 1.0f);
    }
}
