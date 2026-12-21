package gregtech.loaders.recipe.handlers;

import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.builders.BlastRecipeBuilder;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.DustProperty;
import gregtech.api.unification.material.properties.IngotProperty;
import gregtech.api.unification.material.properties.MixProperty;
import gregtech.api.unification.material.properties.OreProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTUtility;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.items.MetaItems;
import gregtech.loaders.recipe.CraftingComponent;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static gregtech.api.GTValues.HV;
import static gregtech.api.GTValues.L;
import static gregtech.api.GTValues.LV;
import static gregtech.api.GTValues.M;
import static gregtech.api.GTValues.MV;
import static gregtech.api.GTValues.ULV;
import static gregtech.api.GTValues.VA;
import static gregtech.api.recipes.RecipeMaps.ALLOY_SMELTER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.COMPRESSOR_RECIPES;
import static gregtech.api.recipes.RecipeMaps.FORGE_HAMMER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.LARGE_MIXER_RECIPES;
import static gregtech.api.unification.material.info.MaterialFlags.CRYSTALLIZABLE;
import static gregtech.api.unification.material.info.MaterialFlags.EXCLUDE_BLOCK_CRAFTING_BY_HAND_RECIPES;
import static gregtech.api.unification.material.info.MaterialFlags.EXCLUDE_BLOCK_CRAFTING_RECIPES;
import static gregtech.api.unification.material.info.MaterialFlags.EXCLUDE_PLATE_COMPRESSOR_RECIPE;
import static gregtech.api.unification.material.info.MaterialFlags.EXPLOSIVE;
import static gregtech.api.unification.material.info.MaterialFlags.FLAMMABLE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_FRAME;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_PLATE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_ROD;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_SHEET;
import static gregtech.api.unification.material.info.MaterialFlags.IS_MAGNETIC;
import static gregtech.api.unification.material.info.MaterialFlags.MORTAR_GRINDABLE;
import static gregtech.api.unification.material.info.MaterialFlags.NO_SMASHING;
import static gregtech.api.unification.material.info.MaterialFlags.NO_SMELTING;
import static gregtech.api.unification.material.info.MaterialFlags.NO_WORKING;
import static gregtech.api.unification.ore.OrePrefix.block;
import static gregtech.api.unification.ore.OrePrefix.dust;
import static gregtech.api.unification.ore.OrePrefix.gem;
import static gregtech.api.unification.ore.OrePrefix.ingot;
import static gregtech.api.unification.ore.OrePrefix.ingotHot;
import static gregtech.api.unification.ore.OrePrefix.nugget;
import static gregtech.api.unification.ore.OrePrefix.plate;

public class MaterialRecipeHandler {

    private static final List<OrePrefix> GEM_ORDER = ConfigHolder.recipes.generateLowQualityGems ?
            Arrays.asList(
                    OrePrefix.gemChipped,
                    OrePrefix.gemFlawed,
                    OrePrefix.gem,
                    OrePrefix.gemFlawless,
                    OrePrefix.gemExquisite,
                    OrePrefix.gemLegendary) :
            Arrays.asList(
                    OrePrefix.gem,
                    OrePrefix.gemFlawless,
                    OrePrefix.gemExquisite,
                    OrePrefix.gemLegendary);

    public static void register() {
        OrePrefix.ingot.addProcessingHandler(PropertyKey.INGOT, MaterialRecipeHandler::processIngot);
        OrePrefix.ingotDouble.addProcessingHandler(PropertyKey.INGOT, MaterialRecipeHandler::processDoubleIngot);
        OrePrefix.ingotTriple.addProcessingHandler(PropertyKey.INGOT,
                (p, m, prop) -> processMultiIngot(p, m, 3));
        OrePrefix.ingotQuadruple.addProcessingHandler(PropertyKey.INGOT,
                (p, m, prop) -> processMultiIngot(p, m, 4));
        OrePrefix.ingotQuintuple.addProcessingHandler(PropertyKey.INGOT,
                (p, m, prop) -> processMultiIngot(p, m, 5));

        OrePrefix.nugget.addProcessingHandler(PropertyKey.DUST, MaterialRecipeHandler::processNugget);

        OrePrefix.block.addProcessingHandler(PropertyKey.DUST, MaterialRecipeHandler::processBlock);
        OrePrefix.frameGt.addProcessingHandler(PropertyKey.DUST, MaterialRecipeHandler::processFrame);
        OrePrefix.sheet.addProcessingHandler(PropertyKey.DUST, MaterialRecipeHandler::processSheet);

        OrePrefix.dust.addProcessingHandler(PropertyKey.DUST, MaterialRecipeHandler::processDust);
        OrePrefix.dustSmall.addProcessingHandler(PropertyKey.DUST, MaterialRecipeHandler::processSmallDust);
        OrePrefix.dustTiny.addProcessingHandler(PropertyKey.DUST, MaterialRecipeHandler::processTinyDust);

        for (int i = 0; i < GEM_ORDER.size(); i++) {
            OrePrefix gemPrefix = GEM_ORDER.get(i);
            OrePrefix prevGemPrefix = i == 0 ? null : GEM_ORDER.get(i - 1);
            gemPrefix.addProcessingHandler(PropertyKey.GEM,
                    (p, material, property) -> processGemConversion(p, prevGemPrefix, material));
        }
    }

