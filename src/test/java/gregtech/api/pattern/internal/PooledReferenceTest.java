package gregtech.api.pattern.internal;

import gregtech.api.pattern.TemplatePool;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PooledReferenceTest {

    @Test
    void rejectsNullFactoryAndNullProductFailFast() {
        assertThrows(NullPointerException.class, () -> new PooledReference<>(null));
        assertThrows(NullPointerException.class, () -> new PooledReference<>(() -> "x", null));
        PooledReference<String> nullProduct = new PooledReference<>(() -> null, () -> 0L, false);
        assertThrows(IllegalStateException.class, nullProduct::get);
    }

    @Test
    void deterministicPinExpiryBoundaryMatches30Seconds() {
        AtomicLong clock = new AtomicLong(1_000L);
        PooledReference<String> ref = new PooledReference<>(() -> "val", clock::get, false);
        assertFalse(ref.isLoaded());
        assertEquals("val", ref.get());
        assertEquals(0, ref.getRecreationCount());

        clock.set(1_000L + 30_000_000_000L - 1L);
        assertTrue(ref.isLoaded());

        clock.set(1_000L + 30_000_000_000L);
        assertTrue(ref.isLoaded());
        assertEquals("val", ref.get());
        assertEquals("val", ref.get());
        assertEquals(0, ref.getRecreationCount());
        ref.invalidate();
        assertFalse(ref.isLoaded());
        assertEquals("val", ref.get());
        assertEquals(1, ref.getRecreationCount());
    }

    @Test
    void notifyPoolFiresOnlyOnRecreationAndNotInitialLoad() {
        AtomicLong clock = new AtomicLong(10L);
        int before = TemplatePool.getInstance().getStats().getTotalRecreations();
        PooledReference<String> pooled = new PooledReference<>(() -> "p", clock::get, true);
        assertEquals("p", pooled.get());
        assertEquals(before, TemplatePool.getInstance().getStats().getTotalRecreations());
        pooled.invalidate();
        assertEquals("p", pooled.get());
        assertEquals(before + 1, TemplatePool.getInstance().getStats().getTotalRecreations());
    }

    @Test
    void concurrentGetAndInvalidateNeverReturnsNullOrThrows() throws Exception {
        AtomicInteger counter = new AtomicInteger();
        PooledReference<String> ref = new PooledReference<>(
                () -> "v" + counter.incrementAndGet(), System::nanoTime, false);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(4);
        AtomicInteger errors = new AtomicInteger();
        for (int t = 0; t < 4; t++) {
            final int id = t;
            pool.submit(() -> runWorker(ref, id, start, done, errors));
        }
        start.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        pool.shutdownNow();
        assertEquals(0, errors.get());
    }

    @Test
    void convenienceConstructorsGetExpiryAndInvalidateDuringFactory() {
        PooledReference<String> oneArg = new PooledReference<>(() -> "one");
        assertEquals("one", oneArg.get());
        assertTrue(oneArg.isLoaded());

        AtomicLong clock = new AtomicLong(100L);
        PooledReference<String> twoArg = new PooledReference<>(() -> "two", clock::get);
        assertEquals("two", twoArg.get());
        clock.set(100L + 30_000_000_000L);
        assertEquals("two", twoArg.get());
        assertTrue(twoArg.isLoaded());

        AtomicInteger calls = new AtomicInteger();
        AtomicReference<PooledReference<String>> holder = new AtomicReference<>();
        holder.set(new PooledReference<>(() -> {
            if (calls.incrementAndGet() == 1) {
                holder.get().invalidate();
                return "stale";
            }
            return "fresh";
        }, clock::get, false));
        assertEquals("fresh", holder.get().get());
        assertEquals(2, calls.get());
    }

    private static void runWorker(PooledReference<String> ref, int id,
                                  CountDownLatch start, CountDownLatch done, AtomicInteger errors) {
        try {
            start.await();
            for (int i = 0; i < 200; i++) {
                if (id == 0 && i % 5 == 0) {
                    ref.invalidate();
                } else if (ref.get() == null) {
                    errors.incrementAndGet();
                }
            }
        } catch (Throwable ex) {
            errors.incrementAndGet();
        } finally {
            done.countDown();
        }
    }
}
