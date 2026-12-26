package gregtech.api.recipes.ui.impl;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ui.JeiRecipeLayout;
import gregtech.api.recipes.ui.RecipeMapUI;

import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public class FormingPressUI<R extends RecipeMap<?>> extends RecipeMapUI<R> implements JeiRecipeLayout.Provider {

    public FormingPressUI(@NotNull R recipeMap) {
        super(recipeMap, true, true, true, true);
    }

    @Override
    public @NotNull JeiRecipeLayout createJeiLayout() {
        R map = recipeMap();
        JeiRecipeLayout.Builder layout = JeiRecipeLayout.builder().size(176, 166)
                .progress(GTGuiTextures.PROGRESS_BAR_COMPRESS, Direction.RIGHT, 200, 78, 23, 20, 20);
        addItemGrid(layout, false, map.getMaxInputs() + map.getExtraInput(), map.getMaxFluidInputs());
        addItemGrid(layout, true, map.getMaxOutputs(), map.getMaxFluidOutputs());
        return layout.build();
    }

    static void addItemGrid(JeiRecipeLayout.Builder layout, boolean output, int items, int fluids) {
        int[] grid = determineSlotsGrid(items);
        int x = output ? 106 : 70 - 18 * grid[0];
        int y = 33 - 9 * grid[1];
        if (items + fluids == 12 || (!output && items >= 6 && fluids >= 2)) y -= 9;

        for (int i = 0; i < items; i++) {
            layout.itemSlot(output, i, x + 18 * (i % grid[0]), y + 18 * (i / grid[0]),
                    output ? GTGuiTextures.PRESS_OVERLAY_3 : inputOverlay(i));
        }
    }

    private static @Nullable UITexture inputOverlay(int index) {
        return switch (index) {
            case 0, 3 -> GTGuiTextures.PRESS_OVERLAY_2;
            case 1, 4 -> GTGuiTextures.PRESS_OVERLAY_4;
            case 2, 5 -> GTGuiTextures.PRESS_OVERLAY_1;
            default -> null;
        };
    }
}
