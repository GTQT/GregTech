package gregtech.api.pattern.element;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure, bootstrap-free helpers extracted from {@link IStructureElement} and {@link ElementUtility}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class StructureElementLogicHelper {

    public static final int SURVIVAL_SKIP = 0;
    public static final int SURVIVAL_REJECT = 1;
    public static final int SURVIVAL_REJECT_CONTINUE = 2;
    public static final int SURVIVAL_ACCEPT = 3;

    private StructureElementLogicHelper() {}

    @NotNull
    public static String formatTooltipLine(@Nullable String tip, @Nullable Object[] args) {
        String base = tip == null ? "" : tip;
        if (args == null || args.length == 0) {
            return base;
        }
        StringBuilder sb = new StringBuilder(base);
        for (Object arg : args) {
            sb.append(' ').append(arg);
        }
        return sb.toString();
    }

    public static int resolveSurvivalStep(boolean alreadyMatches,
                                          boolean hasBlocksToPlace,
                                          boolean hasSourceAndActor,
                                          boolean candidateAvailable,
                                          boolean placedSuccessfully,
                                          boolean consumedSuccessfully) {
        if (alreadyMatches) {
            return SURVIVAL_SKIP;
        }
        if (!hasBlocksToPlace || !hasSourceAndActor) {
            return SURVIVAL_REJECT_CONTINUE;
        }
        if (!candidateAvailable || !placedSuccessfully) {
            return SURVIVAL_REJECT;
        }
        if (!consumedSuccessfully) {
            throw new IllegalStateException(
                    "Survival placement succeeded in world but post-simulation item drain failed");
        }
        return SURVIVAL_ACCEPT;
    }

    @NotNull
    public static <T> List<T> filterNonNullNonEmpty(@Nullable Iterable<T> items,
                                                    @NotNull java.util.function.Predicate<T> isEmpty) {
        List<T> result = new ArrayList<>();
        if (items == null) {
            return result;
        }
        for (T item : items) {
            if (item != null && !isEmpty.test(item)) {
                result.add(item);
            }
        }
        return result;
    }

    public static int validateTierIndex(int tier, int tableLength) {
        if (tier < 0 || tier >= tableLength) {
            throw new IllegalArgumentException(
                    "Tier index " + tier + " out of bounds for table length " + tableLength);
        }
        return tier;
    }

    public static boolean matchesEnergyOutput(long voltage,
                                              long amperage,
                                              long targetVoltage,
                                              boolean minimumThroughput) {
        if (voltage < 0L || amperage < 0L) {
            return false;
        }
        if (!minimumThroughput) {
            return voltage <= targetVoltage;
        }
        if (targetVoltage <= 0L) {
            return true;
        }
        if (voltage == 0L || amperage == 0L) {
            return false;
        }
        long requiredVoltage = (targetVoltage - 1L) / amperage + 1L;
        return voltage >= requiredVoltage;
    }

    public static boolean matchesLaserOutputTier(int hatchTier, int targetTier, boolean minimumTier) {
        if (hatchTier < 0) {
            return false;
        }
        return minimumTier ? hatchTier >= targetTier : hatchTier <= targetTier;
    }
}
