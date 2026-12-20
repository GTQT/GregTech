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

class XoShiRoPrngTest {

    @Test
    void xoro128MatchesSeededGoldenSequenceAndJumps() {
        XoRoShiRo128PlusRandom x1 = new XoRoShiRo128PlusRandom(1L);
        assertEquals(-4059250227533469607L, x1.nextLong());
        assertEquals(999058244, x1.nextInt());
        assertEquals(15, x1.nextInt(100));
        assertEquals(70L, x1.nextLong(100L));
        assertEquals(0x1.ac4747c9bd3f3p-1, x1.nextDouble());
        assertEquals(0x1.78f33f810ec6ap-1, x1.nextDoubleFast());
        assertEquals(0x1.fb1568p-3f, x1.nextFloat());
        assertEquals(true, x1.nextBoolean());
        byte[] bytes = new byte[10];
        x1.nextBytes(bytes);
        assertArrayEquals(new byte[] { 65, 102, -34, -96, 42, -42, -108, -122, -59, 75 }, bytes);
        assertEquals(6623268894777169699L, new XoRoShiRo128PlusRandom(1L).jump().nextLong());
        assertEquals(-270008633028076857L, new XoRoShiRo128PlusRandom(1L).longJump().nextLong());
        XoRoShiRo128PlusRandom parent = new XoRoShiRo128PlusRandom(1L);
        XoRoShiRo128PlusRandom child = parent.split();
        assertEquals(4290922486731001101L, parent.nextLong());
        assertEquals(184442703465563170L, child.nextLong());
    }

    @Test
    void xoshiro256MatchesSeededGoldenSequenceAndJumps() {
        XoShiRo256PlusPlusRandom x2 = new XoShiRo256PlusPlusRandom(1L);
        assertEquals(-2416720186680344977L, x2.nextLong());
        assertEquals(1578952840, x2.nextInt());
        assertEquals(94, x2.nextInt(100));
        assertEquals(45L, x2.nextLong(100L));
        assertEquals(0x1.7d554b8705ae4p-3, x2.nextDouble());
        assertEquals(0x1.b8008b4994f48p-1, x2.nextDoubleFast());
        assertEquals(0x1.0d143cp-2f, x2.nextFloat());
        assertEquals(false, x2.nextBoolean());
        byte[] bytes = new byte[10];
        x2.nextBytes(bytes);
        assertArrayEquals(new byte[] { 44, 79, 88, -47, -59, -45, -89, 127, 35, 56 }, bytes);
        assertEquals(-898319333871190606L, new XoShiRo256PlusPlusRandom(1L).jump().nextLong());
        assertEquals(-6476546275914614699L, new XoShiRo256PlusPlusRandom(1L).longJump().nextLong());
        XoShiRo256PlusPlusRandom parent = new XoShiRo256PlusPlusRandom(1L);
        XoShiRo256PlusPlusRandom child = parent.split();
        assertEquals(-4394422291566630776L, parent.nextLong());
        assertEquals(-5146608888073179692L, child.nextLong());
    }

    @Test
    void xoro128CopyJumpLongJumpSplitAndStateContractsWork() {
        XoRoShiRo128PlusRandom a = new XoRoShiRo128PlusRandom(101L);
        XoRoShiRo128PlusRandom b = a.copy();
        assertEquals(a.nextLong(), b.nextLong());
        assertEquals(a.nextInt(), b.nextInt());
        assertEquals(a.nextInt(16), b.nextInt(16));
        assertEquals(a.nextDoubleFast(), b.nextDoubleFast());
        byte[] ba = new byte[10];
        byte[] bb = new byte[10];
        a.nextBytes(ba);
        b.nextBytes(bb);
        assertArrayEquals(ba, bb);
        long beforeJump = a.copy().nextLong();
        assertNotEquals(beforeJump, a.jump().nextLong());
        assertNotEquals(a.copy().nextLong(), a.longJump().nextLong());
        XoRoShiRo128PlusRandom split = a.split();
        assertNotEquals(a.nextLong(), split.nextLong());
        a.setState(new long[] { 1L, 2L });
        assertEquals(3L, a.nextLong());
        assertThrows(IllegalArgumentException.class, () -> a.setState(new long[] { 1L }));
        assertThrows(IllegalArgumentException.class, () -> a.nextLong(0L));
        assertTrue(new XoRoShiRo128PlusRandom().nextDouble() >= 0.0);
    }

