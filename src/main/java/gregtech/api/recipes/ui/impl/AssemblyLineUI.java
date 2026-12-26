package gregtech.api.recipes.ui.impl;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ui.JeiRecipeLayout;
import gregtech.api.recipes.ui.RecipeMapUI;

import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.jetbrains.annotations.NotNull;

public final class AssemblyLineUI<R extends RecipeMap<?>> extends RecipeMapUI<R> implements JeiRecipeLayout.Provider {

    public AssemblyLineUI(@NotNull R recipeMap) {
        super(recipeMap, false, false, false, false);
    }

    @Override
    public @NotNull JeiRecipeLayout createJeiLayout() {
        JeiRecipeLayout.Builder layout = JeiRecipeLayout.builder().size(176, 176)
                .progress(GTGuiTextures.PROGRESS_BAR_ASSEMBLY_LINE, Direction.RIGHT, 200, 80, 1, 54, 72)
                .progress(GTGuiTextures.PROGRESS_BAR_ASSEMBLY_LINE_ARROW, Direction.UP, 200, 138, 19, 10, 18)
                .itemSlot(false, 16, 134, 37, GTGuiTextures.DATA_ORB_OVERLAY);
        for (int i = 0; i < 16; i++) {
            layout.itemSlot(false, i, 8 + i % 4 * 18, 1 + i / 4 * 18);
        }
        for (int i = 0; i < 4; i++) {
            layout.fluidSlot(false, i, 98, 1 + i * 18);
        }
        return layout.itemSlot(true, 0, 134, 1).build();
    }
}
