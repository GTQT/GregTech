package gregtech.common;

import gregtech.api.GTValues;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/**
 * Pure Java 8 helper for {@link CommonProxy} with zero static initialization.
 */
public final class CommonProxyHelper {

    public static final int ORE_BLOCK_BUCKET_SIZE = 16;
    public static final int RUBBER_SAPLING_BURN_TIME = 100;
    public static final int WOOD_SLAB_BURN_TIME = 150;
    public static final int DIAMOND_BURN_TIME = 1600 * 64;
    public static final int DIAMOND_BLOCK_BURN_TIME = 1600 * 64 * 10;
    public static final int NO_BURN_TIME_OVERRIDE = -1;

    private CommonProxyHelper() {}

    public static <T> void forEachStoneTypeBucket(@NotNull Iterable<T> elements,
                                                  @NotNull ToIntFunction<T> idExtractor,
                                                  @NotNull IntFunction<T[]> arrayFactory,
                                                  @NotNull BiConsumer<T[], Integer> consumer) {
        T[] buffer = arrayFactory.apply(ORE_BLOCK_BUCKET_SIZE);
        int currentBucket = -1;
        int count = 0;
        for (T element : elements) {
            int id = idExtractor.applyAsInt(element);
            if (id < 0) {
                throw new IllegalArgumentException("Registry ID must be non-negative: " + id);
            }
            int bucket = id / ORE_BLOCK_BUCKET_SIZE;
            if (currentBucket >= 0 && bucket != currentBucket) {
                consumer.accept(compactNotNull(buffer, count, arrayFactory), currentBucket);
                Arrays.fill(buffer, null);
                count = 0;
            }
            int slot = id % ORE_BLOCK_BUCKET_SIZE;
            if (buffer[slot] == null) {
                count++;
            }
            buffer[slot] = element;
            currentBucket = bucket;
        }
        if (count > 0) {
            consumer.accept(compactNotNull(buffer, count, arrayFactory), currentBucket);
        }
    }

    private static <T> T[] compactNotNull(T[] buffer, int count, IntFunction<T[]> arrayFactory) {
        T[] result = arrayFactory.apply(count);
        int out = 0;
        for (T element : buffer) {
            if (element != null) {
                result[out++] = element;
            }
        }
        return result;
    }

    @NotNull
    public static String oreBlockRegistryName(boolean lean, @NotNull String materialName, int bucketIndex) {
        return (lean ? "ore_lean_" : "ore_") + materialName + "_" + bucketIndex;
    }

    public static boolean shouldSyncConfig(@Nullable String modId) {
        return GTValues.MODID.equals(modId);
    }

    public static int resolveSpecialFuelBurnTime(boolean isRubberSapling, boolean isWoodSlab,
                                                 boolean isDiamondBlock, boolean isDiamondItem) {
        if (isRubberSapling) {
            return RUBBER_SAPLING_BURN_TIME;
        }
        if (isWoodSlab) {
            return WOOD_SLAB_BURN_TIME;
        }
        if (isDiamondBlock) {
            return DIAMOND_BLOCK_BURN_TIME;
        }
        if (isDiamondItem) {
            return DIAMOND_BURN_TIME;
        }
        return NO_BURN_TIME_OVERRIDE;
    }

    public static int computeCompressedBlockBurnTime(long blockMaterialAmount, int dustBurnTime) {
        if (blockMaterialAmount <= 0 || dustBurnTime <= 0) {
            return NO_BURN_TIME_OVERRIDE;
        }
        double materialUnitsInBlock = blockMaterialAmount / (GTValues.M * 1.0D);
        return (int) (materialUnitsInBlock * dustBurnTime);
    }

    @NotNull
    public static ResourceLocation requireBlockRegistryName(@Nullable ResourceLocation registryName,
                                                            @Nullable String translationKey) {
        if (registryName == null) {
            throw new IllegalArgumentException("Block " + translationKey + " has no registry name.");
        }
        return registryName;
    }

    public static boolean shouldRefreshOreDictCache(boolean groovyScriptRunning, boolean jeiModuleEnabled,
                                                    boolean isServerSide) {
        return !groovyScriptRunning && (!jeiModuleEnabled || isServerSide);
    }
}
