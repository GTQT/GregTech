package gregtech.loaders.recipe.handlers;

import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.FluidPipeProperties;
import gregtech.api.unification.material.properties.IMaterialProperty;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTUtility;
import gregtech.common.items.MetaItems;

import net.minecraft.item.ItemStack;

import com.google.common.base.CaseFormat;

import static gregtech.api.GTValues.HV;
import static gregtech.api.GTValues.L;
import static gregtech.api.GTValues.LV;
import static gregtech.api.GTValues.ULV;
import static gregtech.api.GTValues.VA;
import static gregtech.api.recipes.RecipeMaps.ASSEMBLER_RECIPES;
import static gregtech.api.unification.material.Materials.Glue;
import static gregtech.api.unification.material.info.MaterialFlags.NO_SMASHING;
import static gregtech.api.unification.ore.OrePrefix.plate;
import static gregtech.api.unification.ore.OrePrefix.plateDouble;
import static gregtech.api.util.Mods.Names.GTQT_CORE;
import static net.minecraftforge.fml.common.Loader.isModLoaded;

public class PipeRecipeHandler {

    public static void register() {
        OrePrefix.pipeTinyFluid.addProcessingHandler(PropertyKey.FLUID_PIPE, PipeRecipeHandler::processPipeTiny);
        OrePrefix.pipeSmallFluid.addProcessingHandler(PropertyKey.FLUID_PIPE, PipeRecipeHandler::processPipeSmall);
        OrePrefix.pipeNormalFluid.addProcessingHandler(PropertyKey.FLUID_PIPE, PipeRecipeHandler::processPipeNormal);
        OrePrefix.pipeLargeFluid.addProcessingHandler(PropertyKey.FLUID_PIPE, PipeRecipeHandler::processPipeLarge);
        OrePrefix.pipeHugeFluid.addProcessingHandler(PropertyKey.FLUID_PIPE, PipeRecipeHandler::processPipeHuge);

        OrePrefix.pipeQuadrupleFluid.addProcessingHandler(PropertyKey.FLUID_PIPE, PipeRecipeHandler::processPipeQuadruple);
        OrePrefix.pipeNonupleFluid.addProcessingHandler(PropertyKey.FLUID_PIPE, PipeRecipeHandler::processPipeNonuple);

        OrePrefix.pipeTinyItem.addProcessingHandler(PropertyKey.ITEM_PIPE, PipeRecipeHandler::processPipeTiny);
        OrePrefix.pipeSmallItem.addProcessingHandler(PropertyKey.ITEM_PIPE, PipeRecipeHandler::processPipeSmall);
        OrePrefix.pipeNormalItem.addProcessingHandler(PropertyKey.ITEM_PIPE, PipeRecipeHandler::processPipeNormal);
        OrePrefix.pipeLargeItem.addProcessingHandler(PropertyKey.ITEM_PIPE, PipeRecipeHandler::processPipeLarge);
        OrePrefix.pipeHugeItem.addProcessingHandler(PropertyKey.ITEM_PIPE, PipeRecipeHandler::processPipeHuge);

        OrePrefix.pipeSmallRestrictive.addProcessingHandler(PropertyKey.ITEM_PIPE,
                PipeRecipeHandler::processRestrictivePipe);
        OrePrefix.pipeNormalRestrictive.addProcessingHandler(PropertyKey.ITEM_PIPE,
                PipeRecipeHandler::processRestrictivePipe);
        OrePrefix.pipeLargeRestrictive.addProcessingHandler(PropertyKey.ITEM_PIPE,
                PipeRecipeHandler::processRestrictivePipe);
        OrePrefix.pipeHugeRestrictive.addProcessingHandler(PropertyKey.ITEM_PIPE,
                PipeRecipeHandler::processRestrictivePipe);
    }

    private static void processRestrictivePipe(OrePrefix pipePrefix, Material material, ItemPipeProperties property) {
        String unrestrictiveName = PipeRecipeHelper.resolveUnrestrictivePipeName(pipePrefix.name());
        OrePrefix unrestrictive = unrestrictiveName == null ? null : OrePrefix.getPrefix(unrestrictiveName);
        if (unrestrictive == null) return;

        if(!isModLoaded(GTQT_CORE)) {
            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder()
                    .input(unrestrictive, material)
                    .input(OrePrefix.ring, Materials.Iron, 2)
                    .output(pipePrefix, material)
                    .duration(20)
                    .EUt(VA[ULV])
                    .buildAndRegister();
        }

        ModHandler.addShapedRecipe(
                CaseFormat.UPPER_CAMEL.to(CaseFormat.LOWER_UNDERSCORE, pipePrefix.toString()) + "_" +
                        material.toCamelCaseString(),
                OreDictUnifier.get(pipePrefix, material), "PR", "Rh",
                'P', new UnificationEntry(unrestrictive, material), 'R',
                OreDictUnifier.get(OrePrefix.ring, Materials.Iron));
    }

