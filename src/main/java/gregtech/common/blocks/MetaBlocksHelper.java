package gregtech.common.blocks;

import net.minecraft.block.properties.IProperty;

import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Pure Java 8 block bucketing, generation-predicate, registry-naming, property-serialization,
 * and tint-dispatch helper for {@link MetaBlocks} with zero static initialization.
 */
public final class MetaBlocksHelper {

    public static final int MATERIALS_PER_BLOCK = 16;
    public static final int ORE_MATERIAL_TINT_INDEX = 1;
    public static final int SURFACE_ROCK_DEFAULT_TINT = -1;
    public static final int ORE_DEFAULT_TINT = 0xFFFFFF;
    public static final int ULV_CASING_TINT = 0xFFFFFF;

    private MetaBlocksHelper() {}

    public static int computeMetaBlockId(int materialId) {
        if (materialId < 0) {
            throw new IllegalArgumentException("Material ID must be non-negative: " + materialId);
        }
        return materialId / MATERIALS_PER_BLOCK;
    }

    public static int computeSubBlockId(int materialId) {
        if (materialId < 0) {
            throw new IllegalArgumentException("Material ID must be non-negative: " + materialId);
        }
        return materialId % MATERIALS_PER_BLOCK;
    }

    public static <T> void packByMaterialId(@NotNull Iterable<T> items,
                                            @NotNull Predicate<T> filter,
                                            @NotNull ToIntFunction<T> idExtractor,
                                            @NotNull IntFunction<T[]> arrayFactory,
                                            @Nullable T emptyFiller,
                                            @NotNull ObjIntConsumer<T[]> blockConsumer) {
        Int2ObjectMap<T[]> blocksToGenerate = new Int2ObjectAVLTreeMap<>();
        for (T item : items) {
            if (!filter.test(item)) {
                continue;
            }
            int id = idExtractor.applyAsInt(item);
            int metaBlockId = computeMetaBlockId(id);
            int subBlockId = computeSubBlockId(id);

            T[] slots = blocksToGenerate.get(metaBlockId);
            if (slots == null) {
                slots = arrayFactory.apply(MATERIALS_PER_BLOCK);
                Arrays.fill(slots, emptyFiller);
                blocksToGenerate.put(metaBlockId, slots);
            }
            slots[subBlockId] = item;
        }
        for (Int2ObjectMap.Entry<T[]> entry : blocksToGenerate.int2ObjectEntrySet()) {
            blockConsumer.accept(entry.getValue(), entry.getIntKey());
        }
    }

    public static boolean shouldGenerateFrame(boolean hasDust, boolean hasGenerateFrameFlag) {
        return hasDust && hasGenerateFrameFlag;
    }

    public static boolean shouldGenerateSurfaceRock(boolean hasOre, boolean hasDust) {
        return hasOre && hasDust;
    }

    public static boolean shouldGenerateCompressed(boolean hasIngot, boolean hasGem,
                                                   boolean hasForceGenerateBlock, boolean blockPrefixIgnored) {
        return (hasIngot || hasGem || hasForceGenerateBlock) && !blockPrefixIgnored;
    }

    public static boolean shouldGenerateSheet(boolean hasGenerateSheetFlag, boolean sheetPrefixIgnored) {
        return hasGenerateSheetFlag && !sheetPrefixIgnored;
    }

    @NotNull
    public static String generatedBlockRegistryName(@NotNull String category, int index) {
        return "meta_block_" + category + "_" + index;
    }

    @NotNull
    public static String lampRegistryName(@NotNull String colorName, boolean borderless) {
        return borderless ? "borderless_" + colorName + "_lamp" : colorName + "_lamp";
    }

    @NotNull
    public static String lampTranslationKey(@NotNull String colorName, boolean borderless) {
        return borderless ? "gregtech_lamp_borderless." + colorName : "gregtech_lamp." + colorName;
    }

    public static int resolveSurfaceRockTint(int tintIndex, int materialRgb) {
        return tintIndex == ORE_MATERIAL_TINT_INDEX ? materialRgb : SURFACE_ROCK_DEFAULT_TINT;
    }

    public static int resolveOreTint(int tintIndex, int materialRgb) {
        return tintIndex == ORE_MATERIAL_TINT_INDEX ? materialRgb : ORE_DEFAULT_TINT;
    }

    public static int resolveMachineCasingTint(boolean isUlv, int defaultPaintingColor) {
        return isUlv ? ULV_CASING_TINT : defaultPaintingColor;
    }

    @NotNull
    public static String statePropertiesToString(@NotNull Map<IProperty<?>, Comparable<?>> properties) {
        if (properties.isEmpty()) {
            return "normal";
        }
        List<Map.Entry<IProperty<?>, Comparable<?>>> entries = new ArrayList<>(properties.entrySet());
        entries.sort(Comparator.comparing(entry -> entry.getKey().getName()));

        StringBuilder builder = new StringBuilder();
        for (Map.Entry<IProperty<?>, Comparable<?>> entry : entries) {
            if (builder.length() != 0) {
                builder.append(',');
            }
            IProperty<?> property = entry.getKey();
            builder.append(property.getName());
            builder.append('=');
            builder.append(getPropertyName(property, entry.getValue()));
        }
        return builder.toString();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> String getPropertyName(IProperty<T> property, Comparable<?> value) {
        return property.getName((T) value);
    }
}
