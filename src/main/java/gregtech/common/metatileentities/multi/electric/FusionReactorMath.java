package gregtech.common.metatileentities.multi.electric;

/**
 * Pure energy, heat and overclock math for {@link MetaTileEntityFusionReactor}.
 */
public final class FusionReactorMath {

    public static final long ENERGY_PER_HATCH = 10_000_000L;
    public static final long HEAT_DECAY_PER_TICK = 10_000L;
    public static final int OPAQUE_ALPHA = 0xFF000000;

    private FusionReactorMath() {}

    /**
     * Internal buffer capacity: {@value #ENERGY_PER_HATCH} EU per energy hatch times the reactor multiplier,
     * saturating at {@link Long#MAX_VALUE}; non-positive inputs yield {@code 0}.
     */
    public static long calculateEnergyStorageCapacity(int energyInputAmount, long energyMultiplier) {
        if (energyInputAmount <= 0 || energyMultiplier <= 0) return 0L;
        long perMultiplier = ENERGY_PER_HATCH * energyInputAmount;
        if (perMultiplier > Long.MAX_VALUE / energyMultiplier) return Long.MAX_VALUE;
        return perMultiplier * energyMultiplier;
    }

    /**
     * Limits overclocks to the MK difference between reactor and recipe. A recipe without a fusion tier
     * ({@code 0}) may not overclock; a reactor below the recipe tier yields {@code 0}, never a negative amount.
     */
    public static int computeMaxFusionOverclocks(int reactorTier, int recipeFusionTier, int ocAmount) {
        int limit = recipeFusionTier == 0 ? 0 : reactorTier - recipeFusionTier;
        return Math.max(0, Math.min(limit, ocAmount));
    }

    /**
     * Heat drains by {@value #HEAT_DECAY_PER_TICK} per tick while idle, paused, or starved with no recipe progress.
     */
    public static long decayHeat(long heat, boolean active, boolean workingEnabled, boolean notEnoughEnergy,
                                 int progressTime) {
        if (heat <= 0L) return 0L;
        boolean starved = notEnoughEnergy && progressTime == 0;
        if (active && workingEnabled && !starved) return heat;
        return Math.max(0L, heat - HEAT_DECAY_PER_TICK);
    }

    /** Heat still missing before a recipe can start, never negative. */
    public static long computeHeatDeficit(long requiredHeat, long heat) {
        return heat >= requiredHeat ? 0L : requiredHeat - heat;
    }

    /** Whether the reactor buffer could ever reach the recipe's start heat. */
    public static boolean canStartFusionRecipe(long requiredHeat, long energyCapacity) {
        return requiredHeat <= energyCapacity;
    }

    /** Opaque ARGB ring colour for a fluid colour. */
    public static int resolveFusionRingColor(int fluidColor) {
        return OPAQUE_ALPHA | fluidColor;
    }

    /** Progress-bar fill {@code value / capacity} clamped to {@code [0, 1]}; {@code 0} if capacity is empty. */
    public static double computeBarRatio(long value, long capacity) {
        if (capacity <= 0 || value <= 0) return 0.0;
        if (value >= capacity) return 1.0;
        return (double) value / (double) capacity;
    }
}
