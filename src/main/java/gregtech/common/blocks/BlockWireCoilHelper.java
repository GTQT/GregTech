package gregtech.common.blocks;

import org.jetbrains.annotations.NotNull;

/**
 * Pure Java 8 tier, tooltip-formula, and model-variant helper for {@link BlockWireCoil}
 * with zero static initialization.
 */
public final class BlockWireCoilHelper {

    public static final int SMELTER_PARALLEL_PER_LEVEL = 32;
    public static final int PYROLYSE_TIER_ZERO_SPEED = 75;
    public static final int PYROLYSE_SPEED_STEP = 50;

    private BlockWireCoilHelper() {}

    public static int clampTier(int tier) {
        return Math.max(0, tier);
    }

    public static int compareTierDescending(int tierA, int tierB) {
        return Integer.compare(tierB, tierA);
    }

    @NotNull
    public static String formatModelVariant(boolean active, @NotNull String name) {
        return "active=" + active + ",variant=" + name;
    }

    public static int computeSmelterMaxParallelDisplay(int level) {
        return level * SMELTER_PARALLEL_PER_LEVEL;
    }

    public static int computePyrolyseSpeedPercent(int coilTier) {
        return coilTier == 0 ? PYROLYSE_TIER_ZERO_SPEED : PYROLYSE_SPEED_STEP * (coilTier + 1);
    }
}
