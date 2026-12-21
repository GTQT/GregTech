package gregtech.loaders.recipe.handlers;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.DustProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.loaders.recipe.RecyclingRecipeHelper;
import gregtech.loaders.recipe.RecyclingRecipes;

import java.util.ArrayList;

public class RecyclingRecipeHandler {

    public static void register() {
        // registers universal maceration recipes for specified ore prefixes
        for (OrePrefix orePrefix : OrePrefix.values()) {
            if (RecyclingRecipeHelper.isCrushingPrefixName(orePrefix.name())) {
                orePrefix.addProcessingHandler(PropertyKey.DUST, RecyclingRecipeHandler::processCrushing);
            }
        }
    }

    public static void processCrushing(OrePrefix thingPrefix, Material material, DustProperty property) {
        ArrayList<MaterialStack> materialStacks = new ArrayList<>();
        materialStacks.add(new MaterialStack(material, thingPrefix.getMaterialAmount(material)));
        materialStacks.addAll(thingPrefix.secondaryMaterials);
        // only ignore arc smelting for blacklisted prefixes if yielded material is the same as input material
        // if arc smelting gives different material, allow it
        boolean hasIngot = material.hasProperty(PropertyKey.INGOT);
        boolean arcSmeltsDifferent = hasIngot &&
                material.getProperty(PropertyKey.INGOT).getArcSmeltInto() != material;
        boolean ignoreArcSmelting = RecyclingRecipeHelper.shouldIgnoreArcSmelting(
                thingPrefix.name(), hasIngot, arcSmeltsDifferent);
        RecyclingRecipes.registerRecyclingRecipes(OreDictUnifier.get(thingPrefix, material), materialStacks,
                ignoreArcSmelting, thingPrefix);
    }
}
