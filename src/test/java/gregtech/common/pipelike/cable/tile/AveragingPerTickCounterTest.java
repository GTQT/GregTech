package gregtech.common.pipelike.cable.tile;

import gregtech.testutil.HeadlessServerWorld;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AveragingPerTickCounterTest {

    @Test
    void advancesAcrossSkippedTicksWithoutClearingAnOlderLiveSample() {
        AveragingPerTickCounter counter = new AveragingPerTickCounter(0, 4);
        counter.set(null, 12);
        counter.advanceTo(1);
        counter.set(null, 8);
        counter.advanceTo(4);

        assertEquals(0, counter.getLast(null));
        assertEquals(2.0, counter.getAverage(null));
        counter.advanceTo(5);
        assertEquals(0.0, counter.getAverage(null));
    }

    @Test
    void defaultSamplesAreRestoredAfterAFullWindowOrClockRewind() {
        AveragingPerTickCounter counter = new AveragingPerTickCounter(17, 3);
        assertEquals(17, counter.getLast(null));
        assertEquals(17.0, counter.getAverage(null));
        assertEquals(17.0, counter.getAverage(null));
        counter.set(null, 50);
        counter.advanceTo(3);
        assertEquals(17, counter.getLast(null));
        assertEquals(17.0, counter.getAverage(null));
        counter.set(null, 80);
        counter.advanceTo(2);
        assertEquals(17, counter.getLast(null));
        assertEquals(17.0, counter.getAverage(null));
    }

    @Test
    void rejectsAnEmptyWindowWhenConfiguredInsteadOfWhenFirstRead() {
        assertThrows(IllegalArgumentException.class, () -> new AveragingPerTickCounter(17, 0));
        assertThrows(IllegalArgumentException.class, () -> new AveragingPerTickCounter(17, -1));
        AveragingPerTickCounter single = new AveragingPerTickCounter(17, 1);
        single.set(null, 23);
        assertEquals(23.0, single.getAverage(null));
        assertEquals(23.0, single.getAverage(null));
        single.advanceTo(1);
        assertEquals(17.0, single.getAverage(null));
    }

    @Test
    void writesInvalidateSameTickAverageAndLargeSamplesStayPositive() {
        AveragingPerTickCounter counter = new AveragingPerTickCounter(0, 2);
        counter.set(null, Long.MAX_VALUE);
        assertEquals((double) Long.MAX_VALUE / 2, counter.getAverage(null));

        counter.advanceTo(1);
        assertEquals((double) Long.MAX_VALUE / 2, counter.getAverage(null));
        counter.increment(null, Long.MAX_VALUE);
        assertEquals((double) Long.MAX_VALUE, counter.getAverage(null));
        counter.increment(null, 1);
        assertEquals(Long.MAX_VALUE, counter.getLast(null));
    }

    @Test
    void defaultConstructorUsesTwentyTickZeroBaselineAndReactsToWorldTime() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        AveragingPerTickCounter counter = new AveragingPerTickCounter();

        world.getWorldInfo().setWorldTotalTime(1L);
        counter.set(world, 200L);
        assertEquals(200L, counter.getLast(world));
        assertEquals(10.0, counter.getAverage(world));

        world.getWorldInfo().setWorldTotalTime(2L);
        counter.increment(world, 40L);
        assertEquals(40L, counter.getLast(world));
        assertEquals(12.0, counter.getAverage(world));

        world.getWorldInfo().setWorldTotalTime(3L);
        assertEquals(0L, counter.getLast(world));
        world.getWorldInfo().setWorldTotalTime(25L);
        assertEquals(0.0, counter.getAverage(world));
    }

    @Test
    void setAndIncrementAdvanceWorldClockBeforeMutatingCurrentBucket() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        AveragingPerTickCounter counter = new AveragingPerTickCounter(5L, 4);

        world.getWorldInfo().setWorldTotalTime(1L);
        counter.set(world, 9L);
        assertEquals(6.0, counter.getAverage(world));

        world.getWorldInfo().setWorldTotalTime(2L);
        counter.increment(world, 4L);
        assertEquals(9L, counter.getLast(world));

        world.getWorldInfo().setWorldTotalTime(3L);
        counter.set(world, 1L);
        assertEquals(1L, counter.getLast(world));
        assertEquals(6.0, counter.getAverage(world));
        counter.increment(world, 4L);
        assertEquals(7.0, counter.getAverage(world));
    }
}