    @Test
    void xoshiro256CopyJumpLongJumpSplitAndStateContractsWork() {
        XoShiRo256PlusPlusRandom a = new XoShiRo256PlusPlusRandom(202L);
        XoShiRo256PlusPlusRandom b = a.copy();
        assertEquals(a.nextLong(), b.nextLong());
        assertEquals(a.nextInt(), b.nextInt());
        assertEquals(a.nextInt(16), b.nextInt(16));
        assertEquals(a.nextDoubleFast(), b.nextDoubleFast());
        byte[] ba = new byte[13];
        byte[] bb = new byte[13];
        a.nextBytes(ba);
        b.nextBytes(bb);
        assertArrayEquals(ba, bb);
        long beforeJump = a.copy().nextLong();
        assertNotEquals(beforeJump, a.jump().nextLong());
        assertNotEquals(a.copy().nextLong(), a.longJump().nextLong());
        XoShiRo256PlusPlusRandom split = a.split();
        assertNotEquals(a.nextLong(), split.nextLong());
        a.setState(new long[] { 1L, 2L, 3L, 4L });
        b.setState(1L, 2L, 3L, 4L);
        assertEquals(a.nextLong(), b.nextLong());
        assertThrows(IllegalArgumentException.class, () -> a.setState(new long[] { 1L, 2L }));
        assertThrows(IllegalArgumentException.class, () -> a.nextLong(0L));
        assertTrue(new XoShiRo256PlusPlusRandom().nextDouble() >= 0.0);
    }

    @Property
    void xoro128OutputsRespectBounds(@ForAll long seed, @ForAll @LongRange(min = 1, max = 100_000L) long bound,
                                    @ForAll @IntRange(min = 1, max = 1000) int intBound) {
        XoRoShiRo128PlusRandom rng = new XoRoShiRo128PlusRandom(seed);
        long l = rng.nextLong(bound);
        assertTrue(l >= 0L && l < bound);
        assertTrue(rng.nextLong(8L) >= 0L && rng.nextLong(8L) < 8L);
        assertTrue(rng.nextLong(Long.MAX_VALUE / 2 + 1) >= 0L);
        assertTrue(rng.nextInt(intBound) >= 0 && rng.nextInt(intBound) < intBound);
        assertTrue(rng.nextDouble() >= 0.0 && rng.nextDouble() < 1.0);
        assertTrue(rng.nextDoubleFast() >= 0.0 && rng.nextDoubleFast() < 1.0);
        assertTrue(rng.nextFloat() >= 0.0f && rng.nextFloat() < 1.0f);
        rng.nextBoolean();
    }

    @Property
    void xoshiro256OutputsRespectBounds(@ForAll long seed, @ForAll @LongRange(min = 1, max = 100_000L) long bound,
                                        @ForAll @IntRange(min = 1, max = 1000) int intBound) {
        XoShiRo256PlusPlusRandom rng = new XoShiRo256PlusPlusRandom(seed);
        long l = rng.nextLong(bound);
        assertTrue(l >= 0L && l < bound);
        assertTrue(rng.nextLong(Long.MAX_VALUE / 2 + 1) >= 0L);
        assertTrue(rng.nextInt(intBound) >= 0 && rng.nextInt(intBound) < intBound);
        assertTrue(rng.nextDouble() >= 0.0 && rng.nextDouble() < 1.0);
        assertTrue(rng.nextDoubleFast() >= 0.0 && rng.nextDoubleFast() < 1.0);
        assertTrue(rng.nextFloat() >= 0.0f && rng.nextFloat() < 1.0f);
        rng.nextBoolean();
    }
}
