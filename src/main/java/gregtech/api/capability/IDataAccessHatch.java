package gregtech.api.capability;

import gregtech.api.recipes.Recipe;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;

public interface IDataAccessHatch {

    /**
     * If passed a {@code seen} context, you must use {@link #isRecipeAvailable(Recipe, Collection)} to prevent
     * infinite recursion
     *
     * @param recipe the recipe to check
     * @return if the recipe is available for use
     */
    default boolean isRecipeAvailable(@NotNull Recipe recipe) {
        Collection<IDataAccessHatch> list = new ArrayList<>();
        list.add(this);
        return isRecipeAvailable(recipe, list);
    }

    /**
     * @param recipe the recipe to check
     * @param seen   the hatches already checked
     * @return if the recipe is available for use
     */
    boolean isRecipeAvailable(@NotNull Recipe recipe, @NotNull Collection<IDataAccessHatch> seen);

    /**
     * Tests a group of data access hatches without revisiting hatches already present in {@code seen}.
     */
    static boolean anyRecipeAvailable(Iterable<? extends IDataAccessHatch> hatches,
                                      Collection<IDataAccessHatch> seen, Recipe recipe) {
        for (IDataAccessHatch hatch : hatches) {
            if (seen.contains(hatch)) continue;
            if (hatch.isRecipeAvailable(recipe, seen)) return true;
        }
        return false;
    }

    /**
     * @return true if this Data Access Hatch is creative or not
     */
    boolean isCreative();
}
