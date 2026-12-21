package gregtech.common.blocks.explosive;

import org.jetbrains.annotations.Nullable;

/**
 * Pure Java 8 fuse, ignition, harvest, and tooltip decision helper for {@link BlockGTExplosive}
 * with zero static initialization.
 */
public final class ExplosiveBlockHelper {

    public static final int IGNITE_ACTION_NONE = 0;
    public static final int IGNITE_ACTION_DAMAGE_FLINT = 1;
    public static final int IGNITE_ACTION_CONSUME_FIRE_CHARGE = 2;
    public static final int IGNITE_ACTION_NO_ITEM_COST = 3;

    public static final String BREAKING_TOOLTIP_KEY = "tile.gt_explosive.breaking_tooltip";
    public static final String LIGHTING_TOOLTIP_KEY = "tile.gt_explosive.lighting_tooltip";

    private ExplosiveBlockHelper() {}

    public static int chainFuseRandomBound(int fuseLength) {
        return fuseLength >= 4 ? fuseLength / 4 : 0;
    }

    public static int chainFuseBase(int fuseLength) {
        return fuseLength >= 8 ? fuseLength / 8 : 0;
    }

    public static int computeChainFuse(int fuseLength, int randomRoll) {
        return randomRoll + chainFuseBase(fuseLength);
    }

    public static int resolveIgnitionAction(boolean stackEmpty, boolean isFlintAndSteel, boolean isFireCharge,
                                            boolean isCreativeMode) {
        if (stackEmpty) {
            return IGNITE_ACTION_NONE;
        }
        if (isFlintAndSteel) {
            return IGNITE_ACTION_DAMAGE_FLINT;
        }
        if (isFireCharge) {
            return isCreativeMode ? IGNITE_ACTION_NO_ITEM_COST : IGNITE_ACTION_CONSUME_FIRE_CHARGE;
        }
        return IGNITE_ACTION_NONE;
    }

    public static boolean shouldPrimeOnHarvest(boolean hasHarvester, boolean isSneaking) {
        return hasHarvester && !isSneaking;
    }

    @Nullable
    public static String breakingTooltipKey(boolean explodeOnMine) {
        return explodeOnMine ? BREAKING_TOOLTIP_KEY : null;
    }

    @Nullable
    public static String lightingTooltipKey(boolean canRedstoneActivate) {
        return !canRedstoneActivate ? LIGHTING_TOOLTIP_KEY : null;
    }
}
