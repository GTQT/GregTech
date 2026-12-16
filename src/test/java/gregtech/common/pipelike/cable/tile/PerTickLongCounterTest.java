package gregtech.common.pipelike.cable.tile;

import gregtech.testutil.HeadlessServerWorld;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PerTickLongCounterTest {

    @Test
    void operatesOnCurrentBucketWhenWorldIsNull() {
        PerTickLongCounter counter = new PerTickLongCounter(7L);

        assertEquals(7L, counter.get(null));
        assertEquals(7L, counter.getLast(null));

        counter.increment(null, 5L);
        assertEquals(12L, counter.get(null));
        assertEquals(7L, counter.getLast(null));

        counter.set(null, 30L);
        assertEquals(30L, counter.get(null));
        assertEquals(7L, counter.getLast(null));
    }

    @Test
    void promotesCurrentValueToLastOnConsecutiveWorldTick() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        PerTickLongCounter counter = new PerTickLongCounter();

        world.getWorldInfo().setWorldTotalTime(0L);
        counter.increment(world, 32L);
        counter.increment(world, 64L);
        assertEquals(96L, counter.get(world));
        assertEquals(0L, counter.getLast(world));

        world.getWorldInfo().setWorldTotalTime(1L);
        assertEquals(96L, counter.getLast(world));
        assertEquals(0L, counter.get(world));

        counter.set(world, 128L);
        assertEquals(128L, counter.get(world));
        assertEquals(96L, counter.getLast(world));
    }

    @Test
    void resetsBothCurrentAndLastToDefaultAfterSkippedTickOrClockRewind() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        PerTickLongCounter counter = new PerTickLongCounter(11L);

        world.getWorldInfo().setWorldTotalTime(1L);
        counter.set(world, 50L);
        assertEquals(50L, counter.get(world));
        assertEquals(11L, counter.getLast(world));

        world.getWorldInfo().setWorldTotalTime(3L);
        assertEquals(11L, counter.get(world));
        assertEquals(11L, counter.getLast(world));

        counter.increment(world, 9L);
        assertEquals(20L, counter.get(world));

        world.getWorldInfo().setWorldTotalTime(2L);
        assertEquals(11L, counter.get(world));
        assertEquals(11L, counter.getLast(world));
    }

    @Test
    void setAndIncrementRollOverBeforeMutatingNextTickBucket() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        PerTickLongCounter counter = new PerTickLongCounter(5L);

        world.getWorldInfo().setWorldTotalTime(1L);
        counter.set(world, 40L);

        world.getWorldInfo().setWorldTotalTime(2L);
        counter.increment(world, 10L);
        assertEquals(15L, counter.get(world));
        assertEquals(40L, counter.getLast(world));

        world.getWorldInfo().setWorldTotalTime(3L);
        counter.set(world, 99L);
        assertEquals(99L, counter.get(world));
        assertEquals(15L, counter.getLast(world));
    }
}
