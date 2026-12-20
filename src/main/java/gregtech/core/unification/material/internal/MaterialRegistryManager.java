package gregtech.core.unification.material.internal;

import gregtech.api.GTValues;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.util.GTLog;

import com.google.common.base.Preconditions;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public final class MaterialRegistryManager implements IMaterialRegistryManager {

    private static MaterialRegistryManager INSTANCE;

    private final Object2ObjectMap<String, MaterialRegistryImpl> registries = new Object2ObjectOpenHashMap<>();
    private final Int2ObjectMap<MaterialRegistryImpl> networkIds = new Int2ObjectOpenHashMap<>();

    @Nullable
    private Collection<Material> registeredMaterials;

    private final MaterialRegistryImpl gregtechRegistry = createInternalRegistry();

    private Phase registrationPhase = Phase.PRE;

    MaterialRegistryManager() {}

    public static MaterialRegistryManager getInstance() {
        if (INSTANCE == null) {
            INSTANCE = new MaterialRegistryManager();
        }
        return INSTANCE;
    }

    @NotNull
    @Override
    public MaterialRegistry createRegistry(@NotNull String modid) {
        if (getPhase() != Phase.PRE) {
            throw new IllegalStateException("Cannot create registries in phase " + getPhase());
        }

        Preconditions.checkArgument(!registries.containsKey(modid),
                "Material registry already exists for modid %s", modid);
        MaterialRegistryImpl registry = new MaterialRegistryImpl(modid);
        registries.put(modid, registry);
        networkIds.put(registry.getNetworkId(), registry);
        return registry;
    }

    @NotNull
    @Override
    public MaterialRegistry getRegistry(@NotNull String modid) {
        MaterialRegistry registry = registries.get(modid);
        return registry != null ? registry : gregtechRegistry;
    }

    @NotNull
    @Override
    public MaterialRegistry getRegistry(int networkId) {
        MaterialRegistry registry = networkIds.get(networkId);
        return registry != null ? registry : gregtechRegistry;
    }

    @NotNull
    @Override
    public Collection<MaterialRegistry> getRegistries() {
        if (getPhase() == Phase.PRE) {
            throw new IllegalStateException("Cannot get all material registries during phase " + getPhase());
        }
        return Collections.unmodifiableCollection(registries.values());
    }

    @NotNull
    @Override
    public Collection<Material> getRegisteredMaterials() {
        if (registeredMaterials == null ||
                (getPhase() != Phase.CLOSED && getPhase() != Phase.FROZEN)) {
            throw new IllegalStateException("Cannot retrieve all materials before registration");
        }
        return registeredMaterials;
    }

    @Nullable
    @Override
    public Material getMaterial(@Nullable String name) {
        String[] parts = MaterialRegistryHelper.splitMaterialKey(name, GTValues.MODID);
        if (parts == null) {
            return null;
        }
        return getRegistry(parts[0]).getObject(parts[1]);
    }

    @NotNull
    @Override
    public Phase getPhase() {
        return registrationPhase;
    }

    public void unfreezeRegistries() {
        registries.values().forEach(MaterialRegistryImpl::unfreeze);
        registrationPhase = Phase.OPEN;
    }

    public void closeRegistries() {
        registries.values().forEach(MaterialRegistryImpl::closeRegistry);
        Collection<Material> collection = new ArrayList<>();
        for (MaterialRegistry registry : registries.values()) {
            collection.addAll(registry.getAllMaterials());
        }
        registeredMaterials = Collections.unmodifiableCollection(collection);
        logDuplicateMaterialNames(collection);
        registrationPhase = Phase.CLOSED;
    }

    private static void logDuplicateMaterialNames(Collection<Material> materials) {
        List<String> duplicates = MaterialRegistryHelper.findDuplicateMaterialNames(materials);
        if (!duplicates.isEmpty()) {
            int sampleCount = Math.min(12, duplicates.size());
            GTLog.logger.warn("Found {} duplicate material names across registries; first {}: {}",
                    duplicates.size(), sampleCount, MaterialRegistryHelper.formatDuplicateSample(duplicates, 12));
        }
    }

    public void freezeRegistries() {
        registries.values().forEach(MaterialRegistryImpl::freeze);
        registrationPhase = Phase.FROZEN;
    }

    @NotNull
    private MaterialRegistryImpl createInternalRegistry() {
        MaterialRegistryImpl registry = new MaterialRegistryImpl(GTValues.MODID);
        this.registries.put(GTValues.MODID, registry);
        this.networkIds.put(registry.getNetworkId(), registry);
        return registry;
    }

    @NotNull
    public MaterialRegistry getDefaultRegistry() {
        return gregtechRegistry;
    }

    @NotNull
    public Material getDefaultFallback() {
        return gregtechRegistry.getFallbackMaterial();
    }
}