    public static void processDust(OrePrefix dustPrefix, Material mat, DustProperty property) {
        ItemStack dustStack = OreDictUnifier.get(dustPrefix, mat);
        OreProperty oreProperty = mat.hasProperty(PropertyKey.ORE) ? mat.getProperty(PropertyKey.ORE) : null;
        int workingTier = mat.getWorkingTier();
        if (mat.hasProperty(PropertyKey.MIX)) {
            MixProperty mixproperty = mat.getProperty(PropertyKey.MIX);
            processMixerRecipes(mat, mixproperty);
        }
        if (mat.hasProperty(PropertyKey.GEM)) {
            ItemStack gemStack = OreDictUnifier.get(OrePrefix.gem, mat);

            if (mat.hasFlag(CRYSTALLIZABLE)) {
                RecipeMaps.AUTOCLAVE_RECIPES.recipeBuilder()
                        .inputs(dustStack)
                        .fluidInputs(Materials.Water.getFluid(250))
                        .chancedOutput(gemStack, 7000, 1000)
                        .duration(1200).EUt(GTUtility.scaleVoltage(24, workingTier))
                        .buildAndRegister();

                RecipeMaps.AUTOCLAVE_RECIPES.recipeBuilder()
                        .inputs(dustStack)
                        .fluidInputs(Materials.DistilledWater.getFluid(50))
                        .outputs(gemStack)
                        .duration(600).EUt(GTUtility.scaleVoltage(24, workingTier))
                        .buildAndRegister();
            }

            if (!mat.hasFlag(EXPLOSIVE) && !mat.hasFlag(FLAMMABLE)) {
                RecipeMaps.IMPLOSION_RECIPES.recipeBuilder()
                        .inputs(GTUtility.copy(4, dustStack))
                        .outputs(GTUtility.copy(3, gemStack))
                        .chancedOutput(dust, Materials.DarkAsh, 2500, 0)
                        .explosives(new ItemStack(MetaBlocks.POWDERBARREL, 8))
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();

                RecipeMaps.IMPLOSION_RECIPES.recipeBuilder()
                        .inputs(GTUtility.copy(4, dustStack))
                        .outputs(GTUtility.copy(3, gemStack))
                        .chancedOutput(dust, Materials.DarkAsh, 2500, 0)
                        .explosives(4)
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();

                RecipeMaps.IMPLOSION_RECIPES.recipeBuilder()
                        .inputs(GTUtility.copy(4, dustStack))
                        .outputs(GTUtility.copy(3, gemStack))
                        .chancedOutput(dust, Materials.DarkAsh, 2500, 0)
                        .explosives(MetaItems.DYNAMITE.getStackForm(2))
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();

                RecipeMaps.IMPLOSION_RECIPES.recipeBuilder()
                        .inputs(GTUtility.copy(4, dustStack))
                        .outputs(GTUtility.copy(3, gemStack))
                        .chancedOutput(dust, Materials.DarkAsh, 2500, 0)
                        .explosives(new ItemStack(MetaBlocks.ITNT))
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();

                RecipeMaps.ELECTRIC_IMPLOSION_RECIPES.recipeBuilder()
                        .inputs(GTUtility.copy(4, dustStack))
                        .outputs(GTUtility.copy(3, gemStack))
                        .chancedOutput(dust, Materials.DarkAsh, 2500, 0)
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();
            }

            if (oreProperty != null) {
                Material smeltingResult = oreProperty.getDirectSmeltResult();
                if (smeltingResult != null) {
                    ModHandler.addSmeltingRecipe(OreDictUnifier.get(dustPrefix, mat),
                            OreDictUnifier.get(OrePrefix.ingot, smeltingResult));
                }
            }

        } else if (mat.hasProperty(PropertyKey.INGOT)) {
            if (!mat.hasAnyOfFlags(FLAMMABLE, NO_SMELTING)) {

                boolean hasHotIngot = OrePrefix.ingotHot.doGenerateItem(mat);
                ItemStack ingotStack = OreDictUnifier.get(hasHotIngot ? OrePrefix.ingotHot : OrePrefix.ingot, mat);
                if (ingotStack.isEmpty() && oreProperty != null) {
                    Material smeltingResult = oreProperty.getDirectSmeltResult();
                    if (smeltingResult != null) {
                        ingotStack = OreDictUnifier.get(OrePrefix.ingot, smeltingResult);
                    }
                }
                int blastTemp = mat.getBlastTemperature();

                if (blastTemp <= 0) {
                    // smelting magnetic dusts is handled elsewhere
                    if (!mat.hasFlag(IS_MAGNETIC)) {
                        // do not register inputs by ore dict here. Let other mods register their own dust -> ingots
                        ModHandler.addSmeltingRecipe(OreDictUnifier.get(dustPrefix, mat), ingotStack);
                    }
                } else {
                    IngotProperty ingotProperty = mat.getProperty(PropertyKey.INGOT);
                    BlastProperty blastProperty = mat.getProperty(PropertyKey.BLAST);

                    processEBFRecipe(mat, blastProperty, ingotStack);

                    if (ingotProperty.getMagneticMaterial() != null) {
                        processEBFRecipe(ingotProperty.getMagneticMaterial(), blastProperty, ingotStack);
                    }
                }
            }
        } else {
            if (mat.hasFlag(GENERATE_PLATE) && !mat.hasFlag(EXCLUDE_PLATE_COMPRESSOR_RECIPE)) {
                RecipeMaps.COMPRESSOR_RECIPES.recipeBuilder()
                        .inputs(dustStack)
                        .outputs(OreDictUnifier.get(OrePrefix.plate, mat))
                        .buildAndRegister();
            } else if (!OreDictUnifier.get(block, mat).isEmpty()) {
                COMPRESSOR_RECIPES.recipeBuilder()
                        .input(dust, mat, (int) (block.getMaterialAmount(mat) / M))
                        .output(block, mat)
                        .duration(300).EUt(2).buildAndRegister();
            }

            // Some Ores with Direct Smelting Results have neither ingot nor gem properties
            if (oreProperty != null) {
                Material smeltingResult = oreProperty.getDirectSmeltResult();
                if (smeltingResult != null) {
                    ItemStack ingotStack = OreDictUnifier.get(OrePrefix.ingot, smeltingResult);
                    if (!ingotStack.isEmpty()) {
                        ModHandler.addSmeltingRecipe(OreDictUnifier.get(dustPrefix, mat), ingotStack);
                    }
                }
            }
        }
    }

