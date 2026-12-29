package gregtech.common.blocks;

import gregtech.api.items.toolitem.ToolClasses;

import net.minecraft.util.EnumFacing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;

/**
 * Pure Java 8 drop, metadata, harvest, and fire-source helper for {@link BlockOre},
 * {@link BlockLeanOre}, {@link BlockSurfaceRock}, and {@link BlockBrittleCharcoal}
 * with zero static initialization.
 */
public final class BlockOreHelper {

    public static final int LEGACY_STONE_TYPE_ID_LIMIT = 16;
    public static final int ORE_MAX_FORTUNE = 3;
    public static final int SURFACE_ROCK_BASE_DROP = 3;
    public static final int BRITTLE_CHARCOAL_BASE_DROP = 1;
    public static final int BRITTLE_CHARCOAL_EXTRA_BOUND = 2;

    private BlockOreHelper() {}

    public static boolean isGroundMaterial(@Nullable String harvestTool) {
        return ToolClasses.SHOVEL.equals(harvestTool);
    }

    public static int resolveMetaIndex(int meta, int allowedSize) {
        if (meta < 0 || meta >= allowedSize) {
            return 0;
        }
        return meta;
    }

    public static boolean shouldDropSelfOnEmptyUnifier(boolean shouldBeDroppedAsItem, int stoneTypeId) {
        return shouldBeDroppedAsItem || stoneTypeId < LEGACY_STONE_TYPE_ID_LIMIT;
    }

    public static int resolveDamageDropped(boolean hasPrimaryDrop, int primaryDropDamage) {
        return hasPrimaryDrop ? primaryDropDamage : 0;
    }

    public static int computeOreFortuneBound(int fortune) {
        int clamped = Math.max(0, fortune);
        return Math.min(clamped, ORE_MAX_FORTUNE) + 1;
    }

    public static int rollOreDropQuantity(int fortune, @NotNull Random random) {
        return 1 + random.nextInt(computeOreFortuneBound(fortune));
    }

    public static int computeLeanOreFortuneBound(int fortune) {
        int clamped = Math.max(0, fortune);
        return clamped == Integer.MAX_VALUE ? Integer.MAX_VALUE : clamped + 1;
    }

    public static int rollLeanOreDropQuantity(int fortune, @NotNull Random random) {
        return 1 + random.nextInt(computeLeanOreFortuneBound(fortune));
    }

    /**
     * Rolls the number of material drops from GT5U's small-ore formula. Fortune is applied to the ore multiplier
     * exactly as in GT5U before the result is halved.
     */
    public static int rollLeanOreDropCount(int oreMultiplier, int fortune, @NotNull Random random) {
        int bonus = fortune > 0 ? random.nextInt(1 + fortune * oreMultiplier) / 2 : 0;
        return Math.max(1, oreMultiplier + bonus);
    }

    /**
     * GT5U's stone-dust chance for small ores: {@code nextInt(3 + fortune) > 1}.
     */
    public static boolean rollLeanOreStoneDust(int fortune, @NotNull Random random) {
        return random.nextInt(3 + fortune) > 1;
    }

    public static int resolveHarvestLevel(int stoneHarvestLevel, int materialHarvestLevel) {
        return Math.max(stoneHarvestLevel, materialHarvestLevel);
    }

    public static boolean isFireSource(@Nullable EnumFacing side, boolean stoneFlammable) {
        return side == EnumFacing.UP && stoneFlammable;
    }

    public static boolean shouldIncludeSubBlock(boolean isMatchingTab, boolean shouldBeDroppedAsItem) {
        return isMatchingTab && shouldBeDroppedAsItem;
    }

    public static int computeSurfaceRockDropBound(int fortune) {
        int clamped = Math.max(0, fortune);
        double raw = 2.0D + clamped * 1.5D;
        return raw >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) raw;
    }

    public static int rollSurfaceRockDropAmount(int fortune, @NotNull Random random) {
        return SURFACE_ROCK_BASE_DROP + random.nextInt(computeSurfaceRockDropBound(fortune));
    }

    public static int rollBrittleCharcoalDropAmount(@NotNull Random random) {
        return BRITTLE_CHARCOAL_BASE_DROP + random.nextInt(BRITTLE_CHARCOAL_EXTRA_BOUND);
    }
}
