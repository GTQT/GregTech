package gregtech.common.blocks;

import gregtech.api.items.toolitem.ToolClasses;

import net.minecraft.util.BlockRenderLayer;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Pure Java 8 rules helper for battery, cleanroom, machine, steam, unique, and stone-variant blocks
 * with zero static initialization.
 */
public final class CasingBlockHelper {

    public static final String BATTERY_CAPACITY_TOOLTIP = "gregtech.universal.tooltip.energy_storage_capacity";
    public static final String BATTERY_EMPTY_TOOLTIP = "tile.battery_block.tooltip_empty";

    public static final String CLEANROOM_FILTER_TOOLTIP = "tile.cleanroom_casing.filter.tooltip";
    public static final String CLEANROOM_STERILE_TOOLTIP = "tile.cleanroom_casing.filter_sterile.tooltip";

    public static final String STEAM_BRONZE_TOOLTIP = "tile.steam_casing.bronze.tooltip";
    public static final String STEAM_STEEL_TOOLTIP = "tile.steam_casing.steel.tooltip";

    private CasingBlockHelper() {}

    @NotNull
    public static String formatBatteryName(@NotNull String enumName) {
        return enumName.toLowerCase(Locale.ROOT);
    }

    @NotNull
    public static String getBatteryTooltipKey(long capacity) {
        return capacity != 0L ? BATTERY_CAPACITY_TOOLTIP : BATTERY_EMPTY_TOOLTIP;
    }

    public static int getCleanroomHarvestLevel(boolean isPlascrete) {
        return isPlascrete ? 2 : 1;
    }

    @NotNull
    public static String getCleanroomHarvestTool(boolean isPlascrete) {
        return isPlascrete ? ToolClasses.PICKAXE : ToolClasses.WRENCH;
    }

    @Nullable
    public static String getCleanroomFilterTooltipKey(@Nullable BlockCleanroomCasing.CasingType type) {
        if (type == BlockCleanroomCasing.CasingType.FILTER_CASING) {
            return CLEANROOM_FILTER_TOOLTIP;
        }
        if (type == BlockCleanroomCasing.CasingType.FILTER_CASING_STERILE) {
            return CLEANROOM_STERILE_TOOLTIP;
        }
        return null;
    }

    @NotNull
    public static String formatVoltageCasingName(@NotNull String voltageName) {
        return voltageName.toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    public static boolean shouldShowMachineCasingInTab(int ordinal, int uhvOrdinal, boolean isHighTier) {
        return ordinal <= uhvOrdinal || isHighTier;
    }

    @Nullable
    public static String getSteamCasingTooltipKey(int ordinal) {
        if (ordinal < 0) {
            return null;
        }
        if (ordinal < 2) {
            return STEAM_BRONZE_TOOLTIP;
        }
        if (ordinal < 4) {
            return STEAM_STEEL_TOOLTIP;
        }
        return null;
    }

    public static boolean isUniqueCasingBloomEnabled(@Nullable BlockUniqueCasing.UniqueCasingType type,
                                                     boolean coilsActiveEmissiveTextures) {
        if (coilsActiveEmissiveTextures && type == BlockUniqueCasing.UniqueCasingType.MOLYBDENUM_DISILICIDE_COIL) {
            return true;
        }
        return type == BlockUniqueCasing.UniqueCasingType.HEAT_VENT;
    }

    public static boolean isUniqueCasingBaseLayer(@Nullable BlockUniqueCasing.UniqueCasingType type,
                                                  @Nullable BlockRenderLayer layer) {
        if (type == BlockUniqueCasing.UniqueCasingType.MOLYBDENUM_DISILICIDE_COIL) {
            return layer == BlockRenderLayer.SOLID;
        }
        return layer == BlockRenderLayer.CUTOUT;
    }

    public static boolean matchesUniqueCasingSecondaryLayer(@Nullable BlockRenderLayer layer,
                                                            boolean bloomEnabled,
                                                            @Nullable BlockRenderLayer effectiveBloomLayer) {
        if (bloomEnabled) {
            return layer != null && layer == effectiveBloomLayer;
        }
        return layer == BlockRenderLayer.CUTOUT;
    }

    public static boolean isSmoothStoneVariant(@Nullable StoneVariantBlock.StoneVariant variant) {
        return variant == StoneVariantBlock.StoneVariant.SMOOTH;
    }

    public static boolean isConcreteStoneType(@Nullable StoneVariantBlock.StoneType type) {
        return type == StoneVariantBlock.StoneType.CONCRETE_LIGHT ||
                type == StoneVariantBlock.StoneType.CONCRETE_DARK;
    }
}