    private static void processMixerRecipes(Material material, MixProperty property) {
        List<MaterialStack> components = material.getMaterialComponents();
        long[] amounts = new long[components.size()];
        for (int i = 0; i < components.size(); i++) {
            amounts[i] = components.get(i).amount;
        }
        int amount = MaterialRecipeHelper.computeMixerTotalAmount(amounts);
        if (amount <= 0) {
            return;
        }
        int EUt = MaterialRecipeHelper.computeMixerEUt(property.getEUtOverride(), VA[MV]);
        int circuit = MaterialRecipeHelper.computeMixerCircuit(property.getCircuit(), amount);
        int duration = MaterialRecipeHelper.computeMixerDuration(property.getDurationOverride(), amount);

        RecipeBuilder<?> builder = MaterialRecipeHelper.useLargeMixer(components.size()) ?
                LARGE_MIXER_RECIPES.recipeBuilder() : RecipeMaps.MIXER_RECIPES.recipeBuilder();

        for (MaterialStack component : components) {
            builder.input(dust, component.material, (int) component.amount);
        }

        builder.circuitMeta(circuit)
                .output(dust, material, amount)
                .EUt(EUt)
                .duration(duration)
                .buildAndRegister();
    }

    private static void processEBFRecipe(Material material, BlastProperty property, ItemStack output) {
        int blastTemp = property.getBlastTemperature();
        BlastProperty.GasTier gasTier = property.getGasTier();
        int duration = MaterialRecipeHelper.computeEbfDuration(
                property.getDurationOverride(), material.getMass(), blastTemp);
        int EUt = MaterialRecipeHelper.computeMixerEUt(property.getEUtOverride(), VA[MV]);

        BlastRecipeBuilder blastBuilder = RecipeMaps.BLAST_RECIPES.recipeBuilder()
                .input(dust, material)
                .outputs(output)
                .blastFurnaceTemp(blastTemp)
                .EUt(EUt);

        if (gasTier != null) {
            blastBuilder.copy()
                    .circuitMeta(1)
                    .duration(duration)
                    .buildAndRegister();

            for (BlastProperty.GasTier tier : BlastProperty.GasTier.values()) {
                if (tier.ordinal() >= gasTier.ordinal()) {
                    List<FluidStack> gases = CraftingComponent.EBF_GASES.get(tier);
                    if (gases != null) {
                        for (FluidStack gas : gases) {
                            int tierDiff = tier.ordinal() - gasTier.ordinal();
                            int newDuration = MaterialRecipeHelper.computeEbfGasDuration(duration, tierDiff);

                            blastBuilder.copy()
                                    .circuitMeta(2)
                                    .fluidInputs(gas.copy())
                                    .duration(newDuration)
                                    .buildAndRegister();
                        }
                    }
                }
            }
        } else {
            blastBuilder.duration(duration);
            if (material == Materials.Silicon) {
                blastBuilder.circuitMeta(1);
            }
            blastBuilder.buildAndRegister();
        }

        // Add Vacuum Freezer recipe if required.
        if (ingotHot.doGenerateItem(material)) {
            int vacuumEUt = MaterialRecipeHelper.computeVacuumEUt(property.getVacuumEUtOverride(), VA[MV]);
            int vacuumDuration = MaterialRecipeHelper.computeVacuumDuration(
                    property.getVacuumDurationOverride(), material.getMass());

            if (!MaterialRecipeHelper.requiresLiquidHelium(blastTemp)) {
                RecipeMaps.VACUUM_RECIPES.recipeBuilder()
                        .input(ingotHot, material)
                        .output(ingot, material)
                        .duration(vacuumDuration)
                        .EUt(vacuumEUt)
                        .buildAndRegister();
            } else {
                RecipeMaps.VACUUM_RECIPES.recipeBuilder()
                        .input(ingotHot, material)
                        .fluidInputs(Materials.Helium.getFluid(FluidStorageKeys.LIQUID, 500))
                        .output(ingot, material)
                        .fluidOutputs(Materials.Helium.getFluid(250))
                        .duration(vacuumDuration)
                        .EUt(vacuumEUt)
                        .buildAndRegister();
            }
        }
    }

