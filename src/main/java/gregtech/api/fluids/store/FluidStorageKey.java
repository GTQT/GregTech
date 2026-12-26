package gregtech.api.fluids.store;

import gregtech.api.fluids.FluidState;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialIconType;

import net.minecraft.util.ResourceLocation;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public final class FluidStorageKey {

    private static final Map<ResourceLocation, FluidStorageKey> keys = new Object2ObjectOpenHashMap<>();
    private static final Comparator<FluidStorageKey> KEY_COMPARATOR = (a, b) -> {
        int orderCompare = Integer.compare(a.getKeyOrder(), b.getKeyOrder());
        if (orderCompare != 0) {
            return orderCompare;
        }
        return a.getResourceLocation().toString().compareTo(b.getResourceLocation().toString());
    };

    private final ResourceLocation resourceLocation;
    private final MaterialIconType iconType;
    private final Function<Material, String> registryNameFunction;
    private final Function<Material, String> translationKeyFunction;
    private final int hashCode;
    private final FluidState defaultFluidState;
    private final int registrationPriority;
    private final int keyOrder;

    public FluidStorageKey(@NotNull ResourceLocation resourceLocation, @NotNull MaterialIconType iconType,
                           @NotNull Function<@NotNull Material, @NotNull String> registryNameFunction,
                           @NotNull Function<@NotNull Material, @NotNull String> translationKeyFunction) {
        this(resourceLocation, iconType, registryNameFunction, translationKeyFunction, null);
    }

    public FluidStorageKey(@NotNull ResourceLocation resourceLocation, @NotNull MaterialIconType iconType,
                           @NotNull Function<@NotNull Material, @NotNull String> registryNameFunction,
                           @NotNull Function<@NotNull Material, @NotNull String> translationKeyFunction,
                           @Nullable FluidState defaultFluidState) {
        this(resourceLocation, iconType, registryNameFunction, translationKeyFunction, defaultFluidState, 0);
    }

    public FluidStorageKey(@NotNull ResourceLocation resourceLocation, @NotNull MaterialIconType iconType,
                           @NotNull Function<@NotNull Material, @NotNull String> registryNameFunction,
                           @NotNull Function<@NotNull Material, @NotNull String> translationKeyFunction,
                           @Nullable FluidState defaultFluidState, int registrationPriority) {
        this(resourceLocation, iconType, registryNameFunction, translationKeyFunction, defaultFluidState,
                registrationPriority, 0);
    }

    public FluidStorageKey(@NotNull ResourceLocation resourceLocation, @NotNull MaterialIconType iconType,
                           @NotNull Function<@NotNull Material, @NotNull String> registryNameFunction,
                           @NotNull Function<@NotNull Material, @NotNull String> translationKeyFunction,
                           @Nullable FluidState defaultFluidState, int registrationPriority, int keyOrder) {
        this.resourceLocation = resourceLocation;
        this.iconType = iconType;
        this.registryNameFunction = registryNameFunction;
        this.translationKeyFunction = translationKeyFunction;
        this.hashCode = resourceLocation.hashCode();
        this.defaultFluidState = defaultFluidState;
        this.registrationPriority = registrationPriority;
        this.keyOrder = keyOrder;
        if (keys.containsKey(resourceLocation)) {
            throw new IllegalArgumentException("Cannot create duplicate keys");
        }
        keys.put(resourceLocation, this);
    }

    public static @Nullable FluidStorageKey getByName(@NotNull ResourceLocation location) {
        return keys.get(location);
    }

    public @NotNull ResourceLocation getResourceLocation() {
        return this.resourceLocation;
    }

    public @NotNull MaterialIconType getIconType() {
        return this.iconType;
    }

    /**
     * @param baseName the base name of the fluid
     * @return the registry name to use
     */
    public @NotNull String getRegistryNameFor(@NotNull Material baseName) {
        return registryNameFunction.apply(baseName);
    }

    /**
     * @return the translation key for fluids with this key
     */
    public @NotNull String getTranslationKeyFor(@NotNull Material material) {
        return this.translationKeyFunction.apply(material);
    }

    /**
     * @return the default fluid state for this storage key, if it exists.
     */
    public @Nullable FluidState getDefaultFluidState() {
        return defaultFluidState;
    }

    /**
     * @return The registration priority for this fluid type, determining the build order for fluids.
     *         Useful for when your fluid building requires some properties from previous fluids.
     */
    public int getRegistrationPriority() {
        return registrationPriority;
    }

    /**
     * @return the canonical sort order for this key inside a {@link List} of storage keys.
     */
    public int getKeyOrder() {
        return keyOrder;
    }

    public static @NotNull @Unmodifiable List<FluidStorageKey> keys(@NotNull FluidStorageKey... keys) {
        if (keys == null || keys.length == 0) {
            throw new IllegalArgumentException("FluidStorageKey list cannot be null or empty");
        }
        return normalizeKeys(Arrays.asList(keys));
    }

    public static @NotNull @Unmodifiable List<FluidStorageKey> normalizeKeys(
            @NotNull List<@NotNull FluidStorageKey> keys) {
        if (keys == null || keys.isEmpty()) {
            throw new IllegalArgumentException("FluidStorageKey list cannot be null or empty");
        }
        if (keys.size() == 1) {
            FluidStorageKey single = keys.get(0);
            if (single == null) {
                throw new IllegalArgumentException("FluidStorageKey list cannot contain null elements");
            }
            return Collections.singletonList(single);
        }
        List<FluidStorageKey> deduped = new ArrayList<>(keys.size());
        Set<FluidStorageKey> seen = new ObjectOpenHashSet<>(keys.size());
        for (FluidStorageKey key : keys) {
            if (key == null) {
                throw new IllegalArgumentException("FluidStorageKey list cannot contain null elements");
            }
            if (seen.add(key)) {
                deduped.add(key);
            }
        }
        if (deduped.size() == 1) {
            return Collections.singletonList(deduped.get(0));
        }
        deduped.sort(KEY_COMPARATOR);
        return Collections.unmodifiableList(deduped);
    }

    public static @NotNull String getRegistryNameFor(@NotNull List<@NotNull FluidStorageKey> keys,
                                                     @NotNull Material material) {
        if (material == null) {
            throw new IllegalArgumentException("Material cannot be null");
        }
        List<FluidStorageKey> normalized = normalizeKeys(keys);
        if (normalized.size() == 1) {
            return normalized.get(0).getRegistryNameFor(material);
        }
        String base = normalized.get(0).getRegistryNameFor(material);
        String materialName = material.getName();
        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 1; i < normalized.size(); i++) {
            FluidStorageKey key = normalized.get(i);
            String keyName = key.getRegistryNameFor(material);
            if (keyName.length() > materialName.length() && keyName.endsWith(materialName)) {
                nameBuilder.append(keyName, 0, keyName.length() - materialName.length());
            } else if (keyName.equals(materialName)) {
                nameBuilder.append(key.getResourceLocation().getPath()).append('.');
            } else {
                nameBuilder.append(keyName).append('.');
            }
        }
        nameBuilder.append(base);
        return nameBuilder.toString();
    }

    public static @NotNull @Unmodifiable List<String> getTranslationKeysFor(
            @NotNull List<@NotNull FluidStorageKey> keys, @NotNull Material material) {
        if (material == null) {
            throw new IllegalArgumentException("Material cannot be null");
        }
        List<FluidStorageKey> normalized = normalizeKeys(keys);
        if (normalized.size() == 1) {
            return Collections.singletonList(normalized.get(0).getTranslationKeyFor(material));
        }
        List<String> translationKeys = new ArrayList<>(normalized.size());
        for (FluidStorageKey key : normalized) {
            translationKeys.add(key.getTranslationKeyFor(material));
        }
        return Collections.unmodifiableList(translationKeys);
    }

    public static @Nullable FluidState getDefaultFluidState(@NotNull List<@NotNull FluidStorageKey> keys) {
        List<FluidStorageKey> normalized = normalizeKeys(keys);
        for (FluidStorageKey key : normalized) {
            FluidState defaultState = key.getDefaultFluidState();
            if (defaultState != null) {
                return defaultState;
            }
        }
        return null;
    }

    public static int getRegistrationPriority(@NotNull List<@NotNull FluidStorageKey> keys) {
        return normalizeKeys(keys).get(0).getRegistrationPriority();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        FluidStorageKey fluidKey = (FluidStorageKey) o;

        return resourceLocation.equals(fluidKey.getResourceLocation());
    }

    @Override
    public int hashCode() {
        return this.hashCode;
    }

    @Override
    public @NotNull String toString() {
        return "FluidStorageKey{" + resourceLocation + '}';
    }
}
