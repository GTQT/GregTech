package gregtech.loaders.recipe.handlers;

import gregtech.api.GTValues;
import gregtech.api.recipes.ModHandler;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTUtility;

import static gregtech.api.GTValues.EV;
import static gregtech.api.GTValues.HV;
import static gregtech.api.GTValues.L;
import static gregtech.api.GTValues.LV;
import static gregtech.api.GTValues.LuV;
import static gregtech.api.GTValues.ULV;
import static gregtech.api.GTValues.VA;
import static gregtech.api.recipes.RecipeMaps.EXTRUDER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.LAMINATOR_RECIPES;
import static gregtech.api.recipes.RecipeMaps.LOOM_RECIPES;
import static gregtech.api.recipes.RecipeMaps.PACKER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.WIREMILL_RECIPES;
import static gregtech.api.unification.material.Materials.PolyphenyleneSulfide;
import static gregtech.api.unification.material.Materials.PolyvinylChloride;
import static gregtech.api.unification.material.Materials.Rubber;
import static gregtech.api.unification.material.Materials.SiliconeRubber;
import static gregtech.api.unification.material.Materials.StyreneButadieneRubber;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_PLATE;
import static gregtech.api.unification.material.info.MaterialFlags.NO_WORKING;
import static gregtech.api.unification.ore.OrePrefix.dust;
import static gregtech.api.unification.ore.OrePrefix.foil;
import static gregtech.api.unification.ore.OrePrefix.gem;
import static gregtech.api.unification.ore.OrePrefix.ingot;
import static gregtech.api.unification.ore.OrePrefix.plate;
import static gregtech.api.unification.ore.OrePrefix.wireGtDouble;
import static gregtech.api.unification.ore.OrePrefix.wireGtHex;
import static gregtech.api.unification.ore.OrePrefix.wireGtOctal;
import static gregtech.api.unification.ore.OrePrefix.wireGtQuadruple;
import static gregtech.api.unification.ore.OrePrefix.wireGtSingle;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDER_WIRE;

/**
 * Guide to the new GregTech CE: Unofficial Cable Processing.
 *
 * Cable Covering Fluids:
 * - Rubber: This can be used for any cable EV-tier or lower. After that it is unavailable.
 *
 * - Silicone Rubber: This can be used for any cable tier, saving the amount of fluid needed. However, at IV,
 * it will require a Foil of the cable material as well, making it undesirable.
 *
 * - Styrene-Butadiene Rubber (SBR): This can be used for any cable tier, and is the most optimal cable-covering
 * fluid available.
 *
 * Extra Materials for Cable Covering:
 * - Polyphenylene Sulfide (PPS): At LuV, this foil is required to cover cables. Lower tiers will not use it.
 *
 * - Material Foil: At IV, an extra foil of the Material is needed to make the cable with SiR.
 */
public class WireRecipeHandler {

    public static void register() {
        // Generate 1x Wire creation recipes (Wiremill, Extruder, Wire Cutters)
        wireGtSingle.addProcessingHandler(PropertyKey.WIRE, WireRecipeHandler::processWireSingle);

        // Generate Cable Covering Recipes
        wireGtSingle.addProcessingHandler(PropertyKey.WIRE, WireRecipeHandler::generateCableCovering);
        wireGtDouble.addProcessingHandler(PropertyKey.WIRE, WireRecipeHandler::generateCableCovering);
        wireGtQuadruple.addProcessingHandler(PropertyKey.WIRE, WireRecipeHandler::generateCableCovering);
        wireGtOctal.addProcessingHandler(PropertyKey.WIRE, WireRecipeHandler::generateCableCovering);
        wireGtHex.addProcessingHandler(PropertyKey.WIRE, WireRecipeHandler::generateCableCovering);
    }

    private static final OrePrefix[] wireSizes = { wireGtDouble, wireGtQuadruple, wireGtOctal, wireGtHex };

