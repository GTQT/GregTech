package gregtech.api.recipes.ui.impl;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ui.JeiRecipeLayout;
import gregtech.api.recipes.ui.RecipeMapUI;

import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

@ApiStatus.Internal
public class ResearchStationUI<R extends RecipeMap<?>> extends RecipeMapUI<R> implements JeiRecipeLayout.Provider {

    public ResearchStationUI(@NotNull R recipeMap) {
        super(recipeMap, true, true, true, true);
    }

    @Override
    public @NotNull JeiRecipeLayout createJeiLayout() {
        return JeiRecipeLayout.builder().size(176, 166)
                .image(GTGuiTextures.PROGRESS_BAR_RESEARCH_STATION_BASE, 10, 0, 84, 60)
                .progressSegment(GTGuiTextures.PROGRESS_BAR_RESEARCH_STATION_1, 72, 28, 54, 5, 54,
                        Direction.RIGHT, 200, 0.0f, 0.75f)
                .progressSegment(GTGuiTextures.PROGRESS_BAR_RESEARCH_STATION_2, 119, 32, 10, 18, 18,
                        Direction.DOWN, 200, 0.75f, 1.0f)
                .itemSlot(true, 0, 115, 50, GTGuiTextures.DATA_ORB_OVERLAY)
                .itemSlot(false, 1, 43, 21, GTGuiTextures.SCANNER_OVERLAY)
                .itemSlot(false, 0, 97, 21, GTGuiTextures.RESEARCH_STATION_OVERLAY)
                .build();
    }
}