    public static void processSmallDust(OrePrefix orePrefix, Material material, DustProperty property) {
        ItemStack smallDustStack = OreDictUnifier.get(orePrefix, material);
        ItemStack dustStack = OreDictUnifier.get(OrePrefix.dust, material);

        ModHandler.addShapedRecipe(String.format("small_dust_disassembling_%s", material),
                GTUtility.copy(4, smallDustStack), " X", "  ", 'X', new UnificationEntry(OrePrefix.dust, material));
        ModHandler.addShapedRecipe(String.format("small_dust_assembling_%s", material),
                dustStack, "XX", "XX", 'X', new UnificationEntry(orePrefix, material));

        RecipeMaps.PACKER_RECIPES.recipeBuilder().input(orePrefix, material, 4)
                .circuitMeta(1)
                .outputs(dustStack)
                .buildAndRegister();

        RecipeMaps.UNPACKER_RECIPES.recipeBuilder().input(OrePrefix.dust, material)
                .circuitMeta(4)
                .outputs(GTUtility.copy(4, smallDustStack))
                .buildAndRegister();
    }

    public static void processTinyDust(OrePrefix orePrefix, Material material, DustProperty property) {
        ItemStack tinyDustStack = OreDictUnifier.get(orePrefix, material);
        ItemStack dustStack = OreDictUnifier.get(OrePrefix.dust, material);

        ModHandler.addShapedRecipe(String.format("tiny_dust_disassembling_%s", material),
                GTUtility.copy(9, tinyDustStack), "X ", "  ", 'X', new UnificationEntry(OrePrefix.dust, material));
        ModHandler.addShapedRecipe(String.format("tiny_dust_assembling_%s", material),
                dustStack, "XXX", "XXX", "XXX", 'X', new UnificationEntry(orePrefix, material));

        RecipeMaps.PACKER_RECIPES.recipeBuilder().input(orePrefix, material, 9)
                .circuitMeta(1)
                .outputs(dustStack)
                .buildAndRegister();

        RecipeMaps.UNPACKER_RECIPES.recipeBuilder().input(OrePrefix.dust, material)
                .circuitMeta(9)
                .outputs(GTUtility.copy(9, tinyDustStack))
                .buildAndRegister();
    }