    private static void processPipeTiny(OrePrefix pipePrefix, Material material, IMaterialProperty property) {
        ItemStack pipeStack = OreDictUnifier.get(pipePrefix, material);
        int workingTier = material.getWorkingTier();
        int size = PipeRecipeHelper.SIZE_TINY;
        int ingotCount = PipeRecipeHelper.getIngotCount(size);
        int extruderDuration = PipeRecipeHelper.computeExtruderDuration(material.getMass(), size);

        // Some pipes like wood do not have an ingot
        if (material.hasProperty(PropertyKey.INGOT)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.ingot, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_TINY)
                    .outputs(GTUtility.copy(2, pipeStack))
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        }

        if (material.hasFlag(NO_SMASHING)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.dust, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_TINY)
                    .outputs(GTUtility.copy(2, pipeStack))
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        } else {
            if (ModHandler.isMaterialWood(material)) {
                if (workingTier <= HV) {
                    ModHandler.addShapedRecipe(String.format("tiny_%s_pipe", material),
                            GTUtility.copy(2, pipeStack), " s ", "rXw",
                            'X', new UnificationEntry(OrePrefix.plank, material));
                }

                ASSEMBLER_RECIPES.recipeBuilder()
                        .input(plate, material)
                        .circuitMeta(PipeRecipeHelper.getWoodCircuitMeta(size))
                        .fluidInputs(Glue.getFluid(PipeRecipeHelper.getWoodGlueAmount(size)))
                        .output(pipePrefix, material, 2)
                        .duration(PipeRecipeHelper.getWoodAssemblerDuration(size))
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();
            } else if (workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("tiny_%s_pipe", material),
                        GTUtility.copy(2, pipeStack), " s ", "hXw",
                        'X', new UnificationEntry(OrePrefix.plate, material));
            }
        }

        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(MetaItems.SHAPE_MOLD_PIPE_TINY)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(
                            PipeRecipeHelper.getFluidAmount(size, L)))
                    .output(pipePrefix, material)
                    .EUt(6 * getVoltageMultiplier(material))
                    .duration(PipeRecipeHelper.computeSolidificationDuration(material.getMass(), size))
                    .buildAndRegister();
        }
    }

    private static void processPipeSmall(OrePrefix pipePrefix, Material material, IMaterialProperty property) {
        ItemStack pipeStack = OreDictUnifier.get(pipePrefix, material);
        int workingTier = material.getWorkingTier();
        int size = PipeRecipeHelper.SIZE_SMALL;
        int ingotCount = PipeRecipeHelper.getIngotCount(size);
        int extruderDuration = PipeRecipeHelper.computeExtruderDuration(material.getMass(), size);

        if (material.hasProperty(PropertyKey.INGOT)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.ingot, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_SMALL)
                    .outputs(pipeStack)
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        }

        if (material.hasFlag(NO_SMASHING)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.dust, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_SMALL)
                    .outputs(pipeStack)
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        } else {
            if (ModHandler.isMaterialWood(material)) {
                if (workingTier <= HV) {
                    ModHandler.addShapedRecipe(String.format("small_%s_pipe", material),
                            pipeStack, "sXr",
                            'X', new UnificationEntry(OrePrefix.plank, material));
                }

                ASSEMBLER_RECIPES.recipeBuilder()
                        .input(plate, material)
                        .circuitMeta(PipeRecipeHelper.getWoodCircuitMeta(size))
                        .fluidInputs(Glue.getFluid(PipeRecipeHelper.getWoodGlueAmount(size)))
                        .output(pipePrefix, material)
                        .duration(PipeRecipeHelper.getWoodAssemblerDuration(size))
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();

            } else if (workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("small_%s_pipe", material),
                        pipeStack, "wXh",
                        'X', new UnificationEntry(OrePrefix.plate, material));
            }
        }

        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(MetaItems.SHAPE_MOLD_PIPE_SMALL)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(
                            PipeRecipeHelper.getFluidAmount(size, L)))
                    .output(pipePrefix, material)
                    .EUt(6 * getVoltageMultiplier(material))
                    .duration(PipeRecipeHelper.computeSolidificationDuration(material.getMass(), size))
                    .buildAndRegister();
        }
    }

    private static void processPipeNormal(OrePrefix pipePrefix, Material material, IMaterialProperty property) {
        ItemStack pipeStack = OreDictUnifier.get(pipePrefix, material);
        int workingTier = material.getWorkingTier();
        int size = PipeRecipeHelper.SIZE_NORMAL;
        int ingotCount = PipeRecipeHelper.getIngotCount(size);
        int extruderDuration = PipeRecipeHelper.computeExtruderDuration(material.getMass(), size);

        if (material.hasProperty(PropertyKey.INGOT)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.ingot, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_NORMAL)
                    .outputs(pipeStack)
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        }

        if (material.hasFlag(NO_SMASHING)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.dust, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_NORMAL)
                    .outputs(pipeStack)
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        } else {
            if (ModHandler.isMaterialWood(material)) {
                if (workingTier <= HV) {
                    ModHandler.addShapedRecipe(String.format("medium_%s_pipe", material),
                            pipeStack, "XXX", "s r",
                            'X', new UnificationEntry(OrePrefix.plank, material));
                }

                ASSEMBLER_RECIPES.recipeBuilder()
                        .input(plate, material, 3)
                        .circuitMeta(PipeRecipeHelper.getWoodCircuitMeta(size))
                        .fluidInputs(Glue.getFluid(PipeRecipeHelper.getWoodGlueAmount(size)))
                        .output(pipePrefix, material)
                        .duration(PipeRecipeHelper.getWoodAssemblerDuration(size))
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();

            } else if (workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("medium_%s_pipe", material),
                        pipeStack, "XXX", "w h",
                        'X', new UnificationEntry(OrePrefix.plate, material));
            }
        }

        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(MetaItems.SHAPE_MOLD_PIPE_NORMAL)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(
                            PipeRecipeHelper.getFluidAmount(size, L)))
                    .output(pipePrefix, material)
                    .EUt(6 * getVoltageMultiplier(material))
                    .duration(PipeRecipeHelper.computeSolidificationDuration(material.getMass(), size))
                    .buildAndRegister();
        }
    }

    private static void processPipeLarge(OrePrefix pipePrefix, Material material, IMaterialProperty property) {
        ItemStack pipeStack = OreDictUnifier.get(pipePrefix, material);
        int workingTier = material.getWorkingTier();
        int size = PipeRecipeHelper.SIZE_LARGE;
        int ingotCount = PipeRecipeHelper.getIngotCount(size);
        int extruderDuration = PipeRecipeHelper.computeExtruderDuration(material.getMass(), size);

        if (material.hasProperty(PropertyKey.INGOT)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.ingot, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_LARGE)
                    .outputs(pipeStack)
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        }

        if (material.hasFlag(NO_SMASHING)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.dust, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_LARGE)
                    .outputs(pipeStack)
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        } else {
            if (ModHandler.isMaterialWood(material)) {
                if (workingTier <= HV) {
                    ModHandler.addShapedRecipe(String.format("large_%s_pipe", material),
                            pipeStack, "XXX", "s r", "XXX",
                            'X', new UnificationEntry(OrePrefix.plank, material));
                }

                ASSEMBLER_RECIPES.recipeBuilder()
                        .input(plate, material, 6)
                        .circuitMeta(PipeRecipeHelper.getWoodCircuitMeta(size))
                        .fluidInputs(Glue.getFluid(PipeRecipeHelper.getWoodGlueAmount(size)))
                        .output(pipePrefix, material)
                        .duration(PipeRecipeHelper.getWoodAssemblerDuration(size))
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();
            } else if (workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("large_%s_pipe", material),
                        pipeStack, "XXX", "w h", "XXX",
                        'X', new UnificationEntry(OrePrefix.plate, material));
            }
        }

        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(MetaItems.SHAPE_MOLD_PIPE_LARGE)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(
                            PipeRecipeHelper.getFluidAmount(size, L)))
                    .output(pipePrefix, material)
                    .EUt(6 * getVoltageMultiplier(material))
                    .duration(PipeRecipeHelper.computeSolidificationDuration(material.getMass(), size))
                    .buildAndRegister();
        }
    }

    private static void processPipeHuge(OrePrefix pipePrefix, Material material, IMaterialProperty property) {
        ItemStack pipeStack = OreDictUnifier.get(pipePrefix, material);
        int workingTier = material.getWorkingTier();
        int size = PipeRecipeHelper.SIZE_HUGE;
        int ingotCount = PipeRecipeHelper.getIngotCount(size);
        int extruderDuration = PipeRecipeHelper.computeExtruderDuration(material.getMass(), size);

        if (material.hasProperty(PropertyKey.INGOT)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.ingot, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_HUGE)
                    .outputs(pipeStack)
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        }

        if (material.hasFlag(NO_SMASHING)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.dust, material, ingotCount)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_PIPE_HUGE)
                    .outputs(pipeStack)
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        } else if (OrePrefix.plateDouble.doGenerateItem(material)) {
            if (ModHandler.isMaterialWood(material)) {
                if (workingTier <= HV) {
                    ModHandler.addShapedRecipe(String.format("huge_%s_pipe", material),
                            pipeStack, "XXX", "s r", "XXX",
                            'X', new UnificationEntry(OrePrefix.plateDouble, material));
                }

                ASSEMBLER_RECIPES.recipeBuilder()
                        .input(plateDouble, material, 6)
                        .circuitMeta(PipeRecipeHelper.getWoodCircuitMeta(size))
                        .fluidInputs(Glue.getFluid(PipeRecipeHelper.getWoodGlueAmount(size)))
                        .output(pipePrefix, material)
                        .duration(PipeRecipeHelper.getWoodAssemblerDuration(size))
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();
            } else if (workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("huge_%s_pipe", material),
                        pipeStack, "XXX", "w h", "XXX",
                        'X', new UnificationEntry(OrePrefix.plateDouble, material));
            }
        }

        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(MetaItems.SHAPE_MOLD_PIPE_HUGE)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(
                            PipeRecipeHelper.getFluidAmount(size, L)))
                    .output(pipePrefix, material)
                    .EUt(6 * getVoltageMultiplier(material))
                    .duration(PipeRecipeHelper.computeSolidificationDuration(material.getMass(), size))
                    .buildAndRegister();
        }
    }

    private static void processPipeQuadruple(OrePrefix pipePrefix, Material material, FluidPipeProperties property) {
        ItemStack smallPipe = OreDictUnifier.get(OrePrefix.pipeSmallFluid, material);
        ItemStack quadPipe = OreDictUnifier.get(pipePrefix, material);
        ModHandler.addShapedRecipe(String.format("quadruple_%s_pipe", material.toString()),
                quadPipe, "XX", "XX",
                'X', smallPipe);

        RecipeMaps.PACKER_RECIPES.recipeBuilder()
                .inputs(GTUtility.copy(4, smallPipe))
                .circuitMeta(4)
                .outputs(quadPipe)
                .duration(30)
                .EUt(VA[ULV])
                .buildAndRegister();

        RecipeMaps.UNPACKER_RECIPES.recipeBuilder()
                .inputs(quadPipe)
                .circuitMeta(4)
                .outputs(GTUtility.copy(4, smallPipe))
                .duration(30)
                .EUt(VA[ULV])
                .buildAndRegister();
    }

    private static void processPipeNonuple(OrePrefix pipePrefix, Material material, FluidPipeProperties property) {
        ItemStack smallPipe = OreDictUnifier.get(OrePrefix.pipeSmallFluid, material);
        ItemStack nonuplePipe = OreDictUnifier.get(pipePrefix, material);
        ModHandler.addShapedRecipe(String.format("nonuple_%s_pipe", material.toString()),
                nonuplePipe, "XXX", "XXX", "XXX",
                'X', smallPipe);

        RecipeMaps.PACKER_RECIPES.recipeBuilder()
                .inputs(GTUtility.copy(9, smallPipe))
                .circuitMeta(9)
                .outputs(nonuplePipe)
                .duration(40)
                .EUt(VA[ULV])
                .buildAndRegister();

        RecipeMaps.UNPACKER_RECIPES.recipeBuilder()
                .inputs(nonuplePipe)
                .circuitMeta(9)
                .outputs(GTUtility.copy(9, smallPipe))
                .duration(40)
                .EUt(VA[ULV])
                .buildAndRegister();
    }

    private static long getVoltageMultiplier(Material material) {
        return PipeRecipeHelper.getVoltageMultiplier(material.getBlastTemperature(), VA[ULV], VA[LV]);
    }
}
