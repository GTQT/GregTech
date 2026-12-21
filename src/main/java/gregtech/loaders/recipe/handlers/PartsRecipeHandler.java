package gregtech.loaders.recipe.handlers;

import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.MarkerMaterial;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.DustProperty;
import gregtech.api.unification.material.properties.GemProperty;
import gregtech.api.unification.material.properties.IngotProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTUtility;
import gregtech.common.ConfigHolder;
import gregtech.common.items.MetaItems;
import gregtech.common.items.behaviors.AbstractMaterialPartBehavior;

import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;

import static gregtech.api.GTValues.HV;
import static gregtech.api.GTValues.L;
import static gregtech.api.GTValues.LV;
import static gregtech.api.GTValues.MV;
import static gregtech.api.GTValues.ULV;
import static gregtech.api.GTValues.VA;
import static gregtech.api.recipes.RecipeMaps.ALLOY_SMELTER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.BENDER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.LATHE_RECIPES;
import static gregtech.api.recipes.RecipeMaps.LOOM_RECIPES;
import static gregtech.api.recipes.RecipeMaps.POLISHER_RECIPES;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_BOLT_SCREW;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_CURVED_PLATE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_EXTRA;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_PLATE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_ROD;
import static gregtech.api.unification.material.info.MaterialFlags.NO_SMASHING;
import static gregtech.api.unification.ore.OrePrefix.dust;
import static gregtech.api.unification.ore.OrePrefix.dustSmall;
import static gregtech.api.unification.ore.OrePrefix.foil;
import static gregtech.api.unification.ore.OrePrefix.gearSmall;
import static gregtech.api.unification.ore.OrePrefix.gemExquisite;
import static gregtech.api.unification.ore.OrePrefix.gemLegendary;
import static gregtech.api.unification.ore.OrePrefix.ingot;
import static gregtech.api.unification.ore.OrePrefix.lens;
import static gregtech.api.unification.ore.OrePrefix.nugget;
import static gregtech.api.unification.ore.OrePrefix.plate;
import static gregtech.api.unification.ore.OrePrefix.plateCurved;
import static gregtech.api.unification.ore.OrePrefix.ring;
import static gregtech.api.unification.ore.OrePrefix.round;
import static gregtech.api.unification.ore.OrePrefix.screw;
import static gregtech.api.unification.ore.OrePrefix.springSmall;
import static gregtech.api.unification.ore.OrePrefix.stick;
import static gregtech.api.unification.ore.OrePrefix.stickLong;
import static gregtech.api.util.DyeUtil.determineDyeColor;
import static gregtech.api.util.Mods.Names.GTQT_CORE;
import static net.minecraftforge.fml.common.Loader.isModLoaded;

public class PartsRecipeHandler {

    private PartsRecipeHandler() {}