    public static void processIngot(OrePrefix ingotPrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();

        if (material.hasFlag(MORTAR_GRINDABLE) && workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("mortar_grind_%s", material),
                    OreDictUnifier.get(OrePrefix.dust, material), "X", "m", 'X',
                    new UnificationEntry(ingotPrefix, material));
        }

        if (material.hasFlag(GENERATE_ROD)) {
            if (workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("stick_%s", material),
                        OreDictUnifier.get(OrePrefix.stick, material, 1),
                        "f ", " X",
                        'X', new UnificationEntry(ingotPrefix, material));
            }

            if (!material.hasFlag(NO_WORKING)) {
                RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                        .input(ingotPrefix, material)
                        .notConsumable(MetaItems.SHAPE_EXTRUDER_ROD)
                        .outputs(OreDictUnifier.get(OrePrefix.stick, material, 2))
                        .duration(MaterialRecipeHelper.computeMassDuration(material.getMass(), 2))
                        .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                        .buildAndRegister();
            }
        }

        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(MetaItems.SHAPE_MOLD_INGOT)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(L))
                    .outputs(OreDictUnifier.get(ingotPrefix, material))
                    .duration(20)
                    .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                    .buildAndRegister();
        }

        if (material.hasFlag(NO_SMASHING)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.dust, material)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_INGOT)
                    .outputs(OreDictUnifier.get(OrePrefix.ingot, material))
                    .duration(10)
                    .EUt(GTUtility.scaleVoltage(4 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        }

        int singleMassDuration = MaterialRecipeHelper.computeMassDuration(material.getMass(), 1);
        ALLOY_SMELTER_RECIPES.recipeBuilder()
                .input(ingot, material)
                .notConsumable(MetaItems.SHAPE_MOLD_NUGGET.getStackForm())
                .output(nugget, material, 9)
                .duration(singleMassDuration)
                .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                .buildAndRegister();

        if (!OreDictUnifier.get(block, material).isEmpty()) {
            ALLOY_SMELTER_RECIPES.recipeBuilder()
                    .input(block, material)
                    .notConsumable(MetaItems.SHAPE_MOLD_INGOT.getStackForm())
                    .output(ingot, material, 9)
                    .duration(MaterialRecipeHelper.computeMassDuration(material.getMass(), 9))
                    .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                    .buildAndRegister();

            COMPRESSOR_RECIPES.recipeBuilder()
                    .input(ingot, material,
                            MaterialRecipeHelper.computeBlockItemCount(block.getMaterialAmount(material), M))
                    .output(block, material)
                    .duration(300)
                    .EUt(GTUtility.scaleVoltage(2, workingTier))
                    .buildAndRegister();
        }

        if (material.hasFlag(GENERATE_PLATE) && !material.hasFlag(NO_WORKING)) {

            if (!material.hasFlag(NO_SMASHING)) {
                ItemStack plateStack = OreDictUnifier.get(OrePrefix.plate, material);
                if (!plateStack.isEmpty()) {
                    RecipeMaps.BENDER_RECIPES.recipeBuilder()
                            .circuitMeta(1)
                            .input(ingotPrefix, material)
                            .outputs(plateStack)
                            .duration(singleMassDuration)
                            .EUt(GTUtility.scaleVoltage(24, workingTier))
                            .buildAndRegister();

                    RecipeMaps.FORGE_HAMMER_RECIPES.recipeBuilder()
                            .input(ingotPrefix, material, 3)
                            .outputs(GTUtility.copy(2, plateStack))
                            .duration(singleMassDuration)
                            .EUt(GTUtility.scaleVoltage(16, workingTier))
                            .buildAndRegister();

                    if (workingTier <= HV) {
                        ModHandler.addShapedRecipe(String.format("plate_%s", material),
                                plateStack, "h", "I", "I", 'I', new UnificationEntry(ingotPrefix, material));
                    }
                }
            }

            long voltageMultiplier = getVoltageMultiplier(material);
            if (!OreDictUnifier.get(plate, material).isEmpty()) {
                RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                        .input(ingotPrefix, material)
                        .notConsumable(MetaItems.SHAPE_EXTRUDER_PLATE)
                        .outputs(OreDictUnifier.get(OrePrefix.plate, material))
                        .duration(singleMassDuration)
                        .EUt(GTUtility.scaleVoltage(8 * voltageMultiplier, workingTier))
                        .buildAndRegister();

                if (material.hasFlag(NO_SMASHING)) {
                    RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                            .input(dust, material)
                            .notConsumable(MetaItems.SHAPE_EXTRUDER_PLATE)
                            .outputs(OreDictUnifier.get(OrePrefix.plate, material))
                            .duration(singleMassDuration)
                            .EUt(GTUtility.scaleVoltage(8 * voltageMultiplier, workingTier))
                            .buildAndRegister();
                }
            }
        }
    }

    private static void processDoubleIngot(OrePrefix ingotPrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();

        if (workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("ingot_double_%s", material),
                    OreDictUnifier.get(ingotPrefix, material),
                    "h", "I", "I", 'I', new UnificationEntry(ingot, material));
        }

        processMultiIngot(ingotPrefix, material, 2);
    }

    private static void processMultiIngot(OrePrefix ingotPrefix, Material material, int multiplier) {
        int workingTier = material.getWorkingTier();
        int duration = MaterialRecipeHelper.computeMassDuration(material.getMass(), multiplier);

        RecipeMaps.BENDER_RECIPES.recipeBuilder()
                .input(ingot, material, multiplier)
                .circuitMeta(multiplier)
                .output(ingotPrefix, material)
                .duration(duration)
                .EUt(GTUtility.scaleVoltage(48, workingTier))
                .buildAndRegister();

        RecipeMaps.UNPACKER_RECIPES.recipeBuilder()
                .input(ingotPrefix, material)
                .output(ingot, material, multiplier)
                .duration(duration)
                .EUt(GTUtility.scaleVoltage(36, workingTier))
                .buildAndRegister();
    }

    public static void processGemConversion(OrePrefix gemPrefix, @Nullable OrePrefix prevPrefix, Material material) {
        long materialAmount = gemPrefix.getMaterialAmount(material);
        ItemStack crushedStack = OreDictUnifier.getDust(material, materialAmount);
        int workingTier = material.getWorkingTier();

        if (material.hasFlag(MORTAR_GRINDABLE) && workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("gem_to_dust_%s_%s", material, gemPrefix), crushedStack,
                    "X", "m", 'X', new UnificationEntry(gemPrefix, material));
        }

        ItemStack prevStack = prevPrefix == null ? ItemStack.EMPTY : OreDictUnifier.get(prevPrefix, material, 2);
        if (!prevStack.isEmpty()) {
            ModHandler.addShapelessRecipe(String.format("gem_to_gem_%s_%s", prevPrefix, material), prevStack,
                    "h", new UnificationEntry(gemPrefix, material));

            RecipeMaps.CUTTER_RECIPES.recipeBuilder()
                    .input(gemPrefix, material)
                    .outputs(prevStack)
                    .duration(20)
                    .EUt(16)
                    .buildAndRegister();

            //雕刻宝石
            RecipeMaps.LASER_ENGRAVER_RECIPES.recipeBuilder()
                    .inputs(prevStack)
                    .notConsumable(OrePrefix.craftingLens, MarkerMaterials.Color.White)
                    .output(gemPrefix, material)
                    .duration(200)
                    .EUt(GTUtility.scaleVoltage(480, workingTier))
                    .buildAndRegister();
        }
    }

    public static void processNugget(OrePrefix orePrefix, Material material, DustProperty property) {
        ItemStack nuggetStack = OreDictUnifier.get(orePrefix, material);
        int workingTier = material.getWorkingTier();

        if (material.hasProperty(PropertyKey.INGOT)) {
            ItemStack ingotStack = OreDictUnifier.get(OrePrefix.ingot, material);

            if (!ConfigHolder.recipes.disableManualCompression && workingTier <= HV) {
                ModHandler.addShapelessRecipe(String.format("nugget_disassembling_%s", material),
                        GTUtility.copy(9, nuggetStack), new UnificationEntry(OrePrefix.ingot, material));
                ModHandler.addShapedRecipe(String.format("nugget_assembling_%s", material),
                        ingotStack, "XXX", "XXX", "XXX", 'X', new UnificationEntry(orePrefix, material));
            }

            COMPRESSOR_RECIPES.recipeBuilder()
                    .input(nugget, material, 9)
                    .output(ingot, material)
                    .duration(300)
                    .EUt(GTUtility.scaleVoltage(2, workingTier))
                    .buildAndRegister();

            int singleMassDuration = MaterialRecipeHelper.computeMassDuration(material.getMass(), 1);
            ALLOY_SMELTER_RECIPES.recipeBuilder()
                    .input(nugget, material, 9)
                    .notConsumable(MetaItems.SHAPE_MOLD_INGOT.getStackForm())
                    .output(ingot, material)
                    .duration(singleMassDuration)
                    .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                    .buildAndRegister();

            if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
                RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                        .notConsumable(MetaItems.SHAPE_MOLD_NUGGET)
                        .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(L))
                        .outputs(OreDictUnifier.get(orePrefix, material, 9))
                        .duration(singleMassDuration)
                        .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                        .buildAndRegister();
            }
        } else if (material.hasProperty(PropertyKey.GEM)) {
            if (!ConfigHolder.recipes.disableManualCompression && workingTier <= HV) {
                ItemStack gemStack = OreDictUnifier.get(OrePrefix.gem, material);
                ModHandler.addShapelessRecipe(String.format("nugget_disassembling_%s", material),
                        GTUtility.copy(9, nuggetStack), new UnificationEntry(OrePrefix.gem, material));
                ModHandler.addShapedRecipe(String.format("nugget_assembling_%s", material),
                        gemStack, "XXX", "XXX", "XXX", 'X', new UnificationEntry(orePrefix, material));
            }
        }
    }

    public static void processSheet(OrePrefix sheetPrefix, Material material, DustProperty property) {
        if (material.hasFlag(GENERATE_SHEET)) {
            int workingTier = material.getWorkingTier();
            boolean isWoodenFrame = ModHandler.isMaterialWood(material);
            ModHandler.addShapedRecipe(String.format("sheet_%s", material),
                    OreDictUnifier.get(sheetPrefix, material, 2),
                    "PSP", isWoodenFrame ? "SsS" : "SwS", "PSP",
                    'S', new UnificationEntry(OrePrefix.stick, material),
                    'P', new UnificationEntry(OrePrefix.plate, material));

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder()
                    .input(OrePrefix.plate, material, 2)
                    .input(OrePrefix.stick, material, 2)
                    .circuitMeta(4)
                    .outputs(OreDictUnifier.get(sheetPrefix, material, 1))
                    .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier)).duration(64)
                    .buildAndRegister();
        }
    }

    public static void processFrame(OrePrefix framePrefix, Material material, DustProperty property) {
        if (material.hasFlag(GENERATE_FRAME)) {
            int workingTier = material.getWorkingTier();
            boolean isWoodenFrame = ModHandler.isMaterialWood(material);
            ModHandler.addShapedRecipe(String.format("frame_%s", material),
                    OreDictUnifier.get(framePrefix, material, 2),
                    "SSS", isWoodenFrame ? "SsS" : "SwS", "SSS",
                    'S', new UnificationEntry(OrePrefix.stick, material));

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder()
                    .input(OrePrefix.stick, material, 4)
                    .circuitMeta(4)
                    .outputs(OreDictUnifier.get(framePrefix, material, 1))
                    .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier)).duration(64)
                    .buildAndRegister();
        }
    }

    public static void processBlock(OrePrefix blockPrefix, Material material, DustProperty property) {
        ItemStack blockStack = OreDictUnifier.get(blockPrefix, material);
        long materialAmount = blockPrefix.getMaterialAmount(material);
        int blockItemCount = MaterialRecipeHelper.computeBlockItemCount(materialAmount, M);
        int workingTier = material.getWorkingTier();

        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(MetaItems.SHAPE_MOLD_BLOCK)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(
                            MaterialRecipeHelper.computeBlockFluidAmount(materialAmount, L, M)))
                    .outputs(blockStack)
                    .duration(MaterialRecipeHelper.computeMassDuration(material.getMass(), 1))
                    .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                    .buildAndRegister();
        }

        if (material.hasFlag(GENERATE_PLATE)) {
            ItemStack plateStack = OreDictUnifier.get(OrePrefix.plate, material);
            if (!plateStack.isEmpty()) {
                RecipeMaps.CUTTER_RECIPES.recipeBuilder()
                        .input(blockPrefix, material)
                        .outputs(GTUtility.copy(blockItemCount, plateStack))
                        .duration(MaterialRecipeHelper.computeMassDuration(material.getMass(), 8))
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();
            }
        }

        UnificationEntry blockEntry;
        if (material.hasProperty(PropertyKey.GEM)) {
            blockEntry = new UnificationEntry(OrePrefix.gem, material);
        } else if (material.hasProperty(PropertyKey.INGOT)) {
            blockEntry = new UnificationEntry(OrePrefix.ingot, material);
        } else {
            blockEntry = new UnificationEntry(OrePrefix.dust, material);
        }

        ArrayList<Object> result = new ArrayList<>();
        for (int index = 0; index < blockItemCount; index++) {
            result.add(blockEntry);
        }

        // do not allow hand crafting or uncrafting, extruding or alloy smelting of blacklisted blocks
        if (!material.hasFlag(EXCLUDE_BLOCK_CRAFTING_RECIPES)) {

            // do not allow hand crafting or uncrafting of blacklisted blocks
            if (MaterialRecipeHelper.allowHandCrafting(workingTier, HV,
                    ConfigHolder.recipes.disableManualCompression,
                    material.hasFlag(EXCLUDE_BLOCK_CRAFTING_BY_HAND_RECIPES))) {
                ModHandler.addShapelessRecipe(String.format("block_compress_%s", material), blockStack,
                        result.toArray());

                ModHandler.addShapelessRecipe(String.format("block_decompress_%s", material),
                        GTUtility.copy(blockItemCount, OreDictUnifier.get(blockEntry)),
                        new UnificationEntry(blockPrefix, material));
            }

            if (material.hasProperty(PropertyKey.INGOT)) {
                long voltageMultiplier = getVoltageMultiplier(material);
                RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                        .input(OrePrefix.ingot, material, blockItemCount)
                        .notConsumable(MetaItems.SHAPE_EXTRUDER_BLOCK)
                        .outputs(blockStack)
                        .duration(10)
                        .EUt(GTUtility.scaleVoltage(8 * voltageMultiplier, workingTier))
                        .buildAndRegister();

                RecipeMaps.ALLOY_SMELTER_RECIPES.recipeBuilder()
                        .input(OrePrefix.ingot, material, blockItemCount)
                        .notConsumable(MetaItems.SHAPE_MOLD_BLOCK)
                        .outputs(blockStack)
                        .duration(5)
                        .EUt(GTUtility.scaleVoltage(4 * voltageMultiplier, workingTier))
                        .buildAndRegister();
            } else if (material.hasProperty(PropertyKey.GEM)) {
                COMPRESSOR_RECIPES.recipeBuilder()
                        .input(gem, material, blockItemCount)
                        .output(block, material)
                        .duration(300)
                        .EUt(GTUtility.scaleVoltage(2, workingTier))
                        .buildAndRegister();

                FORGE_HAMMER_RECIPES.recipeBuilder()
                        .input(block, material)
                        .output(gem, material, blockItemCount)
                        .duration(100)
                        .EUt(GTUtility.scaleVoltage(24, workingTier))
                        .buildAndRegister();
            }
        }
    }

    private static long getVoltageMultiplier(Material material) {
        return MaterialRecipeHelper.getVoltageMultiplier(material.getBlastTemperature(), VA[ULV], VA[LV]);
    }
}
