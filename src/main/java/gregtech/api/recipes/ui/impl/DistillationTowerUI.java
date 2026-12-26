package gregtech.api.recipes.ui.impl;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ui.JeiRecipeLayout;
import gregtech.api.recipes.ui.RecipeMapUI;

import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class DistillationTowerUI<R extends RecipeMap<?>> extends RecipeMapUI<R> implements JeiRecipeLayout.Provider {

    public DistillationTowerUI(@NotNull R recipeMap) {
        super(recipeMap, true, true, true, false);
    }

    @Override
    public @NotNull JeiRecipeLayout createJeiLayout() {
        R map = recipeMap();
        int items = map.getMaxInputs() + map.getExtraInput();
        int fluids = map.getMaxFluidInputs();
        int inputY = bottomRowY(items, fluids) - 18;
        if (items == 6 && fluids == 2) inputY -= 9;

        JeiRecipeLayout.Builder layout = JeiRecipeLayout.builder().size(176, 166)
                .progress(GTGuiTextures.PROGRESS_BAR_DISTILLATION_TOWER, Direction.RIGHT, 200, 47, 8, 66, 58)
                .itemSlot(false, 0, 22, inputY, GTGuiTextures.DUST_OVERLAY)
                .itemSlot(false, 1, 40, inputY, GTGuiTextures.DUST_OVERLAY)
                .fluidSlot(false, 0, 58, inputY, GTGuiTextures.BEAKER_OVERLAY_1);
        addOutputs(layout, map.getMaxOutputs(), map.getMaxFluidOutputs());
        return layout.build();
    }

    private static int bottomRowY(int items, int fluids) {
        int rows = determineSlotsGrid(items == 0 ? fluids : items)[1];
        return 55 + 9 * (rows - 1);
    }

    static void addOutputs(JeiRecipeLayout.Builder layout, int items, int fluids) {
        boolean groupOfTwelve = items + fluids == 12;
        int y = bottomRowY(items, fluids) - (groupOfTwelve ? 9 : 0);
        if (items == 0) {
            layout.fluidSlot(true, 0, 94, y, GTGuiTextures.BEAKER_OVERLAY_2);
            return;
        }

        layout.itemSlot(true, 0, 94, y, GTGuiTextures.DUST_OVERLAY);
        if (groupOfTwelve) y += 2;
        for (int i = 0; i < fluids; i++) {
            layout.fluidSlot(true, i, 113 + 18 * (i % 3), y - 18 * (i / 3), beakerOverlay(i));
        }
    }

    private static @Nullable UITexture beakerOverlay(int index) {
        return switch (index) {
            case 0, 3, 6, 9 -> GTGuiTextures.BEAKER_OVERLAY_2;
            case 1, 4, 7, 10 -> GTGuiTextures.BEAKER_OVERLAY_3;
            case 2, 5, 8, 11 -> GTGuiTextures.BEAKER_OVERLAY_4;
            default -> null;
        };
    }
}