    public static void register() {
        OrePrefix.stick.addProcessingHandler(PropertyKey.DUST, PartsRecipeHandler::processStick);
        OrePrefix.stickLong.addProcessingHandler(PropertyKey.DUST, PartsRecipeHandler::processLongStick);

        OrePrefix.plateCurved.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processPlateCurved);
        OrePrefix.plate.addProcessingHandler(PropertyKey.DUST, PartsRecipeHandler::processPlate);
        OrePrefix.plateDouble.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processPlateDouble);
        OrePrefix.plateTriple.addProcessingHandler(PropertyKey.INGOT,
                (p, m, prop) -> processPlateMultiple(p, m, 3));
        OrePrefix.plateQuadruple.addProcessingHandler(PropertyKey.INGOT,
                (p, m, prop) -> processPlateMultiple(p, m, 4));
        OrePrefix.plateQuintuple.addProcessingHandler(PropertyKey.INGOT,
                (p, m, prop) -> processPlateMultiple(p, m, 5));
        OrePrefix.plateDense.addProcessingHandler(PropertyKey.INGOT,
                (p, m, prop) -> processPlateMultiple(p, m, 9));

        OrePrefix.turbineBlade.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processTurbine);
        OrePrefix.rotor.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processRotor);
        OrePrefix.bolt.addProcessingHandler(PropertyKey.DUST, PartsRecipeHandler::processBolt);
        OrePrefix.screw.addProcessingHandler(PropertyKey.DUST, PartsRecipeHandler::processScrew);
        OrePrefix.wireFine.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processFineWire);
        OrePrefix.foil.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processFoil);
        OrePrefix.lens.addProcessingHandler(PropertyKey.GEM, PartsRecipeHandler::processLens);

        OrePrefix.gear.addProcessingHandler(PropertyKey.DUST, PartsRecipeHandler::processGear);
        OrePrefix.gearSmall.addProcessingHandler(PropertyKey.DUST, PartsRecipeHandler::processGear);
        OrePrefix.ring.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processRing);
        OrePrefix.springSmall.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processSpringSmall);
        OrePrefix.spring.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processSpring);
        OrePrefix.round.addProcessingHandler(PropertyKey.INGOT, PartsRecipeHandler::processRound);
    }

    public static void processBolt(OrePrefix boltPrefix, Material material, DustProperty property) {
        ItemStack boltStack = OreDictUnifier.get(boltPrefix, material);
        ItemStack ingotStack = OreDictUnifier.get(OrePrefix.ingot, material);
        int workingTier = material.getWorkingTier();

        RecipeMaps.CUTTER_RECIPES.recipeBuilder()
                .input(OrePrefix.screw, material)
                .outputs(boltStack)
                .duration(20)
                .EUt(GTUtility.scaleVoltage(24, workingTier))
                .buildAndRegister();

        if (!boltStack.isEmpty() && !ingotStack.isEmpty()) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.ingot, material)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_BOLT)
                    .outputs(GTUtility.copy(8, boltStack))
                    .duration(15)
                    .EUt(GTUtility.scaleVoltage(VA[MV], workingTier))
                    .buildAndRegister();

            if (material.hasFlag(NO_SMASHING)) {
                RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                        .input(OrePrefix.dust, material)
                        .notConsumable(MetaItems.SHAPE_EXTRUDER_BOLT)
                        .outputs(GTUtility.copy(8, boltStack))
                        .duration(15)
                        .EUt(GTUtility.scaleVoltage(VA[MV], workingTier))
                        .buildAndRegister();
            }
        }
    }

    public static void processScrew(OrePrefix screwPrefix, Material material, DustProperty property) {
        ItemStack screwStack = OreDictUnifier.get(screwPrefix, material);
        int workingTier = material.getWorkingTier();

        RecipeMaps.LATHE_RECIPES.recipeBuilder()
                .input(OrePrefix.bolt, material)
                .outputs(screwStack)
                .duration(PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 1, 8))
                .EUt(GTUtility.scaleVoltage(4, workingTier))
                .buildAndRegister();

        if (workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("screw_%s", material),
                    screwStack, "fX", "X ",
                    'X', new UnificationEntry(OrePrefix.bolt, material));
        }
    }

    public static void processFoil(OrePrefix foilPrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();
        int massDuration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 1, 1);

        if (!material.hasFlag(NO_SMASHING) && workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("bending_foil_%s", material),
                    OreDictUnifier.get(OrePrefix.foil, material, 2),
                    "hPe",
                    'P', new UnificationEntry(OrePrefix.plate, material));
        }

        RecipeMaps.BENDER_RECIPES.recipeBuilder()
                .input(plate, material)
                .output(foilPrefix, material, 4)
                .duration(massDuration)
                .EUt(GTUtility.scaleVoltage(24, workingTier))
                .circuitMeta(1)
                .buildAndRegister();

        RecipeMaps.BENDER_RECIPES.recipeBuilder()
                .input(ingot, material)
                .output(foilPrefix, material, 4)
                .duration(massDuration)
                .EUt(GTUtility.scaleVoltage(24, workingTier))
                .circuitMeta(10)
                .buildAndRegister();

        if (material.hasFlag(NO_SMASHING)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(ingot, material)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_FOIL)
                    .output(foilPrefix, material, 4)
                    .duration(massDuration)
                    .EUt(GTUtility.scaleVoltage(24, workingTier))
                    .buildAndRegister();

            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(dust, material)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_FOIL)
                    .output(foilPrefix, material, 4)
                    .duration(massDuration)
                    .EUt(GTUtility.scaleVoltage(24, workingTier))
                    .buildAndRegister();
        }
    }

    public static void processFineWire(OrePrefix fineWirePrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();
        int doubleMassDuration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 2, 1);

        if (!OreDictUnifier.get(foil, material).isEmpty() && workingTier <= HV)
            ModHandler.addShapelessRecipe(String.format("fine_wire_%s", material.toString()),
                    OreDictUnifier.get(fineWirePrefix, material),
                    'x', new UnificationEntry(OrePrefix.foil, material));

        if (material.hasProperty(PropertyKey.WIRE)) {
            RecipeMaps.WIREMILL_RECIPES.recipeBuilder()
                    .input(OrePrefix.wireGtSingle, material)
                    .circuitMeta(1)
                    .output(fineWirePrefix, material, 4)
                    .duration(PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 3, 2))
                    .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                    .buildAndRegister();

        }

        RecipeMaps.WIREMILL_RECIPES.recipeBuilder()
                .input(OrePrefix.ingot, material)
                .circuitMeta(3)
                .output(fineWirePrefix, material, 8)
                .duration(doubleMassDuration)
                .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                .buildAndRegister();

        if (material.hasFluid()) {
            LOOM_RECIPES.recipeBuilder()
                    .fluidInputs(material.getFluid(144))
                    .circuitMeta(3)
                    .output(fineWirePrefix, material, 8)
                    .duration(doubleMassDuration)
                    .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                    .buildAndRegister();
        }
    }

    public static void processGear(OrePrefix gearPrefix, Material material, DustProperty property) {
        int workingTier = material.getWorkingTier();

        ItemStack stack = OreDictUnifier.get(gearPrefix, material);
        if (gearPrefix == OrePrefix.gear && material.hasProperty(PropertyKey.INGOT)) {
            long voltageMultiplier = getVoltageMultiplier(material);
            int extruderDuration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 5, 1);
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.ingot, material, 4)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_GEAR)
                    .outputs(OreDictUnifier.get(gearPrefix, material))
                    .duration(extruderDuration)
                    .EUt(GTUtility.scaleVoltage(8 * voltageMultiplier, workingTier))
                    .buildAndRegister();

            RecipeMaps.ALLOY_SMELTER_RECIPES.recipeBuilder()
                    .input(OrePrefix.ingot, material, 8)
                    .notConsumable(MetaItems.SHAPE_MOLD_GEAR)
                    .outputs(OreDictUnifier.get(gearPrefix, material))
                    .duration(PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 10, 1))
                    .EUt(GTUtility.scaleVoltage(2 * voltageMultiplier, workingTier))
                    .buildAndRegister();

            if (material.hasFlag(NO_SMASHING)) {
                RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                        .input(OrePrefix.dust, material, 4)
                        .notConsumable(MetaItems.SHAPE_EXTRUDER_GEAR)
                        .outputs(OreDictUnifier.get(gearPrefix, material))
                        .duration(extruderDuration)
                        .EUt(GTUtility.scaleVoltage(8 * voltageMultiplier, workingTier))
                        .buildAndRegister();
            }
        }

        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            boolean isSmall = gearPrefix == OrePrefix.gearSmall;
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(isSmall ? MetaItems.SHAPE_MOLD_GEAR_SMALL : MetaItems.SHAPE_MOLD_GEAR)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(
                            PartsRecipeHelper.gearSolidificationFluidAmount(isSmall, L)))
                    .outputs(stack)
                    .duration(PartsRecipeHelper.gearSolidificationDuration(isSmall))
                    .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                    .buildAndRegister();
        }

        if (material.hasFlag(GENERATE_PLATE) && material.hasFlag(GENERATE_ROD)) {
            if (gearPrefix == OrePrefix.gearSmall) {
                if (workingTier <= HV) {
                    ModHandler.addShapedRecipe(String.format("small_gear_%s", material),
                            OreDictUnifier.get(gearSmall, material),
                            " R ", "hPx", " R ", 'R', new UnificationEntry(stick, material), 'P',
                            new UnificationEntry(plate, material));
                }

                int smallGearDuration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 1, 1);
                long smallGearBaseEUt = PartsRecipeHelper.getSmallGearOrRotorBaseEUt(material.getBlastTemperature());
                RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                        .input(OrePrefix.ingot, material)
                        .notConsumable(MetaItems.SHAPE_EXTRUDER_GEAR_SMALL)
                        .outputs(stack)
                        .duration(smallGearDuration)
                        .EUt(GTUtility.scaleVoltage(smallGearBaseEUt, workingTier))
                        .buildAndRegister();

                RecipeMaps.ALLOY_SMELTER_RECIPES.recipeBuilder()
                        .input(ingot, material, 2)
                        .notConsumable(MetaItems.SHAPE_MOLD_GEAR_SMALL.getStackForm())
                        .output(gearSmall, material)
                        .duration(smallGearDuration)
                        .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                        .buildAndRegister();

                if (material.hasFlag(NO_SMASHING)) {
                    RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                            .input(OrePrefix.dust, material)
                            .notConsumable(MetaItems.SHAPE_EXTRUDER_GEAR_SMALL)
                            .outputs(stack)
                            .duration(smallGearDuration)
                            .EUt(GTUtility.scaleVoltage(smallGearBaseEUt, workingTier))
                            .buildAndRegister();
                }
            } else if (workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("gear_%s", material), stack,
                        "RPR", "PwP", "RPR",
                        'P', new UnificationEntry(OrePrefix.plate, material),
                        'R', new UnificationEntry(OrePrefix.stick, material));
            }
        }
    }

    public static void processLens(OrePrefix lensPrefix, Material material, GemProperty property) {
        ItemStack stack = OreDictUnifier.get(lensPrefix, material);
        int workingTier = material.getWorkingTier();

        POLISHER_RECIPES.recipeBuilder()
                .input(plate, material)
                .output(lens, material)
                .output(dustSmall, material)
                .duration(1200)
                .EUt(GTUtility.scaleVoltage(VA[MV], workingTier))
                .buildAndRegister();

        if (!OreDictUnifier.get(gemExquisite, material).isEmpty()) {
            POLISHER_RECIPES.recipeBuilder()
                    .input(gemExquisite, material)
                    .output(lens, material)
                    .output(dust, material, 2)
                    .duration(2400)
                    .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                    .buildAndRegister();
        }

        if (!OreDictUnifier.get(gemLegendary, material).isEmpty()) {
            POLISHER_RECIPES.recipeBuilder()
                    .input(gemLegendary, material)
                    .output(lens, material,2)
                    .output(dust, material, 4)
                    .duration(2400)
                    .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                    .buildAndRegister();
        }

        if (material == Materials.Diamond) { // override Diamond Lens to be LightBlue
            OreDictUnifier.registerOre(stack, OrePrefix.craftingLens, MarkerMaterials.Color.LightBlue);
        } else if (material == Materials.Ruby) { // override Ruby Lens to be Red
            OreDictUnifier.registerOre(stack, OrePrefix.craftingLens, MarkerMaterials.Color.Red);
        } else if (material == Materials.Emerald) { // override Emerald Lens to be Green
            OreDictUnifier.registerOre(stack, OrePrefix.craftingLens, MarkerMaterials.Color.Green);
        } else if (material == Materials.Glass) { // the overriding is done in OreDictionaryLoader to prevent log spam
            OreDictUnifier.registerOre(stack, OrePrefix.craftingLens.name() + material.toCamelCaseString());
        } else { // add more custom lenses here if needed

            // Default behavior for determining lens color, left for addons and CraftTweaker
            EnumDyeColor dyeColor = determineDyeColor(material.getMaterialRGB());
            MarkerMaterial colorMaterial = MarkerMaterials.Color.COLORS.get(dyeColor);
            OreDictUnifier.registerOre(stack, OrePrefix.craftingLens, colorMaterial);
        }
    }

    public static void processPlate(OrePrefix platePrefix, Material material, DustProperty property) {
        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(MetaItems.SHAPE_MOLD_PLATE)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(L))
                    .outputs(OreDictUnifier.get(platePrefix, material))
                    .duration(40)
                    .EUt(GTUtility.scaleVoltage(VA[ULV], material.getWorkingTier()))
                    .buildAndRegister();
        }
    }

    public static void processPlateDouble(OrePrefix doublePrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();

        if (material.hasFlag(GENERATE_PLATE)) {
            if (!material.hasFlag(NO_SMASHING) && workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("plate_double_%s", material),
                        OreDictUnifier.get(doublePrefix, material),
                        "h", "P", "P", 'P', new UnificationEntry(plate, material));
            }
            processPlateMultiple(doublePrefix, material, 2);
        }
    }

    static OrePrefix[] INGOT_PREFIXES = new OrePrefix[]{OrePrefix.ingotDouble, OrePrefix.ingotTriple, OrePrefix.ingotQuadruple, OrePrefix.ingotQuintuple};

    public static void processPlateMultiple(OrePrefix orePrefix, Material material, int multiplier) {
        if (!material.hasFlag(GENERATE_EXTRA) || !PartsRecipeHelper.isValidPlateMultiplier(multiplier)) return;
        int workingTier = material.getWorkingTier();
        int duration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), multiplier, 1);

        int ingotIndex = PartsRecipeHelper.multiPlateIngotPrefixIndex(multiplier);
        if (ingotIndex >= 0) {
            RecipeMaps.BENDER_RECIPES.recipeBuilder()
                    .input(INGOT_PREFIXES[ingotIndex], material)
                    .circuitMeta(multiplier)
                    .output(orePrefix, material)
                    .duration(duration)
                    .EUt(GTUtility.scaleVoltage(48, workingTier))
                    .buildAndRegister();
        }

        RecipeMaps.BENDER_RECIPES.recipeBuilder()
                .input(OrePrefix.plate, material, multiplier)
                .circuitMeta(multiplier)
                .output(orePrefix, material)
                .duration(duration)
                .EUt(GTUtility.scaleVoltage(96, workingTier))
                .buildAndRegister();

        RecipeMaps.UNPACKER_RECIPES.recipeBuilder()
                .input(orePrefix, material)
                .output(plate, material, multiplier)
                .duration(duration)
                .EUt(GTUtility.scaleVoltage(36, workingTier))
                .buildAndRegister();
    }

    public static void processPlateCurved(OrePrefix curvedPrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();
        int duration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 1, 1);

        // Bender: plate → curved plate
        BENDER_RECIPES.recipeBuilder()
                .input(plate, material)
                .output(curvedPrefix, material)
                .circuitMeta(10)
                .duration(duration)
                .EUt(GTUtility.scaleVoltage(24, workingTier))
                .buildAndRegister();

        // Forge Hammer: curved plate → plate (reversing)
        RecipeMaps.FORGE_HAMMER_RECIPES.recipeBuilder()
                .input(curvedPrefix, material)
                .output(plate, material)
                .duration(duration)
                .EUt(GTUtility.scaleVoltage(24, workingTier))
                .buildAndRegister();

        // Hand-crafting for low-tier materials: hammer + plate → curved plate
        if (workingTier <= HV && !material.hasFlag(NO_SMASHING)) {
            ModHandler.addShapedRecipe(String.format("plate_curved_%s", material),
                    OreDictUnifier.get(curvedPrefix, material),
                    "h", "P", "b",
                    'P', new UnificationEntry(OrePrefix.plate, material));
        }
    }

    public static void processRing(OrePrefix ringPrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();
        int ringDuration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 2, 1);

        RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                .input(OrePrefix.ingot, material)
                .notConsumable(MetaItems.SHAPE_EXTRUDER_RING)
                .outputs(OreDictUnifier.get(ringPrefix, material, 4))
                .duration(ringDuration)
                .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                .buildAndRegister();

        if (!material.hasFlag(NO_SMASHING)) {
            if (workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("bending_ring_%s", material),
                        OreDictUnifier.get(OrePrefix.ring, material),
                        "h", "S", "e",
                        'S', new UnificationEntry(OrePrefix.stick, material));
            }
        } else {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.dust, material)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_RING)
                    .outputs(OreDictUnifier.get(ringPrefix, material, 4))
                    .duration(ringDuration)
                    .EUt(GTUtility.scaleVoltage(6 * getVoltageMultiplier(material), workingTier))
                    .buildAndRegister();
        }
    }

    public static void processSpringSmall(OrePrefix springPrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();

        if (workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("bending_small_spring_%s", material),
                    OreDictUnifier.get(OrePrefix.springSmall, material),
                    "hSe",
                    'S', new UnificationEntry(OrePrefix.stick, material));
        }

        BENDER_RECIPES.recipeBuilder()
                .input(stick, material)
                .output(springSmall, material, 2)
                .circuitMeta(1)
                .duration(PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 1, 2))
                .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                .buildAndRegister();
    }

    public static void processSpring(OrePrefix springPrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();

        RecipeMaps.BENDER_RECIPES.recipeBuilder()
                .input(stickLong, material)
                .outputs(OreDictUnifier.get(OrePrefix.spring, material))
                .circuitMeta(1)
                .duration(200)
                .EUt(GTUtility.scaleVoltage(16, workingTier))
                .buildAndRegister();

        if (workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("bending_spring_%s", material),
                    OreDictUnifier.get(OrePrefix.spring, material),
                    "hSb",
                    'S', new UnificationEntry(OrePrefix.stickLong, material));
        }
    }

    public static void processRotor(OrePrefix rotorPrefix, Material material, IngotProperty property) {
        ItemStack stack = OreDictUnifier.get(rotorPrefix, material);
        int workingTier = material.getWorkingTier();

        if (workingTier <= HV) {
            if(material.hasFlag(GENERATE_CURVED_PLATE))
            {
                ModHandler.addShapedRecipe(String.format("rotor_%s", material), stack,
                        "ChC", "SRf", "CdC",
                        'C', new UnificationEntry(plateCurved, material),
                        'S', new UnificationEntry(screw, material),
                        'R', new UnificationEntry(ring, material));
            } else {
                ModHandler.addShapedRecipe(String.format("rotor_%s", material), stack,
                        "ChC", "SRf", "CdC",
                        'C', new UnificationEntry(plate, material),
                        'S', new UnificationEntry(screw, material),
                        'R', new UnificationEntry(ring, material));
            }
        }

        if (material.hasFluid() && material.getProperty(PropertyKey.FLUID).solidifiesFrom() != null) {
            RecipeMaps.FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .notConsumable(MetaItems.SHAPE_MOLD_ROTOR)
                    .fluidInputs(material.getProperty(PropertyKey.FLUID).solidifiesFrom(L * 4))
                    .outputs(GTUtility.copy(stack))
                    .duration(120)
                    .EUt(GTUtility.scaleVoltage(VA[LV], workingTier))
                    .buildAndRegister();
        }

        int rotorDuration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 4, 1);
        long rotorBaseEUt = PartsRecipeHelper.getSmallGearOrRotorBaseEUt(material.getBlastTemperature());
        RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                .input(ingot, material, 4)
                .notConsumable(MetaItems.SHAPE_EXTRUDER_ROTOR)
                .outputs(GTUtility.copy(stack))
                .duration(rotorDuration)
                .EUt(GTUtility.scaleVoltage(rotorBaseEUt, workingTier))
                .buildAndRegister();

        if (material.hasFlag(NO_SMASHING)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(dust, material, 4)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_ROTOR)
                    .outputs(GTUtility.copy(stack))
                    .duration(rotorDuration)
                    .EUt(GTUtility.scaleVoltage(rotorBaseEUt, workingTier))
                    .buildAndRegister();
        }
    }

    public static void processStick(OrePrefix stickPrefix, Material material, DustProperty property) {
        int workingTier = material.getWorkingTier();
        int doubleMassDuration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 2, 1);

        if (material.hasProperty(PropertyKey.GEM) || material.hasProperty(PropertyKey.INGOT)) {
            RecipeBuilder<?> builder = RecipeMaps.LATHE_RECIPES.recipeBuilder()
                    .input(material.hasProperty(PropertyKey.GEM) ? OrePrefix.gem : OrePrefix.ingot, material)
                    .duration(doubleMassDuration)
                    .EUt(GTUtility.scaleVoltage(16, workingTier));

            if (ConfigHolder.recipes.harderRods) {
                builder.output(OrePrefix.stick, material);
                builder.output(OrePrefix.dustSmall, material, 2);
            } else {
                builder.output(OrePrefix.stick, material, 2);
            }
            builder.buildAndRegister();
        }

        if (material.hasFlag(GENERATE_BOLT_SCREW)) {
            ItemStack boltStack = OreDictUnifier.get(OrePrefix.bolt, material);
            RecipeMaps.CUTTER_RECIPES.recipeBuilder()
                    .input(stickPrefix, material)
                    .outputs(GTUtility.copy(4, boltStack))
                    .duration(doubleMassDuration)
                    .EUt(GTUtility.scaleVoltage(4, workingTier))
                    .buildAndRegister();

            if (workingTier <= HV) {
                ModHandler.addShapedRecipe(String.format("bolt_saw_%s", material),
                        GTUtility.copy(2, boltStack),
                        "s ", " X",
                        'X', new UnificationEntry(OrePrefix.stick, material));
            }
        }
    }

    public static void processLongStick(OrePrefix longStickPrefix, Material material, DustProperty property) {
        ItemStack stack = OreDictUnifier.get(longStickPrefix, material);
        ItemStack stickStack = OreDictUnifier.get(OrePrefix.stick, material);
        int workingTier = material.getWorkingTier();
        int massDuration = PartsRecipeHelper.computeScaledMassDuration(material.getMass(), 1, 1);

        RecipeMaps.CUTTER_RECIPES.recipeBuilder()
                .input(longStickPrefix, material)
                .outputs(GTUtility.copy(2, stickStack))
                .duration(massDuration)
                .EUt(GTUtility.scaleVoltage(4, workingTier))
                .buildAndRegister();

        if (workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("stick_long_%s", material),
                    GTUtility.copy(2, stickStack),
                    "s", "X", 'X', new UnificationEntry(OrePrefix.stickLong, material));

            if (material.hasProperty(PropertyKey.GEM)) {
                ModHandler.addShapedRecipe(String.format("stick_long_gem_flawless_%s", material),
                        stickStack,
                        "sf",
                        "G ",
                        'G', new UnificationEntry(OrePrefix.gemFlawless, material));

                ModHandler.addShapedRecipe(String.format("stick_long_gem_exquisite_%s", material),
                        GTUtility.copy(2, stickStack),
                        "sf", "G ",
                        'G', new UnificationEntry(OrePrefix.gemExquisite, material));

                ModHandler.addShapedRecipe(String.format("stick_long_gem_legendary_%s", material),
                        GTUtility.copy(4, stickStack),
                        " f", "Gs",
                        'G', new UnificationEntry(OrePrefix.gemLegendary, material));
            }

            ModHandler.addShapedRecipe(String.format("stick_long_stick_%s", material), stack,
                    "ShS",
                    'S', new UnificationEntry(OrePrefix.stick, material));
        }

        if (!isModLoaded(GTQT_CORE)) {
            RecipeMaps.FORGE_HAMMER_RECIPES.recipeBuilder()
                    .input(OrePrefix.stick, material, 2)
                    .outputs(stack)
                    .duration(massDuration)
                    .EUt(GTUtility.scaleVoltage(16, workingTier))
                    .buildAndRegister();
        }

        if (material.hasProperty(PropertyKey.INGOT)) {
            RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                    .input(OrePrefix.ingot, material)
                    .notConsumable(MetaItems.SHAPE_EXTRUDER_ROD_LONG)
                    .outputs(stack)
                    .duration(massDuration)
                    .EUt(GTUtility.scaleVoltage(64, workingTier))
                    .buildAndRegister();

            if (material.hasFlag(NO_SMASHING)) {
                RecipeMaps.EXTRUDER_RECIPES.recipeBuilder()
                        .input(OrePrefix.dust, material)
                        .notConsumable(MetaItems.SHAPE_EXTRUDER_ROD_LONG)
                        .outputs(stack)
                        .duration(massDuration)
                        .EUt(GTUtility.scaleVoltage(64, workingTier))
                        .buildAndRegister();
            }
        }
    }

    public static void processTurbine(OrePrefix toolPrefix, Material material, IngotProperty property) {
        ItemStack rotorStack = MetaItems.TURBINE_ROTOR.getStackForm();
        AbstractMaterialPartBehavior.setPartMaterial(rotorStack, material);
        int workingTier = material.getWorkingTier();

        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder()
                .input(OrePrefix.turbineBlade, material, 8)
                .input(OrePrefix.stickLong, Materials.Magnalium)
                .outputs(rotorStack)
                .duration(200)
                .EUt(400)
                .buildAndRegister();

        boolean hasDoublePlate = OrePrefix.plateDouble.doGenerateItem(material);
        RecipeMaps.FORMING_PRESS_RECIPES.recipeBuilder()
                .input(hasDoublePlate ? OrePrefix.plateDouble : OrePrefix.plate, material,
                        PartsRecipeHelper.turbinePlateInputCount(hasDoublePlate))
                .input(OrePrefix.screw, material, 2)
                .outputs(OreDictUnifier.get(toolPrefix, material))
                .duration(20)
                .EUt(GTUtility.scaleVoltage(256, workingTier))
                .buildAndRegister();

        if (hasDoublePlate && workingTier <= HV) {
            ModHandler.addShapedRecipe(String.format("turbine_blade_%s", material),
                    OreDictUnifier.get(toolPrefix, material),
                    "PPP", "SPS", "fPd",
                    'P', new UnificationEntry(OrePrefix.plateDouble, material),
                    'S', new UnificationEntry(OrePrefix.screw, material));
        }
    }

    public static void processRound(OrePrefix roundPrefix, Material material, IngotProperty property) {
        int workingTier = material.getWorkingTier();

        if (!material.hasFlag(NO_SMASHING) && workingTier <= HV) {

            ModHandler.addShapedRecipe(String.format("round_%s", material),
                    OreDictUnifier.get(round, material),
                    "fN", "Nh", 'N', new UnificationEntry(nugget, material));

            ModHandler.addShapedRecipe(String.format("round_from_ingot_%s", material),
                    OreDictUnifier.get(round, material, 4),
                    "fIh", 'I', new UnificationEntry(ingot, material));
        }

        LATHE_RECIPES.recipeBuilder()
                .input(nugget, material)
                .output(round, material)
                .duration(100)
                .EUt(GTUtility.scaleVoltage(VA[ULV], workingTier))
                .buildAndRegister();
    }

    private static long getVoltageMultiplier(Material material) {
        return PartsRecipeHelper.getVoltageMultiplier(material.getBlastTemperature(), VA[ULV], VA[LV]);
    }
}
