package gregtech.api.fluids.store;

import gregtech.api.fluids.FluidBuilder;

import net.minecraftforge.fluids.Fluid;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public interface FluidStorage {

    /**
     * Enqueue a fluid for registration
     *
     * @param key     the key corresponding with the fluid
     * @param builder the FluidBuilder to build
     */
    void enqueueRegistration(@NotNull FluidStorageKey key, @NotNull FluidBuilder builder);

    /**
     * Enqueue a fluid for registration using a composite list of keys.
     *
     * @param keys    the keys corresponding with the fluid
     * @param builder the FluidBuilder to build
     */
    default void enqueueRegistration(@NotNull List<@NotNull FluidStorageKey> keys, @NotNull FluidBuilder builder) {
        List<FluidStorageKey> normalized = FluidStorageKey.normalizeKeys(keys);
        if (normalized.size() == 1) {
            enqueueRegistration(normalized.get(0), builder);
            return;
        }
        throw new UnsupportedOperationException("Composite FluidStorageKey lists are not supported by " +
                getClass().getName());
    }

    /**
     * @param key the key corresponding with the FluidBuilder
     * @return the fluid builder queued to be registered
     */
    @Nullable
    FluidBuilder getQueuedBuilder(@NotNull FluidStorageKey key);

    /**
     * @param keys the keys corresponding with the FluidBuilder
     * @return the fluid builder queued to be registered
     */
    default @Nullable FluidBuilder getQueuedBuilder(@NotNull List<@NotNull FluidStorageKey> keys) {
        List<FluidStorageKey> normalized = FluidStorageKey.normalizeKeys(keys);
        if (normalized.size() == 1) {
            return getQueuedBuilder(normalized.get(0));
        }
        throw new UnsupportedOperationException("Composite FluidStorageKey lists are not supported by " +
                getClass().getName());
    }

    /**
     * @param key the key corresponding with the fluid
     * @return the fluid associated with the key
     */
    @Nullable
    Fluid get(@NotNull FluidStorageKey key);

    /**
     * @param keys the keys corresponding with the fluid
     * @return the fluid associated with the keys
     */
    default @Nullable Fluid get(@NotNull List<@NotNull FluidStorageKey> keys) {
        List<FluidStorageKey> normalized = FluidStorageKey.normalizeKeys(keys);
        if (normalized.size() == 1) {
            return get(normalized.get(0));
        }
        throw new UnsupportedOperationException("Composite FluidStorageKey lists are not supported by " +
                getClass().getName());
    }

    /**
     * Will overwrite existing fluid associations.
     *
     * @param key   the key to associate with the fluid
     * @param fluid the fluid to associate with the key
     */
    void store(@NotNull FluidStorageKey key, @NotNull Fluid fluid);

    /**
     * Will overwrite existing fluid associations.
     *
     * @param keys  the keys to associate with the fluid
     * @param fluid the fluid to associate with the keys
     */
    default void store(@NotNull List<@NotNull FluidStorageKey> keys, @NotNull Fluid fluid) {
        List<FluidStorageKey> normalized = FluidStorageKey.normalizeKeys(keys);
        if (normalized.size() == 1) {
            store(normalized.get(0), fluid);
            return;
        }
        throw new UnsupportedOperationException("Composite FluidStorageKey lists are not supported by " +
                getClass().getName());
    }
}
