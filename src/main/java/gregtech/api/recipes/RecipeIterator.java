package gregtech.api.recipes;

import gregtech.api.recipes.map.AbstractMapIngredient;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Iterator that yields all matching recipes from a RecipeMap's ingredient tree.
 * Supports an exclusion set to skip already-processed recipes, avoiding redundant hits.
 *
 * <p>Usage:
 * <pre>{@code
 * RecipeIterator iter = recipeMap.findRecipeIterator(items, fluids, canHandle);
 * if (iter != null) {
 *     while (iter.hasNext()) {
 *         Recipe recipe = iter.next();
 *         // process recipe...
 *         iter.exclude(recipe); // prevent re-finding this recipe
 *     }
 * }
 * }</pre>
 */
public class RecipeIterator implements Iterator<Recipe> {

    private int index;
    @Nullable
    private final List<List<AbstractMapIngredient>> ingredients;
    @NotNull
    private final RecipeMap<?> recipeMap;
    @NotNull
    private final Predicate<Recipe> filteredCanHandle;
    @Nullable
    private Recipe cachedNext;
    @NotNull
    private final Set<Recipe> exclusionSet;
    @NotNull
    private final Set<Recipe> yieldedSet;

    public RecipeIterator(@NotNull RecipeMap<?> recipeMap,
                          @Nullable List<List<AbstractMapIngredient>> ingredients,
                          @NotNull Predicate<Recipe> canHandle) {
        this.ingredients = ingredients;
        this.recipeMap = recipeMap;
        this.exclusionSet = new ReferenceOpenHashSet<>();
        this.yieldedSet = new ReferenceOpenHashSet<>();
        this.filteredCanHandle = recipe -> !exclusionSet.contains(recipe) && !yieldedSet.contains(recipe) &&
                canHandle.test(recipe);
    }

    /**
     * Add a recipe to the exclusion set. Future iterations will skip this recipe.
     */
    public void exclude(@NotNull Recipe recipe) {
        exclusionSet.add(recipe);
        if (cachedNext == recipe) {
            cachedNext = null;
        }
    }

    /**
     * Reset the iterator to the beginning, optionally clearing the exclusion set.
     */
    public void reset(boolean clearExclusions) {
        this.index = 0;
        this.cachedNext = null;
        this.yieldedSet.clear();
        if (clearExclusions) {
            this.exclusionSet.clear();
        }
    }

    @Nullable
    private Recipe findNext() {
        if (ingredients == null) return null;
        while (index < ingredients.size()) {
            Recipe r = recipeMap.recurseIngredientTreeFindRecipe(
                    ingredients, recipeMap.getLookup(), filteredCanHandle, index, 0,
                    recipeMap.initialSkipMask(ingredients, index));
            if (r != null) return r;
            ++index;
        }
        return null;
    }

    @Override
    public boolean hasNext() {
        if (cachedNext != null) return true;
        cachedNext = findNext();
        return cachedNext != null;
    }

    @Override
    @Nullable
    public Recipe next() {
        if (!hasNext()) return null;
        Recipe r = cachedNext;
        cachedNext = null;
        if (r != null) {
            yieldedSet.add(r);
        }
        return r;
    }
}
