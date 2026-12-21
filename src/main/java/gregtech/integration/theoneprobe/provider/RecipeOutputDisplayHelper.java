package gregtech.integration.theoneprobe.provider;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Pure thread-safe chance formatting, output aggregation, and layout decision helper for
 * {@link RecipeOutputInfoProvider}.
 */
public final class RecipeOutputDisplayHelper {

    private RecipeOutputDisplayHelper() {}

    /**
     * Thread-safe, locale-independent chance percentage formatter (replaces shared static {@link DecimalFormat}).
     */
    public static @NotNull String formatChance(int chance) {
        DecimalFormat df = new DecimalFormat("#.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return df.format(chance / 100.0D) + "%";
    }

    public static boolean shouldShowDetailed(int itemCount, int fluidCount, int detailLimit, boolean sneaking) {
        return !sneaking && ((long) itemCount + fluidCount) <= detailLimit;
    }

    public static boolean shouldCondense(int itemCount, int fluidCount) {
        return itemCount == 1 && fluidCount == 1;
    }

    public static int safeNonChancedCount(int listSize, int nonChancedAmt) {
        if (listSize <= 0 || nonChancedAmt <= 0) {
            return 0;
        }
        return Math.min(listSize, nonChancedAmt);
    }

    public static int rowDisplayLimit(int totalEntries, int maxEntriesPerRow) {
        if (totalEntries <= 0 || maxEntriesPerRow <= 0) {
            return 0;
        }
        return Math.min(totalEntries, maxEntriesPerRow);
    }

    public static int saturatingAdd(int current, int delta) {
        long sum = (long) current + delta;
        if (sum > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        if (sum < 0L) {
            return 0;
        }
        return (int) sum;
    }

    public static <T, K> @NotNull Map<K, Integer> aggregateUnique(@Nullable List<T> entries,
                                                                  @NotNull Predicate<T> emptyCheck,
                                                                  @NotNull Function<T, K> keyExtractor,
                                                                  @NotNull ToIntFunction<T> countExtractor) {
        if (entries == null || entries.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<K, Integer> map = new Object2ObjectLinkedOpenHashMap<>();
        for (T entry : entries) {
            if (entry == null || emptyCheck.test(entry)) {
                continue;
            }
            K key = keyExtractor.apply(entry);
            int delta = countExtractor.applyAsInt(entry);
            map.compute(key, (k, existing) -> saturatingAdd(existing == null ? 0 : existing, delta));
        }
        return map;
    }
}
