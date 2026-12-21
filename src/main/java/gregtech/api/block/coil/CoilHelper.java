package gregtech.api.block.coil;

import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.ResourceLocation;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Pure Java 8 helper for coil registry validation, builder limits, render layer selection, and tooltip formulas
 * with zero static initialization.
 */
public final class CoilHelper {

    public static final int MULTI_SMELTER_PARALLEL_PER_LEVEL = 32;

    private CoilHelper() {}

    @NotNull
    public static CoilRegistry getRegistry(@NotNull Object2ObjectMap<String, CoilRegistry> registryMap,
                                           @NotNull String modid) {
        CoilRegistry coilRegistry = registryMap.get(modid);
        if (coilRegistry == null) {
            throw new IllegalArgumentException("No MTE registry exists for modid \"" + modid + "\"");
        }
        return coilRegistry;
    }

    @NotNull
    public static CoilRegistry createRegistry(@NotNull Object2ObjectMap<String, CoilRegistry> registryMap,
                                              @NotNull Int2ObjectMap<CoilRegistry> networkMap,
                                              @NotNull String modid, int networkId) {
        if (registryMap.containsKey(modid)) {
            throw new IllegalArgumentException("MTE Registry for modid \"" + modid + "\" is already registered");
        }
        CoilRegistry registry = new CoilRegistry(modid, networkId);
        registryMap.put(modid, registry);
        networkMap.put(networkId, registry);
        return registry;
    }

    @Nullable
    public static BuilderFactory getRegistryByNetworkId(@NotNull Int2ObjectMap<CoilRegistry> networkMap,
                                                        int networkId, @Nullable BuilderFactory fallback) {
        CoilRegistry coilRegistry = networkMap.get(networkId);
        return coilRegistry == null ? fallback : coilRegistry;
    }

    public static boolean canRegisterNamespace(@NotNull String registryModId, @NotNull ResourceLocation key) {
        return registryModId.equals(key.getNamespace());
    }

    public static void validateRegistryNamespace(@NotNull String registryModId, @NotNull ResourceLocation key) {
        if (!canRegisterNamespace(registryModId, key)) {
            throw new IllegalArgumentException("Cannot register CoilBlock to another mod's registry");
        }
    }

    public static void validateCanAddCoilType(int currentCount) {
        if (currentCount >= CoilBlockBuilder.ACTIVE_META_LIMIT) {
            throw new IllegalStateException("Cannot exceed active meta limit!");
        }
    }

    public static void validateNonEmptyVariants(@NotNull List<CustomCoilStats> stats) {
        if (stats.isEmpty()) {
            throw new IllegalArgumentException("Variants is empty!");
        }
    }

    @NotNull
    public static BlockRenderLayer resolveRenderLayer(boolean isGeneric) {
        return isGeneric ? BlockRenderLayer.CUTOUT : BlockRenderLayer.SOLID;
    }

    public static int computeMultiSmelterParallel(int coilLevel) {
        return coilLevel * MULTI_SMELTER_PARALLEL_PER_LEVEL;
    }

    public static int computePyrolyseSpeedPercent(int coilTier) {
        if (coilTier < 0) {
            return 0;
        }
        return coilTier == 0 ? 75 : 50 * (coilTier + 1);
    }
}
