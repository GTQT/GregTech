package gregtech.loaders.recipe.handlers;

import gregtech.api.GTValues;
import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.IngotProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;

import net.minecraft.item.ItemStack;

import static gregtech.api.GTValues.HV;
import static gregtech.api.GTValues.IV;
import static gregtech.api.GTValues.LV;
import static gregtech.api.GTValues.VA;
import static gregtech.api.GTValues.VH;

public class PolarizingRecipeHandler {

    private static final OrePrefix[] POLARIZING_PREFIXES = new OrePrefix[] {
            OrePrefix.stick, OrePrefix.stickLong, OrePrefix.plate, OrePrefix.ingot, OrePrefix.plateDense,
            OrePrefix.rotor,
            OrePrefix.bolt, OrePrefix.screw, OrePrefix.wireFine, OrePrefix.foil, OrePrefix.ring, OrePrefix.block };

    public static void register() {
        for (OrePrefix orePrefix : POLARIZING_PREFIXES) {
            orePrefix.addProcessingHandler(PropertyKey.INGOT, PolarizingRecipeHandler::processPolarizing);
        }
    }

    public static void processPolarizing(OrePrefix polarizingPrefix, Material material, IngotProperty property) {
        Material magneticMaterial = property.getMagneticMaterial();

        if (magneticMaterial != null && polarizingPrefix.doGenerateItem(magneticMaterial)) {
            ItemStack magneticStack = OreDictUnifier.get(polarizingPrefix, magneticMaterial);
            RecipeMaps.POLARIZER_RECIPES.recipeBuilder() // polarizing
                    .input(polarizingPrefix, material)
                    .outputs(magneticStack)
                    .duration(PolarizingRecipeHelper.computeDuration(
                            material.getMass(), polarizingPrefix.getMaterialAmount(material), GTValues.M))
                    .EUt(getVoltageMultiplier(material))
                    .buildAndRegister();

            ModHandler.addSmeltingRecipe(new UnificationEntry(polarizingPrefix, magneticMaterial),
                    OreDictUnifier.get(polarizingPrefix, material)); // de-magnetizing
        }
    }

    private static int getVoltageMultiplier(Material material) {
        int category = PolarizingRecipeHelper.MATERIAL_OTHER;
        if (material == Materials.Iron || material == Materials.Steel) {
            category = PolarizingRecipeHelper.MATERIAL_IRON_OR_STEEL;
        } else if (material == Materials.Neodymium) {
            category = PolarizingRecipeHelper.MATERIAL_NEODYMIUM;
        } else if (material == Materials.Samarium) {
            category = PolarizingRecipeHelper.MATERIAL_SAMARIUM;
        }
        return PolarizingRecipeHelper.computeEUt(category, material.getBlastTemperature(),
                VH[LV], VH[HV], VH[IV], VA[LV]);
    }
}