    public static void processWireSingle(OrePrefix wirePrefix, Material material, WireProperties property) {
        OrePrefix prefix = material.hasProperty(PropertyKey.INGOT) ? ingot :
                material.hasProperty(PropertyKey.GEM) ? gem : dust;
        int workingTier = material.getWorkingTier();

        EXTRUDER_RECIPES.recipeBuilder()
                .input(prefix, material)
                .notConsumable(SHAPE_EXTRUDER_WIRE)
                .output(wireGtSingle, material, 2)
                .duration(WireRecipeHelper.computeWireDuration(material.getMass(), 2))
                .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                .buildAndRegister();

        WIREMILL_RECIPES.recipeBuilder()
                .input(prefix, material)
                .circuitMeta(1)
                .output(wireGtSingle, material, 2)
                .duration(WireRecipeHelper.computeWireDuration(material.getMass(), 1))
                .EUt(GTUtility.scaleVoltage(getVoltageMultiplier(material), workingTier))
                .buildAndRegister();

        if (material.hasFluid()) {
            LOOM_RECIPES.recipeBuilder()
                    .fluidInputs(material.getFluid(WireRecipeHelper.computeLoomFluidAmount(1, L)))
                    .circuitMeta(1)
                    .output(wireGtSingle, material, 2)
                    .duration(WireRecipeHelper.computeWireDuration(material.getMass(), 1))
                    .EUt(GTUtility.scaleVoltage(getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        }

        for (OrePrefix wireSize : wireSizes) {
            final int multiplier = (int) (wireSize.getMaterialAmount(material) / GTValues.M);
            int wireDuration = WireRecipeHelper.computeWireDuration(material.getMass(), multiplier);
            WIREMILL_RECIPES.recipeBuilder()
                    .input(prefix, material, multiplier)
                    .circuitMeta(multiplier * 2)
                    .output(wireSize, material)
                    .duration(wireDuration)
                    .EUt(GTUtility.scaleVoltage(getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();

            if (material.hasFluid()) {
                LOOM_RECIPES.recipeBuilder()
                        .fluidInputs(material.getFluid(WireRecipeHelper.computeLoomFluidAmount(multiplier, L)))
                        .circuitMeta(multiplier * 2)
                        .output(wireSize, material)
                        .duration(wireDuration)
                        .EUt(GTUtility.scaleVoltage(getVoltageMultiplier(material), workingTier))
                        .buildAndRegister();
            }
        }

        if (!material.hasFlag(NO_WORKING) && material.hasFlag(GENERATE_PLATE) && workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("%s_wire_single", material),
                    OreDictUnifier.get(wireGtSingle, material), "Xx",
                    'X', new UnificationEntry(plate, material));
        }
    }

    public static void generateCableCovering(OrePrefix wirePrefix, Material material, WireProperties property) {
        // Superconductors have no Cables, so exit early
        if (property.isSuperconductor()) return;

        String cablePrefixName = WireRecipeHelper.deriveCablePrefixName(wirePrefix.name());
        OrePrefix cablePrefix = cablePrefixName == null ? null : OrePrefix.getPrefix(cablePrefixName);
        int insulationAmount = WireRecipeHelper.getInsulationAmount(cablePrefixName);
        if (cablePrefix == null || insulationAmount <= 0) return;

        int cableAmount = WireRecipeHelper.computeCableAmount(wirePrefix.getMaterialAmount(material), GTValues.M);
        int voltageTier = GTUtility.getTierByVoltage(property.getVoltage());

        // Generate hand-crafting recipes for ULV and LV cables
        if (WireRecipeHelper.needsManualCableRecipe(voltageTier, LV)) {
            generateManualRecipe(wirePrefix, material, cablePrefix, cableAmount, insulationAmount);
        }

        // Rubber Recipe (ULV-EV cables)
        if (WireRecipeHelper.allowsRubberCovering(voltageTier, EV)) {
            var builder = LAMINATOR_RECIPES.recipeBuilder().EUt(VA[ULV]).duration(100)
                    .input(wirePrefix, material)
                    .output(cablePrefix, material)
                    .fluidInputs(Rubber.getFluid(WireRecipeHelper.computeRubberFluid(insulationAmount, L)));

            if (WireRecipeHelper.needsPvcFoilForRubber(voltageTier, EV)) {
                builder.input(foil, PolyvinylChloride, insulationAmount);
            }
            builder.buildAndRegister();
        }

        // Silicone Rubber Recipe (all cables)
        var builder = LAMINATOR_RECIPES.recipeBuilder().EUt(VA[ULV]).duration(100)
                .input(wirePrefix, material)
                .output(cablePrefix, material);

        // Apply a Polyphenylene Sulfate Foil if LuV or above.
        if (WireRecipeHelper.needsPpsFoil(voltageTier, LuV)) {
            builder.input(foil, PolyphenyleneSulfide, insulationAmount);
        }

        // Apply a PVC Foil if EV or above.
        if (WireRecipeHelper.needsPvcFoilForSynthetic(voltageTier, EV)) {
            builder.input(foil, PolyvinylChloride, insulationAmount);
        }

        builder.fluidInputs(SiliconeRubber.getFluid(WireRecipeHelper.computeSiliconeFluid(insulationAmount, L)))
                .buildAndRegister();

        // Styrene Butadiene Rubber Recipe (all cables)
        builder = LAMINATOR_RECIPES.recipeBuilder().EUt(VA[ULV]).duration(100)
                .input(wirePrefix, material)
                .output(cablePrefix, material);

        // Apply a Polyphenylene Sulfate Foil if LuV or above.
        if (WireRecipeHelper.needsPpsFoil(voltageTier, LuV)) {
            builder.input(foil, PolyphenyleneSulfide, insulationAmount);
        }

        // Apply a PVC Foil if EV or above.
        if (WireRecipeHelper.needsPvcFoilForSynthetic(voltageTier, EV)) {
            builder.input(foil, PolyvinylChloride, insulationAmount);
        }

        builder.fluidInputs(StyreneButadieneRubber.getFluid(WireRecipeHelper.computeSbrFluid(insulationAmount, L)))
                .buildAndRegister();
    }

    private static void generateManualRecipe(OrePrefix wirePrefix, Material material, OrePrefix cablePrefix,
                                             int cableAmount, int insulationAmount) {
        Object[] ingredients = new Object[insulationAmount + 1];
        ingredients[0] = new UnificationEntry(wirePrefix, material);
        for (int i = 1; i <= insulationAmount; i++) {
            ingredients[i] = OreDictUnifier.get(plate, Rubber);
        }
        ModHandler.addShapelessRecipe(String.format("%s_cable_%d", material, cableAmount),
                OreDictUnifier.get(cablePrefix, material),
                ingredients);

        PACKER_RECIPES.recipeBuilder()
                .input(wirePrefix, material)
                .input(plate, Rubber, insulationAmount)
                .output(cablePrefix, material)
                .duration(100).EUt(VA[ULV])
                .buildAndRegister();
    }

    private static long getVoltageMultiplier(Material material) {
        return WireRecipeHelper.getVoltageMultiplier(material.getBlastTemperature(), VA[ULV], VA[LV]);
    }
}
