package gregtech.common.pipelike.fluidpipe.tile;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidPipeDirtyTrackerTest {

    @Test
    void cachedChunkAvoidsRepeatedLookupsAndMarksDirtyAfterMidTickSave() {
        FluidPipeDirtyTracker<FakeChunk> tracker = new FluidPipeDirtyTracker<>();
        FakeChunk chunk = new FakeChunk(2, -3, true);
        FakeSink sink = new FakeSink(chunk, true);

        assertTrue(tracker.markDirty(true, false, true, false, 32, -48, true, sink));
        assertTrue(chunk.dirty);
        assertEquals(1, sink.lookups);

        chunk.dirty = false;
        assertTrue(tracker.markDirty(true, false, true, false, 47, -33, true, sink));
        assertTrue(chunk.dirty);
        assertEquals(1, sink.lookups);
        assertEquals(2, sink.marks);
        assertEquals(0, sink.fallbacks);
    }

    @Test
    void cacheInvalidatesOnCoordShiftUnloadClearAndUnloadedServerChunk() {
        FluidPipeDirtyTracker<FakeChunk> tracker = new FluidPipeDirtyTracker<>();
        FakeChunk first = new FakeChunk(1, 2, true);
        FakeSink sink = new FakeSink(first, false);

        assertTrue(tracker.markDirty(true, false, true, false, 16, 32, true, sink));
        assertTrue(tracker.markDirty(true, false, true, false, 32, 32, true, sink));
        assertEquals(2, sink.lookups);
        assertTrue(tracker.markDirty(true, false, true, false, 32, 48, true, sink));
        assertEquals(3, sink.lookups);

        first.loaded = false;
        FakeChunk replacement = new FakeChunk(2, 3, true);
        sink.next = replacement;
        assertTrue(tracker.markDirty(true, false, true, false, 32, 48, true, sink));
        assertEquals(4, sink.lookups);
        assertTrue(replacement.dirty);

        tracker.clearCache();
        sink.next = null;
        assertFalse(tracker.markDirty(true, false, true, false, 32, 48, true, sink));
        sink.next = new FakeChunk(2, 3, false);
        assertFalse(tracker.markDirty(true, false, true, false, 32, 48, true, sink));
        assertEquals(0, sink.fallbacks);
        assertTrue(tracker.markDirty(true, false, true, false, 32, 48, false, sink));
        assertEquals(1, sink.fallbacks);
    }

    @Test
    void batchingCoalescesMutationsHandlesNestingAndFailsFastOnMismatch() {
        FluidPipeDirtyTracker<FakeChunk> tracker = new FluidPipeDirtyTracker<>();
        FakeChunk chunk = new FakeChunk(0, 0, true);
        FakeSink sink = new FakeSink(chunk, true);

        assertThrows(IllegalStateException.class,
                () -> tracker.endBatch(true, false, true, false, 0, 0, true, sink));

        tracker.beginBatch();
        assertTrue(tracker.isBatching());
        assertFalse(tracker.markDirty(true, true, true, false, 0, 0, true, sink));
        assertFalse(tracker.hasPendingDirty());
        tracker.beginBatch();
        assertFalse(tracker.markDirty(true, false, true, false, 0, 0, true, sink));
        assertTrue(tracker.hasPendingDirty());
        assertFalse(tracker.endBatch(true, false, true, false, 0, 0, true, sink));
        assertEquals(0, sink.marks);
        assertTrue(tracker.endBatch(true, false, true, false, 0, 0, true, sink));
        assertEquals(1, sink.marks);
        assertFalse(tracker.isBatching());
        assertFalse(tracker.hasPendingDirty());

        tracker.beginBatch();
        assertFalse(tracker.endBatch(true, false, true, false, 0, 0, true, sink));
        tracker.beginBatch();
        assertFalse(tracker.markDirty(true, false, true, false, 0, 0, true, sink));
        assertFalse(tracker.endBatch(true, false, true, true, 0, 0, true, sink));
        assertEquals(1, sink.marks);
    }

    @Property
    void chunkCoordinatesUseArithmeticShiftAndSingleLookup(
            @ForAll @IntRange(min = -10000, max = 10000) int posX,
            @ForAll @IntRange(min = -10000, max = 10000) int posZ,
            @ForAll @IntRange(min = 1, max = 20) int repeatCount) {
        FluidPipeDirtyTracker<FakeChunk> tracker = new FluidPipeDirtyTracker<>();
        FakeChunk chunk = new FakeChunk(posX >> 4, posZ >> 4, true);
        FakeSink sink = new FakeSink(chunk, true);
        for (int i = 0; i < repeatCount; i++) {
            assertTrue(tracker.markDirty(true, false, true, false, posX, posZ, true, sink));
        }
        assertEquals(1, sink.lookups);
        assertEquals(repeatCount, sink.marks);
        assertEquals(posX >> 4, sink.lastLookupX);
        assertEquals(posZ >> 4, sink.lastLookupZ);
    }

    @Test
    void highThroughputCachedMarksPerformSingleChunkLookup() {
        FluidPipeDirtyTracker<FakeChunk> tracker = new FluidPipeDirtyTracker<>();
        FakeChunk chunk = new FakeChunk(-5, 7, true);
        FakeSink sink = new FakeSink(chunk, true);

        long startNanos = System.nanoTime();
        for (int i = 0; i < 100_000; i++) {
            tracker.markDirty(true, false, true, false, -80, 112, true, sink);
        }
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;

        assertEquals(1, sink.lookups);
        assertEquals(100_000, sink.marks);
        assertEquals(0, sink.fallbacks);
        assertTrue(elapsedMs < 2_000L);
    }

    private static final class FakeChunk {

        final int x;
        final int z;
        boolean loaded;
        boolean dirty;

        FakeChunk(int x, int z, boolean loaded) { this.x = x; this.z = z; this.loaded = loaded; }
    }

    private static final class FakeSink implements FluidPipeDirtyTracker.ChunkSink<FakeChunk> {

        private final boolean checkCoords;
        FakeChunk next;
        int lookups;
        int marks;
        int fallbacks;
        int lastLookupX;
        int lastLookupZ;

        FakeSink(FakeChunk next, boolean checkCoords) { this.next = next; this.checkCoords = checkCoords; }

        @Override public @Nullable FakeChunk getLoadedChunk(int cx, int cz) { lookups++; lastLookupX = cx; lastLookupZ = cz; return next; }
        @Override public boolean isChunkValid(@NotNull FakeChunk c, int cx, int cz) { return c.loaded && (!checkCoords || (c.x == cx && c.z == cz)); }
        @Override public void markChunkDirty(@NotNull FakeChunk c) { c.dirty = true; marks++; }
        @Override public void markFallbackDirty() { fallbacks++; }
    }
}
