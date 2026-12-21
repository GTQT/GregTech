package gregtech.common.command;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Pure Java 8 collision deduplication and formatting helper for {@link CommandRecipeCheck}.
 */
public final class RecipeCheckHelper {

    private RecipeCheckHelper() {}

    @NotNull
    public static <T> Set<T> deduplicateCollisions(@NotNull T current,
                                                   @NotNull Collection<T> colliding,
                                                   @NotNull Map<T, ? extends Set<T>> recordedConflicts) {
        Set<T> unique = new LinkedHashSet<>();
        for (T candidate : colliding) {
            if (candidate == null || candidate.equals(current)) {
                continue;
            }
            Set<T> existing = recordedConflicts.get(candidate);
            if (existing != null && existing.contains(current)) {
                continue;
            }
            unique.add(candidate);
        }
        return unique;
    }

    public static int countTotalConflicts(@NotNull Map<?, ? extends Map<?, ? extends Set<?>>> mismatched) {
        int total = 0;
        for (Map<?, ? extends Set<?>> mapConflicts : mismatched.values()) {
            for (Set<?> set : mapConflicts.values()) {
                total += set.size();
            }
        }
        return total;
    }

    public static int countEmptyInputRecipes(@NotNull Map<?, ? extends Set<?>> emptyRecipes) {
        int total = 0;
        for (Set<?> set : emptyRecipes.values()) {
            total += set.size();
        }
        return total;
    }

    @NotNull
    public static String formatRecipeHeader(long eut, int duration, boolean hidden) {
        StringBuilder sb = new StringBuilder();
        sb.append("EU/t: ").append(eut).append(", Duration: ").append(duration);
        if (hidden) {
            sb.append(", hidden");
        }
        sb.append('\n');
        return sb.toString();
    }

    @NotNull
    public static String formatChancedEntry(@NotNull String description, int chance, int boost) {
        return "    " + description + " (Chance: " + chance + ", Boost: " + boost + ")\n";
    }

    @NotNull
    public static String formatMetaTileEntity(@NotNull String namespace, @NotNull String path, int count) {
        String id = "gregtech".equals(namespace) ? path : namespace + ":" + path;
        return "(MetaTileEntity) " + id + " * " + count;
    }

    @NotNull
    public static String formatRawStack(@Nullable String registryName, @Nullable String translationKey,
                                        int count, int damage) {
        String name = registryName != null ? registryName : (translationKey != null ? translationKey : "unknown");
        return name + " * " + count + " (Meta " + damage + ")";
    }
}
