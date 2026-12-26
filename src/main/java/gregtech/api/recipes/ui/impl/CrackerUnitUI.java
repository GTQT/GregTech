package gregtech.api.recipes.ui.impl;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ui.JeiRecipeLayout;
import gregtech.api.recipes.ui.RecipeMapUI;

import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

@ApiStatus.Internal
public class CrackerUnitUI<R extends RecipeMap<?>> extends RecipeMapUI<R> implements JeiRecipeLayout.Provider {

    public CrackerUnitUI(@NotNull R recipeMap) {
        super(recipeMap, true, true, false, true);
    }

    @Override
    public @NotNull JeiRecipeLayout createJeiLayout() {
        R map = recipeMap();
        JeiRecipeLayout.Builder layout = JeiRecipeLayout.builder().size(176, 166)
                .progressSegment(GTGuiTextures.PROGRESS_BAR_CRACKING_INPUT, 42, 42, 21, 19, 19,
                        Direction.UP, 200, 0.0f, 0.5f)
                .progressSegment(GTGuiTextures.PROGRESS_BAR_CRACKING, 78, 23, 20, 20, 20,
                        Direction.RIGHT, 200, 0.5f, 1.0f);
        addCircuitInputs(layout, map.getMaxInputs());
        addOutputs(layout, map.getMaxOutputs(), map.getMaxFluidOutputs());
        return layout.fluidSlot(false, 0, 52, 61, GTGuiTextures.CRACKING_OVERLAY_1)
                .fluidSlot(false, 1, 34, 61, GTGuiTextures.CRACKING_OVERLAY_1)
                .build();
    }

    static void addCircuitInputs(JeiRecipeLayout.Builder layout, int items) {
        int[] grid = determineSlotsGrid(items);
        int x = 52 - 18 * (grid[0] - 1);
        int y = 24 - 18 * (grid[1] - 1);
        for (int i = 0; i < items; i++) {
            layout.itemSlot(false, i, x + 18 * (i % grid[0]), y + 18 * (i / grid[0]), GTGuiTextures.CIRCUIT_OVERLAY);
        }
    }

    static void addOutputs(JeiRecipeLayout.Builder layout, int items, int fluids) {
        int primary = items == 0 ? fluids : items;
        int[] grid = determineSlotsGrid(primary);
        boolean groupOfTwelve = items + fluids == 12;
        int y = 33 - 9 * grid[1] - (groupOfTwelve ? 9 : 0);
        for (int i = 0; i < primary; i++) {
            int slotX = 106 + 18 * (i % grid[0]);
            int slotY = y + 18 * (i / grid[0]);
            if (items == 0) {
                layout.fluidSlot(true, i, slotX, slotY, GTGuiTextures.CRACKING_OVERLAY_2);
            } else {
                layout.itemSlot(true, i, slotX, slotY);
            }
        }
        if (items == 0 || fluids == 0) return;

        if (groupOfTwelve) y += 2;
        boolean beside = grid[1] >= fluids && grid[0] < 3;
        for (int i = 0; i < fluids; i++) {
            int column = beside ? grid[0] : i % 3;
            int row = beside ? i : grid[1] + i / 3;
            layout.fluidSlot(true, i, 106 + 18 * column, y + 18 * row, GTGuiTextures.CRACKING_OVERLAY_2);
        }
    }
}
