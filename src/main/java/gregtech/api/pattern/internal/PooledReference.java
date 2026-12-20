package gregtech.api.pattern.internal;

import gregtech.api.pattern.TemplatePool;

import java.lang.ref.SoftReference;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Generic soft-reference holder with anti-thrash pinning.
 * Internal implementation shared by {@link gregtech.api.pattern.SoftTemplate}
 * and {@link gregtech.api.pattern.SoftReferenceHolder}.
 *
 * <p>Uses double-checked locking with volatile fields for thread safety.
 * After (re-)creation, the value is pinned via a strong reference for
 * {@link #MIN_PIN_DURATION_NS} to prevent rapid GC→recreate→GC cycles.
 *
 * <p>Note: this class is declared public solely so that the public
 * {@link gregtech.api.pattern.SoftTemplate} and
 * {@link gregtech.api.pattern.SoftReferenceHolder} types (which live in
 * {@code gregtech.api.pattern}) can hold a reference to it. The {@code internal}
 * sub-package is the project's signal that this is an implementation detail
 * that external code should not depend on directly — prefer the higher-level
 * {@link gregtech.api.pattern.SoftTemplate} / {@link gregtech.api.pattern.SoftReferenceHolder}
 * facade classes.
 *
 * @param <T> the type of value held by this reference
 */
public final class PooledReference<T> {

    /** Minimum pin duration: 30 seconds in nanoseconds */
    private static final long MIN_PIN_DURATION_NS = 30_000_000_000L;

    private final Supplier<T> factory;
    private final LongSupplier nanoClock;
    private final boolean notifyPool;

    // --- Soft-reference caching with anti-thrash pin ---

    private volatile SoftReference<T> softRef;

    /**
     * Strong reference pin holder published atomically so readers always observe
     * a matching value and timestamp.
     */
    private volatile Pin<T> pin;

    private int invalidationGeneration;

    // --- Statistics ---

    private final AtomicInteger recreationCount = new AtomicInteger();

    public PooledReference(Supplier<T> factory) {
        this(factory, System::nanoTime, true);
    }

    public PooledReference(Supplier<T> factory, boolean notifyPool) {
        this(factory, System::nanoTime, notifyPool);
    }

    public PooledReference(Supplier<T> factory, LongSupplier nanoClock) {
        this(factory, nanoClock, false);
    }

    public PooledReference(Supplier<T> factory, LongSupplier nanoClock, boolean notifyPool) {
        this.factory = Objects.requireNonNull(factory, "PooledReference factory must not be null");
        this.nanoClock = Objects.requireNonNull(nanoClock, "PooledReference nanoClock must not be null");
        this.notifyPool = notifyPool;
    }

    public T get() {
        Pin<T> currentPin = pin;
        if (currentPin != null) {
            if (nanoClock.getAsLong() - currentPin.timestampNanos >= MIN_PIN_DURATION_NS) {
                synchronized (this) {
                    if (pin == currentPin) {
                        pin = null;
                    }
                }
            }
            return currentPin.value;
        }

        SoftReference<T> currentRef = softRef;
        T result = (currentRef != null) ? currentRef.get() : null;
        if (result != null) {
            return result;
        }

        boolean shouldNotifyPool = false;
        while (true) {
            int observedGeneration;
            synchronized (this) {
                currentPin = pin;
                if (currentPin != null) {
                    return currentPin.value;
                }
                currentRef = softRef;
                result = (currentRef != null) ? currentRef.get() : null;
                if (result != null) {
                    return result;
                }
                observedGeneration = invalidationGeneration;
                boolean isRecreation = recreationCount.get() > 0;
                result = factory.get();
                if (result == null) {
                    throw new IllegalStateException("PooledReference factory returned null");
                }
                if (invalidationGeneration != observedGeneration) {
                    continue;
                }
                softRef = new SoftReference<>(result);
                pin = new Pin<>(result, nanoClock.getAsLong());
                recreationCount.incrementAndGet();
                shouldNotifyPool = isRecreation && notifyPool;
                break;
            }
        }
        if (shouldNotifyPool) {
            TemplatePool.onHolderRecreated();
        }
        return result;
    }

    /**
     * Force eviction: clear both pin and soft reference.
     */
    public void invalidate() {
        synchronized (this) {
            invalidationGeneration++;
            pin = null;
            softRef = null;
        }
    }

    /**
     * @return true if the value is currently loaded in memory
     */
    public boolean isLoaded() {
        Pin<T> currentPin = pin;
        if (currentPin != null) {
            if (nanoClock.getAsLong() - currentPin.timestampNanos >= MIN_PIN_DURATION_NS) {
                synchronized (this) {
                    if (pin == currentPin) {
                        pin = null;
                    }
                }
            } else {
                return true;
            }
        }
        SoftReference<T> r = softRef;
        return r != null && r.get() != null;
    }

    /**
     * @return the number of times the value was recreated after GC reclaim
     */
    public int getRecreationCount() {
        int count = recreationCount.get();
        return count > 0 ? count - 1 : 0;
    }

    private static final class Pin<T> {
        final T value;
        final long timestampNanos;

        Pin(T value, long timestampNanos) {
            this.value = value;
            this.timestampNanos = timestampNanos;
        }
    }
}
