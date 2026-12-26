package gregtech.api.recipes.ui.impl;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ui.JeiRecipeLayout;
import gregtech.api.recipes.ui.RecipeMapUI;

import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

@ApiStatus.Internal
public class CokeOvenUI<R extends RecipeMap<?>> extends RecipeMapUI<R> implements JeiRecipeLayout.Provider {

    public CokeOvenUI(@NotNull R recipeMap) {
        super(recipeMap, false, false, false, false);
    }

    @Override
    public @NotNull JeiRecipeLayout createJeiLayout() {
        return JeiRecipeLayout.builder().size(176, 100)
                .progress(GTGuiTextures.PROGRESS_BAR_COKE_OVEN, Direction.RIGHT, 200, 70, 19, 36, 18)
                .itemSlot(false, 0, 52, 10)
                .itemSlot(true, 0, 106, 10)
                .fluidSlot(true, 0, 106, 28)
                .build();
    }
}
