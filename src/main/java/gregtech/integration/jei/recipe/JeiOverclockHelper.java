package gregtech.integration.jei.recipe;

import gregtech.api.GTValues;
import gregtech.api.util.GTUtility;
import gregtech.api.util.PostUhvVisibility;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure overclocking, tier-cycling, chance-scaling, calorific/computation math, and slot-bounds
 * helper for {@link GTRecipeWrapper} and {@link gregtech.integration.jei.basic.OreByProduct}.
 */
public final class JeiOverclockHelper {

    public static final int COLOR_DEFAULT = 0x111111;
    public static final int COLOR_OVERCLOCK_WARNING = 0xFFFF55;

    private JeiOverclockHelper() {}

    /**
     * Resolves the maximum selectable JEI overclock tier.
     * When high-tier content is enabled, allows up to {@link GTValues#MAX_TRUE}; otherwise caps at
     * {@link GTValues#UIV} (or {@code recipeTier} if a recipe itself exceeds UIV).
     */
    public static int resolveMaxOverclockTier(int recipeTier, boolean highTierEnabled) {
        int cap = highTierEnabled ? GTValues.MAX_TRUE : GTValues.UIV;
        int clampedRecipeTier = Math.max(GTValues.LV, Math.min(GTValues.MAX_TRUE, recipeTier));
        return Math.max(clampedRecipeTier, cap);
    }

    public static int resolveVisibleMaxOverclockTier(int recipeTier, boolean highTierEnabled) {
        return PostUhvVisibility.isPostUhvHidden() ? Math.max(recipeTier, GTValues.UHV) :
                resolveMaxOverclockTier(recipeTier, highTierEnabled);
    }

    /**
     * Cycles an overclock button tier on mouse click:
     * button 0 = increment (wrap), button 1 = decrement (wrap), button 2 = reset to {@code minTier},
     * any other button = {@code -1} (unhandled).
     */
    public static int cycleTier(int currentTier, int minTier, int maxTier, int mouseButton) {
        int effectiveMax = Math.max(minTier, maxTier);
        if (mouseButton == 0) {
            int next = currentTier + 1;
            return next > effectiveMax ? minTier : next;
        }
        if (mouseButton == 1) {
            int prev = currentTier - 1;
            return prev < minTier ? effectiveMax : prev;
        }
        if (mouseButton == 2) {
            return minTier;
        }
        return -1;
    }

    /**
     * Calculates JEI preview overclock {@code [eut, duration, color]} using overflow-safe {@code long} math.
     */
    public static @NotNull long[] calculateJeiOverclock(long recipeEUt, int recipeDuration, int displayTier) {
        int recipeTier = Math.max(GTValues.LV, GTUtility.getTierByVoltage(recipeEUt));
        int tierDifference = displayTier - recipeTier;
        if (tierDifference <= 0) {
            return new long[] { recipeEUt, recipeDuration, COLOR_DEFAULT };
        }
        double divisor = Math.pow(2.0D, tierDifference);
        double flooredDuration = Math.floor(recipeDuration / divisor);
        long color = flooredDuration <= 0.5D ? COLOR_OVERCLOCK_WARNING : COLOR_DEFAULT;
        long absEUt = recipeEUt == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(recipeEUt);
        long scaledEUt = scaleEUtByOverclocks(absEUt, tierDifference);
        long scaledDuration = Math.max(1L, (long) flooredDuration);
        return new long[] { scaledEUt, scaledDuration, color };
    }

    public static long scaleEUtByOverclocks(long baseEUt, int overclocks) {
        if (baseEUt <= 0L) {
            return 0L;
        }
        long eut = baseEUt;
        for (int i = 0; i < overclocks; i++) {
            if (eut > Long.MAX_VALUE / 4L) {
                return Long.MAX_VALUE;
            }
            eut *= 4L;
        }
        return eut;
    }

    /**
     * Builds the overclock tooltip tier table {@code [tier, eut, duration]} starting at the recipe's
     * base tier and ascending while overclocked EU/t stays within tier voltage and duration stays >= 1 tick.
     */
    public static @NotNull List<long[]> buildOverclockTierTable(long recipeEUt, int recipeDuration) {
        long absEUt = recipeEUt == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(recipeEUt);
        int recipeTier = GTUtility.getTierByVoltage(absEUt);
        if (recipeTier >= GTValues.V.length - 1 || recipeDuration < 1) {
            return Collections.emptyList();
        }
        List<long[]> tiers = new ArrayList<>();
        tiers.add(new long[] { recipeTier, absEUt, recipeDuration });
        long eut = absEUt;
        int duration = recipeDuration;
        for (int tier = recipeTier + 1; tier < GTValues.V.length; tier++) {
            int newDuration = duration / 2;
            if (newDuration < 1) {
                break;
            }
            eut *= 4L;
            duration = newDuration;
            tiers.add(new long[] { tier, eut, duration });
        }
        return tiers;
    }

    static @NotNull List<long[]> buildVisibleOverclockTierTable(long recipeEUt, int recipeDuration) {
        List<long[]> tiers = buildOverclockTierTable(recipeEUt, recipeDuration);
        if (PostUhvVisibility.isPostUhvHidden()) {
            tiers.removeIf(row -> !PostUhvVisibility.isTierVisible((int) row[0]));
        }
        return tiers;
    }

    public static int computeScrollStartIndex(int rawScrollOffset, int totalTiers) {
        if (totalTiers <= 0) {
            return 0;
        }
        return Math.floorMod(rawScrollOffset, totalTiers);
    }

    public static double calculateTotalChance(int baseChance, int chanceBoost, int displayTier, int recipeTier) {
        double chance = baseChance / 100.0D;
        double boost = chanceBoost / 100.0D;
        int tierDifference = Math.max(0, displayTier - recipeTier);
        return Math.min(chance + boost * tierDifference, 100.0D);
    }

    public static long computeTotalEu(long eut, long duration) {
        if (eut == 0L || duration <= 0L) {
            return 0L;
        }
        long absEUt = eut == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(eut);
        long magnitude = absEUt > Long.MAX_VALUE / duration ? Long.MAX_VALUE : absEUt * duration;
        return eut < 0L ? -magnitude : magnitude;
    }

    public static long computeMaxComputationEu(long recipeEUt, int duration, int minimumCWUt) {
        int safeCwu = Math.max(1, minimumCWUt);
        long absEUt = recipeEUt == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(recipeEUt);
        long totalEu = computeTotalEu(absEUt, Math.max(0, duration));
        return totalEu / safeCwu;
    }

    public static double computeCalorificValue(long totalEU, double averageInputAmount) {
        double safeAmount = Double.isNaN(averageInputAmount) || averageInputAmount <= 0.0D ? 1.0D : averageInputAmount;
        return (double) totalEU / safeAmount;
    }

    public static int safeChancedSlotIndex(int slotIndex, int maxInputs, int fixedOutputsSize, int chancedEntriesSize) {
        if (chancedEntriesSize <= 0) {
            return -1;
        }
        int outputIndex = slotIndex - maxInputs;
        int chancedIndex = outputIndex - fixedOutputsSize;
        if (chancedIndex < 0 || chancedIndex >= chancedEntriesSize) {
            return -1;
        }
        return chancedIndex;
    }

    public static boolean isValidSlotIndex(int slot, int size) {
        return slot >= 0 && slot < size;
    }
}
