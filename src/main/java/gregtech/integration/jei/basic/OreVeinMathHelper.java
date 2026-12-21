package gregtech.integration.jei.basic;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Pure height-clamping, ore-weight percentage, consecutive-grouping, and layered-vein tooltip key
 * calculations for {@link GTOreInfo}.
 */
public final class OreVeinMathHelper {

    private OreVeinMathHelper() {}

    public static int resolveMaxHeight(int rawMax, boolean cubicChunksLoaded) {
        if (!cubicChunksLoaded && rawMax == Integer.MAX_VALUE) {
            return 255;
        }
        return rawMax;
    }

    public static int resolveMinHeight(int rawMin, boolean cubicChunksLoaded) {
        if (!cubicChunksLoaded && rawMin == Integer.MIN_VALUE) {
            return 0;
        }
        return rawMin;
    }

    public static int computeWeightPercent(int entryWeight, int totalWeight) {
        if (totalWeight <= 0 || entryWeight <= 0) {
            return 0;
        }
        return (int) Math.round((entryWeight / (double) totalWeight) * 100.0D);
    }

    public static @NotNull List<Integer> computeOreWeightPercents(@Nullable List<Integer> entryWeights,
                                                                  int totalWeight, int outputCount) {
        if (entryWeights == null || entryWeights.isEmpty() || totalWeight <= 0 || outputCount <= 0) {
            return Collections.emptyList();
        }
        int limit = Math.min(outputCount, entryWeights.size());
        List<Integer> percents = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            Integer weight = entryWeights.get(i);
            percents.add(computeWeightPercent(weight == null ? 0 : weight, totalWeight));
        }
        return percents;
    }

    public static int safeGetOreWeight(@Nullable List<Integer> oreWeights, int index) {
        if (oreWeights == null || index < 0 || index >= oreWeights.size()) {
            return -1;
        }
        return oreWeights.get(index);
    }

    public static int computeWeightTooltipEntryIndex(int slotIndex, int entryCount) {
        int idx = slotIndex - 2;
        return idx >= 0 && idx < entryCount ? idx : -1;
    }

    /**
     * Groups consecutive items sharing the same key (used to collapse stone variants of the same ore).
     * Safely returns an empty list on null or empty input.
     */
    public static <T, K> @NotNull List<List<T>> groupByConsecutiveKey(@Nullable List<T> items,
                                                                      @NotNull Function<T, K> keyExtractor,
                                                                      boolean singleGroup) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        List<List<T>> grouped = new ArrayList<>();
        if (singleGroup) {
            grouped.add(new ArrayList<>(items));
            return grouped;
        }
        List<T> current = new ArrayList<>();
        T first = items.get(0);
        K prevKey = keyExtractor.apply(first);
        current.add(first);
        for (int i = 1; i < items.size(); i++) {
            T item = items.get(i);
            K key = keyExtractor.apply(item);
            if (!Objects.equals(prevKey, key)) {
                grouped.add(new ArrayList<>(current));
                current.clear();
                prevKey = key;
            }
            current.add(item);
        }
        grouped.add(new ArrayList<>(current));
        return grouped;
    }

    public static @Nullable String layeredTooltipHeaderKey(int slotIndex) {
        switch (slotIndex) {
            case 2:
                return "gregtech.jei.ore.primary_1";
            case 3:
                return "gregtech.jei.ore.secondary_1";
            case 4:
                return "gregtech.jei.ore.between_1";
            case 5:
                return "gregtech.jei.ore.sporadic_1";
            default:
                return null;
        }
    }

    public static @Nullable String layeredTooltipDetailKey(int slotIndex) {
        switch (slotIndex) {
            case 2:
                return "gregtech.jei.ore.primary_2";
            case 3:
                return "gregtech.jei.ore.secondary_2";
            case 4:
                return "gregtech.jei.ore.between_2";
            case 5:
                return "gregtech.jei.ore.sporadic_2";
            default:
                return null;
        }
    }
}
