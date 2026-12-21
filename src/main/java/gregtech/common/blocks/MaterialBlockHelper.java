package gregtech.common.blocks;

import gregtech.api.items.toolitem.ToolClasses;

import org.jetbrains.annotations.NotNull;

/**
 * Pure Java 8 property, flammability, harvest, and debug-label helper for {@link BlockMaterialBase},
 * {@link BlockCompressed}, {@link BlockFrame}, and {@link BlockSheet} with zero static initialization.
 */
public final class MaterialBlockHelper {

    public static final int FLAMMABLE_FLAMMABILITY = 20;
    public static final int FLAMMABLE_FIRE_SPREAD_SPEED = 5;

    public static final int COMPRESSED_KIND_ROCK = 0;
    public static final int COMPRESSED_KIND_METAL = 1;
    public static final int COMPRESSED_KIND_SAND = 2;

    private MaterialBlockHelper() {}

    public static int resolveMaterialMetaIndex(int meta, int allowedSize) {
        if (meta < 0 || meta >= allowedSize) {
            return 0;
        }
        return meta;
    }

    public static int resolveFlammability(boolean isFlammable, int defaultFlammability) {
        return isFlammable ? FLAMMABLE_FLAMMABILITY : defaultFlammability;
    }

    public static int resolveFireSpreadSpeed(boolean isFlammable, int defaultFireSpreadSpeed) {
        return isFlammable ? FLAMMABLE_FIRE_SPREAD_SPEED : defaultFireSpreadSpeed;
    }

    public static int classifyCompressedMaterialKind(boolean hasGem, boolean hasIngot, boolean hasDust) {
        if (hasGem) {
            return COMPRESSED_KIND_ROCK;
        }
        if (hasIngot) {
            return COMPRESSED_KIND_METAL;
        }
        if (hasDust) {
            return COMPRESSED_KIND_SAND;
        }
        return COMPRESSED_KIND_ROCK;
    }

    @NotNull
    public static String resolveCompressedHarvestTool(boolean isSolid, boolean hasDust) {
        if (isSolid) {
            return ToolClasses.PICKAXE;
        }
        if (hasDust) {
            return ToolClasses.SHOVEL;
        }
        return ToolClasses.PICKAXE;
    }

    public static int resolveCompressedHarvestLevel(boolean hasDust, int materialHarvestLevel) {
        return hasDust ? materialHarvestLevel : 0;
    }

    @NotNull
    public static String resolveWoodOrMetalHarvestTool(boolean isWood) {
        return isWood ? ToolClasses.AXE : ToolClasses.WRENCH;
    }

    @NotNull
    public static String formatDebugMetaItemId(@NotNull String prefix, @NotNull String materialCamelCase) {
        return "MetaItem Id: " + prefix + materialCamelCase;
    }
}
