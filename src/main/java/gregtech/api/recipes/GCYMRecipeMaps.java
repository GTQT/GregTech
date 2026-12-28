package gregtech.api.recipes;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.builders.BlastRecipeBuilder;
import gregtech.core.sound.GTSoundEvents;

public final class GCYMRecipeMaps {

    public static final RecipeMap<BlastRecipeBuilder> ALLOY_BLAST_RECIPES = new RecipeMapBuilder<>(
            "alloy_blast_smelter", new BlastRecipeBuilder())
            .itemInputs(9)
            .itemOutputs(0)
            .fluidInputs(3)
            .fluidOutputs(1)
            .uiBuilder(b -> {
                for (int i = 0; i < 9; i++) {
                    b.itemSlotOverlay(GTGuiTextures.FURNACE_OVERLAY_1, i, false);
                }
                for (int i = 0; i < 3; i++) {
                    b.fluidSlotOverlay(GTGuiTextures.FURNACE_OVERLAY_2, i, false);
                }
                b.progressBar(GTGuiTextures.PROGRESS_BAR_ARROW);
            })
            .sound(GTSoundEvents.FURNACE)
            .build();

    private GCYMRecipeMaps() {}
}
