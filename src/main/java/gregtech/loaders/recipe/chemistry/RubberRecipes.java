package gregtech.loaders.recipe.chemistry;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;

import org.jetbrains.annotations.Nullable;

import static gregtech.api.GTValues.SECOND;
import static gregtech.api.GTValues.VA;
import static gregtech.api.recipes.RecipeMaps.VULCANIZING_PRESS_RECIPES;
import static gregtech.api.unification.material.Materials.Sulfur;
import static gregtech.api.unification.ore.OrePrefix.dust;
import static gregtech.api.unification.ore.OrePrefix.dustSmall;
import static gregtech.api.unification.ore.OrePrefix.foil;
import static gregtech.api.unification.ore.OrePrefix.gear;
import static gregtech.api.unification.ore.OrePrefix.ingot;
import static gregtech.api.unification.ore.OrePrefix.plate;
import static gregtech.api.unification.ore.OrePrefix.ring;
import static gregtech.api.unification.ore.OrePrefix.stick;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDER_FOIL;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDER_GEAR;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDER_INGOT;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDER_PLATE;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDER_RING;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDER_ROD;

public class RubberRecipes {

    public static void init() {
        registerRecipes(Materials.RawRubber, Materials.Rubber, 0);
        registerRecipes(Materials.RawStyreneButadieneRubber, Materials.StyreneButadieneRubber, 1);
        registerRecipes(Materials.Polydimethylsiloxane, Materials.SiliconeRubber, 1);
    }

    public static void registerRecipes(Material input, Material output, int tier) {
        if (tier == 0) {
            // Use dustSmall Sulfur x 8 for uncatalyzed ULV vulcanization to avoid collision with catalyzed dust Sulfur x 1.
            registerShapeRecipes(input, output, tier, null, dustSmall, 8, 25 * SECOND);
            registerShapeRecipes(input, output, tier, Materials.Quicklime, dust, 1, 15 * SECOND);
        }
        registerShapeRecipes(input, output, tier, Materials.Magnesia, dust, 1, (tier + 1) * 10 * SECOND);
        registerShapeRecipes(input, output, tier, Materials.Zincite, dust, 1, (tier + 1) * 5 * SECOND);
    }

    private static void registerShapeRecipes(Material input, Material output, int tier,
                                             @Nullable Material catalyst,
                                             OrePrefix sulfurPrefix, int sulfurCount,
                                             int duration) {
        registerShapeRecipe(input, output, tier, catalyst, sulfurPrefix, sulfurCount, duration,
                SHAPE_EXTRUDER_INGOT, ingot, 4);
        registerShapeRecipe(input, output, tier, catalyst, sulfurPrefix, sulfurCount, duration,
                SHAPE_EXTRUDER_PLATE, plate, 4);
        registerShapeRecipe(input, output, tier, catalyst, sulfurPrefix, sulfurCount, duration,
                SHAPE_EXTRUDER_ROD, stick, 8);
        registerShapeRecipe(input, output, tier, catalyst, sulfurPrefix, sulfurCount, duration,
                SHAPE_EXTRUDER_RING, ring, 16);
        registerShapeRecipe(input, output, tier, catalyst, sulfurPrefix, sulfurCount, duration,
                SHAPE_EXTRUDER_FOIL, foil, 16);
        registerShapeRecipe(input, output, tier, catalyst, sulfurPrefix, sulfurCount, duration,
                SHAPE_EXTRUDER_GEAR, gear, 1);
    }

    private static void registerShapeRecipe(Material input, Material output, int tier,
                                            @Nullable Material catalyst,
                                            OrePrefix sulfurPrefix, int sulfurCount,
                                            int duration,
                                            MetaItem<?>.MetaValueItem shape,
                                            OrePrefix outputPrefix, int outputCount) {
        SimpleRecipeBuilder builder = VULCANIZING_PRESS_RECIPES.recipeBuilder();
        if (catalyst != null) {
            builder.notConsumable(dust, catalyst);
        }
        builder.notConsumable(shape)
                .input(dust, input, 4)
                .input(sulfurPrefix, Sulfur, sulfurCount)
                .output(outputPrefix, output, outputCount)
                .EUt(VA[tier])
                .duration(duration)
                .buildAndRegister();
    }
}
