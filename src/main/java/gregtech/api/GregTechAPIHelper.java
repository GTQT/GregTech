package gregtech.api;

import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Pure Java 8 helper for {@link GregTechAPI} pattern cache and high-tier rules with zero static initialization.
 */
public final class GregTechAPIHelper {

    private GregTechAPIHelper() {}

    public static <K, T> void putPatterns(@NotNull Map<K, T[]> cache,
                                          @NotNull Map<K, Integer> counts,
                                          @NotNull K key,
                                          @NotNull T[] patterns,
                                          @NotNull Consumer<T> disposer) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(patterns, "patterns");
        Objects.requireNonNull(disposer, "disposer");
        T[] previous = cache.put(key, patterns);
        counts.put(key, patterns.length);
        if (previous != null && previous != patterns) {
            for (T element : previous) {
                if (element != null) {
                    disposer.accept(element);
                }
            }
        }
    }

    public static <K, T> boolean removePatternsIfMatch(@NotNull Map<K, T[]> cache,
                                                       @NotNull K key,
                                                       @NotNull T[] expected) {
        return cache.remove(key, expected);
    }

    public static <K> int getPatternCount(@NotNull Map<K, Integer> counts, @NotNull K key) {
        return counts.getOrDefault(key, 0);
    }

    public static void ensureHighTierNotInitialized(boolean alreadyInitialized) {
        if (alreadyInitialized) {
            throw new IllegalStateException("High-Tier is already initialized.");
        }
    }

    public static boolean resolveHighTier(boolean configHighTier, boolean eventHighTier) {
        return configHighTier || eventHighTier;
    }
}
