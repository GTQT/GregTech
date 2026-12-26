package gregtech.api.fluids.store;

import gregtech.api.fluids.FluidBuilder;
import gregtech.api.fluids.FluidPropertyHelper;
import gregtech.api.unification.material.Material;
import gregtech.api.util.GTLog;

import net.minecraftforge.fluids.Fluid;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class FluidStorageImpl implements FluidStorage {

    private final Map<List<FluidStorageKey>, Fluid> map = new Object2ObjectOpenHashMap<>();
    private Map<List<FluidStorageKey>, FluidBuilder> toRegister = new Object2ObjectOpenHashMap<>();

    private boolean registered = false;

    public FluidStorageImpl() {}

    @Override
    public void enqueueRegistration(@NotNull FluidStorageKey key, @NotNull FluidBuilder builder) {
        if (key == null) {
            throw new IllegalArgumentException("FluidStorageKey cannot be null");
        }
        enqueueRegistration(Collections.singletonList(key), builder);
    }

    @Override
    public void enqueueRegistration(@NotNull List<@NotNull FluidStorageKey> keys, @NotNull FluidBuilder builder) {
        if (registered) {
            throw new IllegalStateException("Cannot enqueue a builder after registration");
        }
        if (builder == null) {
            throw new IllegalArgumentException("FluidBuilder cannot be null");
        }

        List<FluidStorageKey> normalized = FluidStorageKey.normalizeKeys(keys);
        if (toRegister.containsKey(normalized)) {
            throw new IllegalArgumentException("FluidStorageKey " + normalized + " is already queued");
        }
        toRegister.put(normalized, builder);
    }

    @Override
    public @Nullable FluidBuilder getQueuedBuilder(@NotNull FluidStorageKey key) {
        if (key == null) {
            throw new IllegalArgumentException("FluidStorageKey cannot be null");
        }
        return getQueuedBuilder(Collections.singletonList(key));
    }

    @Override
    public @Nullable FluidBuilder getQueuedBuilder(@NotNull List<@NotNull FluidStorageKey> keys) {
        if (registered) {
            throw new IllegalArgumentException("FluidStorageImpl has already been registered");
        }
        return toRegister.get(FluidStorageKey.normalizeKeys(keys));
    }

    /**
     * Register the enqueued fluids
     *
     * @param material the material the fluid is based off of
     */
    @ApiStatus.Internal
    public void registerFluids(@NotNull Material material) {
        if (registered) {
            throw new IllegalStateException("FluidStorageImpl has already been registered");
        }

        // If nothing is queued for registration and nothing is manually stored,
        // we need something for the registry to handle this will prevent cases
        // of a material having a fluid property but no fluids actually created
        // for the material.
        if (toRegister.isEmpty() && map.isEmpty()) {
            enqueueRegistration(FluidStorageKeys.LIQUID, new FluidBuilder());
        }

        toRegister.entrySet().stream()
                .sorted((a, b) -> FluidPropertyHelper.compareRegistrationPriorityDescending(
                        FluidStorageKey.getRegistrationPriority(a.getKey()),
                        FluidStorageKey.getRegistrationPriority(b.getKey())))
                .forEach(entry -> {
                    List<FluidStorageKey> keys = entry.getKey();
                    Fluid fluid = keys.size() == 1 ?
                            entry.getValue().build(material.getModid(), material, keys.get(0)) :
                            entry.getValue().buildWithKeys(material.getModid(), material, keys);
                    if (!storeNoOverwrites(keys, fluid)) {
                        GTLog.logger.error("{} already has an associated fluid for material {}",
                                keys, material);
                    }
                });
        toRegister = null;
        registered = true;
    }

    @Override
    public @Nullable Fluid get(@NotNull FluidStorageKey key) {
        if (key == null) {
            throw new IllegalArgumentException("FluidStorageKey cannot be null");
        }
        return get(Collections.singletonList(key));
    }

    @Override
    public @Nullable Fluid get(@NotNull List<@NotNull FluidStorageKey> keys) {
        return map.get(FluidStorageKey.normalizeKeys(keys));
    }

    /**
     * Will do nothing if an existing fluid association would be overwritten.
     *
     * @param keys  the keys to associate with the fluid
     * @param fluid the fluid to associate with the keys
     * @return if the associations were successfully updated
     */
    private boolean storeNoOverwrites(@NotNull List<FluidStorageKey> keys, @NotNull Fluid fluid) {
        if (map.containsKey(keys)) {
            return false;
        }
        store(keys, fluid);
        return true;
    }

    @Override
    public void store(@NotNull FluidStorageKey key, @NotNull Fluid fluid) {
        if (key == null) {
            throw new IllegalArgumentException("FluidStorageKey cannot be null");
        }
        store(Collections.singletonList(key), fluid);
    }

    @Override
    public void store(@NotNull List<@NotNull FluidStorageKey> keys, @NotNull Fluid fluid) {
        if (fluid == null) {
            throw new IllegalArgumentException("Fluid cannot be null");
        }
        map.put(FluidStorageKey.normalizeKeys(keys), fluid);
    }
}
