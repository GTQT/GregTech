package gregtech.loaders.recipe.handlers;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.items.metaitem.MetaItem.MetaValueItem;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.recipes.ModHandler;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.materials.SoftToolAddition;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTUtility;
import gregtech.common.crafting.ToolHeadReplaceRecipe;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import com.google.common.collect.ImmutableList;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static gregtech.api.GTValues.EV;
import static gregtech.api.GTValues.HV;
import static gregtech.api.GTValues.IV;
import static gregtech.api.GTValues.LV;
import static gregtech.api.GTValues.LuV;
import static gregtech.api.GTValues.MODID;
import static gregtech.api.GTValues.MV;
import static gregtech.api.GTValues.ULV;
import static gregtech.api.GTValues.UV;
import static gregtech.api.GTValues.VA;
import static gregtech.api.GTValues.ZPM;
import static gregtech.api.recipes.RecipeMaps.LATHE_RECIPES;
import static gregtech.api.unification.material.Materials.Aluminium;
import static gregtech.api.unification.material.Materials.BlueSteel;
import static gregtech.api.unification.material.Materials.Darmstadtium;
import static gregtech.api.unification.material.Materials.HSSE;
import static gregtech.api.unification.material.Materials.NaquadahAlloy;
import static gregtech.api.unification.material.Materials.Neutronium;
import static gregtech.api.unification.material.Materials.RedSteel;
import static gregtech.api.unification.material.Materials.StainlessSteel;
import static gregtech.api.unification.material.Materials.Titanium;
import static gregtech.api.unification.material.Materials.TungstenSteel;
import static gregtech.api.unification.material.Materials.VanadiumSteel;
import static gregtech.api.unification.material.Materials.Wood;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_BOLT_SCREW;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_CURVED_PLATE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_GEAR;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_LONG_ROD;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_PLATE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_RING;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_ROD;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_SMALL_GEAR;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_SPRING_SMALL;
import static gregtech.api.unification.material.properties.PropertyKey.GEM;
import static gregtech.api.util.Mods.Names.GTQT_TEST;
import static net.minecraftforge.fml.common.Loader.isModLoaded;

public class ToolRecipeHandler {

    public static Map<Integer, MetaValueItem> motorItems = new HashMap<>();
    public static Map<Integer, Material> baseMaterials = new HashMap<>();
    public static Map<Integer, List<MetaValueItem>> batteryItems = new HashMap<>();
    public static Map<Integer, MetaValueItem> powerUnitItems = new HashMap<>();

    public static void register() {
        OrePrefix.plate.addProcessingHandler(PropertyKey.TOOL, ToolRecipeHandler::processTool);
        OrePrefix.plate.addProcessingHandler(PropertyKey.TOOL, ToolRecipeHandler::processElectricTool);
        OrePrefix.pipeSmallFluid.addProcessingHandler(PropertyKey.TOOL, ToolRecipeHandler::processTreeTap);
    }


    public static void initializeMetaItems() {
        motorItems.put(GTValues.LV, MetaItems.ELECTRIC_MOTOR_LV);
        motorItems.put(GTValues.MV, MetaItems.ELECTRIC_MOTOR_MV);
        motorItems.put(GTValues.HV, MetaItems.ELECTRIC_MOTOR_HV);
        motorItems.put(GTValues.EV, MetaItems.ELECTRIC_MOTOR_EV);
        motorItems.put(GTValues.IV, MetaItems.ELECTRIC_MOTOR_IV);

        baseMaterials.put(GTValues.LV, Materials.Steel);
        baseMaterials.put(GTValues.MV, Materials.Aluminium);
        baseMaterials.put(GTValues.HV, Materials.StainlessSteel);
        baseMaterials.put(GTValues.EV, Materials.Titanium);
        baseMaterials.put(GTValues.IV, Materials.TungstenSteel);

        powerUnitItems.put(GTValues.LV, MetaItems.POWER_UNIT_LV);
        powerUnitItems.put(GTValues.MV, MetaItems.POWER_UNIT_MV);
        powerUnitItems.put(GTValues.HV, MetaItems.POWER_UNIT_HV);
        powerUnitItems.put(GTValues.EV, MetaItems.POWER_UNIT_EV);
        powerUnitItems.put(GTValues.IV, MetaItems.POWER_UNIT_IV);

        batteryItems.put(GTValues.ULV, Collections.singletonList(MetaItems.BATTERY_ULV_TANTALUM));
        batteryItems.put(GTValues.LV, ImmutableList.of(MetaItems.BATTERY_LV_LITHIUM, MetaItems.BATTERY_LV_CADMIUM,
                MetaItems.BATTERY_LV_SODIUM));
        batteryItems.put(GTValues.MV, ImmutableList.of(MetaItems.BATTERY_MV_LITHIUM, MetaItems.BATTERY_MV_CADMIUM,
                MetaItems.BATTERY_MV_SODIUM));
        batteryItems.put(GTValues.HV, ImmutableList.of(MetaItems.BATTERY_HV_LITHIUM, MetaItems.BATTERY_HV_CADMIUM,
                MetaItems.BATTERY_HV_SODIUM, MetaItems.ENERGIUM_CRYSTAL));
        batteryItems.put(GTValues.EV, ImmutableList.of(MetaItems.BATTERY_EV_VANADIUM, MetaItems.LAPOTRON_CRYSTAL));
        batteryItems.put(GTValues.IV, ImmutableList.of(MetaItems.BATTERY_IV_VANADIUM, MetaItems.ENERGY_LAPOTRONIC_ORB));
        batteryItems.put(GTValues.LuV,
                ImmutableList.of(MetaItems.BATTERY_LUV_VANADIUM, MetaItems.ENERGY_LAPOTRONIC_ORB_CLUSTER));
        batteryItems.put(GTValues.ZPM, ImmutableList.of(MetaItems.BATTERY_ZPM_NAQUADRIA, MetaItems.ENERGY_MODULE));
        batteryItems.put(GTValues.UV, ImmutableList.of(MetaItems.BATTERY_UV_NAQUADRIA, MetaItems.ENERGY_CLUSTER));

        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.DRILL_LV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.DRILL_MV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.DRILL_HV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.DRILL_EV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.DRILL_IV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.HARD_HAMMER_LV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.HARD_HAMMER_MV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.HARD_HAMMER_HV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.HARD_HAMMER_EV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, ToolItems.HARD_HAMMER_IV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadChainsaw, ToolItems.CHAINSAW_LV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadChainsaw, ToolItems.CHAINSAW_HV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadChainsaw, ToolItems.CHAINSAW_IV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadWrench, ToolItems.WRENCH_LV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadWrench, ToolItems.WRENCH_HV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadWrench, ToolItems.WRENCH_IV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadBuzzSaw, ToolItems.BUZZSAW_LV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadBuzzSaw, ToolItems.BUZZSAW_HV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadBuzzSaw, ToolItems.BUZZSAW_IV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadScrewdriver, ToolItems.SCREWDRIVER_LV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadScrewdriver, ToolItems.SCREWDRIVER_HV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadScrewdriver, ToolItems.SCREWDRIVER_IV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.pipeSmallFluid, ToolItems.TREE_TAP_LV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.pipeSmallFluid, ToolItems.TREE_TAP_HV);
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.pipeSmallFluid, ToolItems.TREE_TAP_IV);

        ForgeRegistries.RECIPES
                .register(new ToolHeadReplaceRecipe().setRegistryName(new ResourceLocation(MODID, "replacetoolhead")));
    }

    public static void registerPowerUnitRecipes() {
        for (int tier : powerUnitItems.keySet()) {
            MetaValueItem powerUnitItem = powerUnitItems.get(tier);
            List<MetaValueItem> tieredBatteryItems = batteryItems.get(tier);
            Material baseMaterial = baseMaterials.get(tier);
            MetaValueItem motorItem = motorItems.get(tier);
            if (!ToolRecipeHelper.hasValidPowerUnitData(powerUnitItem != null,
                    tieredBatteryItems != null && !tieredBatteryItems.isEmpty(),
                    baseMaterial != null, motorItem != null)) {
                continue;
            }
            for (MetaValueItem batteryItem : tieredBatteryItems) {
                ItemStack batteryStack = batteryItem.getStackForm();
                IElectricItem electricBattery = batteryStack.getCapability(
                        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
                if (electricBattery == null) {
                    continue;
                }
                long maxCharge = electricBattery.getMaxCharge();
                ItemStack powerUnitStack = powerUnitItem.getMaxChargeOverrideStack(maxCharge);
                String recipeName = ToolRecipeHelper.formatPowerUnitRecipeName(
                        powerUnitItem.unlocalizedName, batteryItem.unlocalizedName);

                ModHandler.addShapedEnergyTransferRecipe(recipeName, powerUnitStack,
                        Ingredient.fromStacks(batteryStack), true, false,
                        "YRf", "PSP", "XPH",
                        'R', new UnificationEntry(OrePrefix.stick, baseMaterial),
                        'P', new UnificationEntry(OrePrefix.plate, baseMaterial),
                        'S', new UnificationEntry(OrePrefix.spring, baseMaterial),
                        'Y', new UnificationEntry(OrePrefix.screw, baseMaterial),
                        'H', batteryStack,
                        'X', motorItem.getStackForm());
            }
        }
    }

    private static void processTool(OrePrefix prefix, Material material, MaterialToolProperty property) {
        UnificationEntry stick = new UnificationEntry(OrePrefix.stick, Materials.Wood);
        UnificationEntry plate = new UnificationEntry(OrePrefix.plate, material);
        UnificationEntry ingot = new UnificationEntry(material.hasProperty(GEM) ? OrePrefix.gem : OrePrefix.ingot,
                material);
        if (material.hasFlag(GENERATE_PLATE)) {
            addToolRecipe(material, ToolItems.MINING_HAMMER, true,
                    "PPf", "PPS", "PPh",
                    'P', plate,
                    'S', stick);

            addToolRecipe(material, ToolItems.SPADE, false,
                    "fPh", "PSP", " S ",
                    'P', plate,
                    'S', stick);

            addToolRecipe(material, ToolItems.SAW, false,
                    "PPS", "fhS",
                    'P', plate,
                    'S', stick);

            addToolRecipe(material, ToolItems.AXE, false,
                    "PIh", "PS ", "fS ",
                    'P', plate,
                    'I', ingot,
                    'S', stick);

            addToolRecipe(material, ToolItems.DOUBLE_AXE, false,
                    "PIP", "PSP", "fSh",
                    'P', plate,
                    'I', ingot,
                    'S', stick);

            addToolRecipe(material, ToolItems.HOE, false,
                    "PIh", "fS ", " S ",
                    'P', plate,
                    'I', ingot,
                    'S', stick);

            addToolRecipe(material, ToolItems.PICKAXE, false,
                    "PII", "fSh", " S ",
                    'P', plate,
                    'I', ingot,
                    'S', stick);

            addToolRecipe(material, ToolItems.SCYTHE, false,
                    "PPI", "fSh", " S ",
                    'P', plate,
                    'I', ingot,
                    'S', stick);

            addToolRecipe(material, ToolItems.SHOVEL, false,
                    "fPh", " S ", " S ",
                    'P', plate,
                    'S', stick);

            addToolRecipe(material, ToolItems.SWORD, false,
                    " P ", "fPh", " S ",
                    'P', plate,
                    'S', stick);

            addToolRecipe(material, ToolItems.HARD_HAMMER, true,
                    "II ", "IIS", "II ",
                    'I', ingot,
                    'S', stick);

            addToolRecipe(material, ToolItems.FILE, true,
                    "P", "P", "S",
                    'P', plate,
                    'S', stick);

            addToolRecipe(material, ToolItems.KNIFE, false,
                    "fPh", " S ",
                    'P', plate,
                    'S', stick);

            addToolRecipe(material, ToolItems.WRENCH, false,
                    "PhP", " P ", " P ",
                    'P', plate);

            // Combination Wrench
            addToolRecipe(material, ToolItems.COMBINATION_WRENCH, true,
                    "PhP", "IPI", "fP ",
                    'I', ingot,
                    'P', plate);

            addToolRecipe(material, ToolItems.CLUB, true,
                    " II", "III", "SI ",
                    'I', ingot,
                    'S', stick);

            addToolRecipe(material, ToolItems.BENDING_CYLINDER, false,
                    "sfh", "III", "III",
                    'I', ingot);

            addToolRecipe(material, ToolItems.BENDING_CYLINDER_SMALL, false,
                    "sfh", "III",
                    'I', ingot);

            // Pocket Multitool
            if (ToolRecipeHelper.shouldGeneratePocketMultitool(true,
                    material.hasFlag(GENERATE_LONG_ROD), material.hasFlag(GENERATE_RING),
                    material.hasFlag(GENERATE_BOLT_SCREW))) {
                addToolRecipe(material, ToolItems.MULTITOOL_CLOSED, true,
                        "wPR", "PPS", "RSB",
                        'B', new UnificationEntry(OrePrefix.screw, material),
                        'S', new UnificationEntry(OrePrefix.stickLong, material),
                        'P', plate,
                        'R', new UnificationEntry(OrePrefix.ring, material));
            }
        }
        boolean hasRod = material.hasFlag(GENERATE_ROD);
        boolean hasPlate = material.hasFlag(GENERATE_PLATE);
        boolean hasBoltScrew = material.hasFlag(GENERATE_BOLT_SCREW);
        if (hasRod) {
            UnificationEntry rod = new UnificationEntry(OrePrefix.stick, material);
            if (hasPlate) {
                addToolRecipe(material, ToolItems.BUTCHERY_KNIFE, false,
                        "PPf", "PP ", "Sh ",
                        'P', plate,
                        'S', rod);

                if (ToolRecipeHelper.shouldGenerateBoltScrewRodTools(true, true, hasBoltScrew)) {
                    addToolRecipe(material, ToolItems.WIRE_CUTTER, false,
                            "PfP", "hPd", "STS",
                            'P', plate,
                            'T', new UnificationEntry(OrePrefix.screw, material),
                            'S', rod);

                    addToolRecipe(material, ToolItems.SHEARS, false,
                            "PfP", "hGd", "STS",
                            'P', plate,
                            'G', new UnificationEntry(OrePrefix.gearSmall, material),
                            'T', new UnificationEntry(OrePrefix.screw, material),
                            'S', rod);

                    addToolRecipe(material, ToolItems.TREE_TAP, false,
                            "STS", "HHH", "Pfh",
                            'P', plate,
                            'T', new UnificationEntry(OrePrefix.gearSmall, material),
                            'H', new UnificationEntry(OrePrefix.pipeSmallFluid, Wood),
                            'S', stick);
                }
            }

            if (ToolRecipeHelper.shouldGenerateToolbelt(true, hasBoltScrew, material.hasFlag(GENERATE_RING))) {
                addToolRecipe(material, ToolItems.TOOLBELT, false,
                        "SSS", "LLL", "RSR",
                        'L', Items.LEATHER,
                        'S', new UnificationEntry(OrePrefix.screw, material),
                        'R', new UnificationEntry(OrePrefix.ring, material));
            }

            addToolRecipe(material, ToolItems.SCREWDRIVER, true,
                    " fS", " Sh", "W  ",
                    'S', rod,
                    'W', stick);

            addToolRecipe(material, ToolItems.CROWBAR, true,
                    "hDS", "DSD", "SDf",
                    'S', rod,
                    'D', new UnificationEntry(OrePrefix.dye, MarkerMaterials.Color.Blue));
        }

        if (ToolRecipeHelper.shouldGeneratePincers(material.hasFlag(GENERATE_CURVED_PLATE), hasBoltScrew)) {
            addToolRecipe(material, ToolItems.PINCERS, false,
                    "XhX", " T ", "SdS",
                    'X', new UnificationEntry(OrePrefix.plateCurved, material),
                    'T', new UnificationEntry(OrePrefix.screw, material),
                    'S', stick);
        }

        if (ToolRecipeHelper.shouldGenerateUniversalSpade(hasPlate, hasRod)) {
            // Universal Spade
            addToolRecipe(material, ToolItems.UNIVERSAL_SPADE, true,
                    "hPP", "DRP", "RDf",
                    'P', plate,
                    'R', stick,
                    'D', new UnificationEntry(OrePrefix.dye, MarkerMaterials.Color.Blue));
        }

        if (ToolRecipeHelper.shouldGenerateFlintAndSteel(material.hasFlag(GENERATE_SPRING_SMALL),
                material.hasFlag(GENERATE_SMALL_GEAR), material == Materials.Steel)) {
            // Flint And Steel
            addToolRecipe(material, ToolItems.FLINT_AND_STEEL, false,
                    " G ", " F ", " S ",
                    'G', new UnificationEntry(OrePrefix.gearSmall, material),
                    'S', new UnificationEntry(OrePrefix.springSmall, material),
                    'F', new ItemStack(Items.FLINT));
        }
    }

    private static void processTreeTap(OrePrefix orePrefix, Material material, MaterialToolProperty property) {
        // tree tap
        OrePrefix toolPrefix = OrePrefix.pipeSmallFluid;
        addElectricToolRecipe(toolPrefix, material, new IGTTool[] { ToolItems.TREE_TAP_LV, ToolItems.TREE_TAP_HV, ToolItems.TREE_TAP_IV });
    }

    private static void processElectricTool(OrePrefix prefix, Material material, MaterialToolProperty property) {
        final long voltageMultiplier = ToolRecipeHelper.getVoltageMultiplier(
                material.getBlastTemperature(), VA[ULV], VA[LV]);
        OrePrefix toolPrefix;

        if (material.hasFlag(GENERATE_PLATE)) {
            final UnificationEntry plate = new UnificationEntry(OrePrefix.plate, material);
            final UnificationEntry steelPlate = new UnificationEntry(OrePrefix.plate, Materials.Steel);
            final UnificationEntry steelRing = new UnificationEntry(OrePrefix.ring, Materials.Steel);

            // drill
            toolPrefix = OrePrefix.toolHeadDrill;
            ModHandler.addShapedRecipe(String.format("drill_head_%s", material),
                    OreDictUnifier.get(toolPrefix, material),
                    "XSX", "XSX", "ShS",
                    'X', plate,
                    'S', steelPlate);

            addElectricToolRecipe(toolPrefix, material, new IGTTool[] { ToolItems.DRILL_LV, ToolItems.DRILL_MV,
                    ToolItems.DRILL_HV, ToolItems.DRILL_EV, ToolItems.DRILL_IV });

            addHammerDrillRecipe(toolPrefix, material,
                    new IGTTool[] { ToolItems.HARD_HAMMER_LV, ToolItems.HARD_HAMMER_MV, ToolItems.HARD_HAMMER_HV,
                            ToolItems.HARD_HAMMER_EV, ToolItems.HARD_HAMMER_IV });

            // chainsaw
            toolPrefix = OrePrefix.toolHeadChainsaw;
            ModHandler.addShapedRecipe(String.format("chainsaw_head_%s", material),
                    OreDictUnifier.get(toolPrefix, material),
                    "SRS", "XhX", "SRS",
                    'X', plate,
                    'S', steelPlate,
                    'R', steelRing);

            addElectricToolRecipe(toolPrefix, material, new IGTTool[] { ToolItems.CHAINSAW_LV, ToolItems.CHAINSAW_HV,ToolItems.CHAINSAW_IV });

            // wrench
            toolPrefix = OrePrefix.toolHeadWrench;
            addElectricToolRecipe(toolPrefix, material,
                    new IGTTool[] { ToolItems.WRENCH_LV, ToolItems.WRENCH_HV, ToolItems.WRENCH_IV });

            ModHandler.addShapedRecipe(String.format("wrench_head_%s", material),
                    OreDictUnifier.get(toolPrefix, material),
                    "hXW", "XRX", "WXd",
                    'X', plate,
                    'R', steelRing,
                    'W', new UnificationEntry(OrePrefix.screw, Materials.Steel));

            // buzzsaw
            toolPrefix = OrePrefix.toolHeadBuzzSaw;
            addElectricToolRecipe(toolPrefix, material, new IGTTool[] { ToolItems.BUZZSAW_LV,ToolItems.BUZZSAW_HV,ToolItems.BUZZSAW_IV });

            ModHandler.addShapedRecipe(String.format("buzzsaw_blade_%s", material),
                    OreDictUnifier.get(toolPrefix, material),
                    "sXh", "X X", "fXx",
                    'X', plate);

            if (material.hasFlag(GENERATE_GEAR)) {
                LATHE_RECIPES.recipeBuilder()
                        .input(OrePrefix.gear, material)
                        .output(toolPrefix, material)
                        .duration(ToolRecipeHelper.computeBuzzsawLatheDuration(material.getMass()))
                        .EUt(GTUtility.scaleVoltage(8 * voltageMultiplier, material.getWorkingTier()))
                        .buildAndRegister();
            }

            // wirecutter
            addElectricWirecutterRecipe(material,
                    new IGTTool[] { ToolItems.WIRECUTTER_LV, ToolItems.WIRECUTTER_HV, ToolItems.WIRECUTTER_IV });
            addTrimmerRecipe(material,
                    new IGTTool[] { ToolItems.TRIMMER_LV, ToolItems.TRIMMER_HV, ToolItems.TRIMMER_IV });


            addElectricMotorizedPestleRecipe(material,
                    new IGTTool[] { ToolItems.MOTORIZED_PESTLE_LV, ToolItems.MOTORIZED_PESTLE_HV, ToolItems.MOTORIZED_PESTLE_IV });
        }

        // screwdriver
        if (material.hasFlag(GENERATE_LONG_ROD)) {
            toolPrefix = OrePrefix.toolHeadScrewdriver;
            addElectricToolRecipe(toolPrefix, material, new IGTTool[] { ToolItems.SCREWDRIVER_LV, ToolItems.SCREWDRIVER_HV, ToolItems.SCREWDRIVER_IV });

            ModHandler.addShapedRecipe(String.format("screwdriver_tip_%s", material),
                    OreDictUnifier.get(toolPrefix, material),
                    "fR", " h",
                    'R', new UnificationEntry(OrePrefix.stickLong, material));
        }

    }

    public static void addElectricToolRecipe(OrePrefix toolHead, Material material, IGTTool[] toolItems) {
        for (IGTTool toolItem : toolItems) {
            int tier = toolItem.getElectricTier();
            ItemStack powerUnitStack = powerUnitItems.get(tier).getStackForm();
            IElectricItem powerUnit = powerUnitStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
            ItemStack tool = toolItem.get(material, 0, powerUnit.getMaxCharge());
            ModHandler.addShapedEnergyTransferRecipe(String.format("%s_%s", toolItem.getToolId(), material),
                    tool,
                    Ingredient.fromStacks(powerUnitStack), true, true,
                    "wHd", " U ",
                    'H', new UnificationEntry(toolHead, material),
                    'U', powerUnitStack);
        }
    }

    public static void addElectricWirecutterRecipe(Material material, IGTTool[] toolItems) {
        for (IGTTool toolItem : toolItems) {
            int tier = toolItem.getElectricTier();
            ItemStack powerUnitStack = powerUnitItems.get(tier).getStackForm();
            IElectricItem powerUnit = powerUnitStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
            ItemStack tool = toolItem.get(material, 0, powerUnit.getMaxCharge());
            ModHandler.addShapedEnergyTransferRecipe(String.format("%s_%s", toolItem.getToolId(), material), tool,
                    Ingredient.fromStacks(powerUnitStack), true, true,
                    "PfP", "hPd", "RUR",
                    'P', new UnificationEntry(OrePrefix.plate, material),
                    'U', powerUnitStack,
                    'R', new UnificationEntry(OrePrefix.stick, material));
        }
    }

    public static void addTrimmerRecipe(Material material, IGTTool[] toolItems) {
        for (IGTTool toolItem : toolItems) {
            int tier = toolItem.getElectricTier();
            ItemStack powerUnitStack = powerUnitItems.get(tier).getStackForm();
            IElectricItem powerUnit = powerUnitStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
            ItemStack tool = toolItem.get(material, 0, powerUnit.getMaxCharge());
            ModHandler.addShapedEnergyTransferRecipe(String.format("%s_%s", toolItem.getToolId(), material), tool,
                    Ingredient.fromStacks(powerUnitStack), true, true,
                    "PfP", "hGd", "RUR",
                    'P', new UnificationEntry(OrePrefix.plate, material),
                    'G', new UnificationEntry(OrePrefix.gearSmall, material),
                    'U', powerUnitStack,
                    'R', new UnificationEntry(OrePrefix.stick, material));
        }
    }

    public static void addElectricMotorizedPestleRecipe(Material material, IGTTool[] toolItems) {
        for (IGTTool toolItem : toolItems) {
            int tier = toolItem.getElectricTier();
            ItemStack powerUnitStack = powerUnitItems.get(tier).getStackForm();
            IElectricItem powerUnit = powerUnitStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
            ItemStack tool = toolItem.get(material, 0, powerUnit.getMaxCharge());
            ModHandler.addShapedEnergyTransferRecipe(String.format("%s_%s", toolItem.getToolId(), material), tool,
                    Ingredient.fromStacks(powerUnitStack), true, true,
                    "PdP", "RPR", "fUh",
                    'P', new UnificationEntry(OrePrefix.stick, material),
                    'U', powerUnitStack,
                    'R', new UnificationEntry(OrePrefix.plate, material));
        }
    }
    public static void addHammerDrillRecipe(OrePrefix toolHead, Material material, IGTTool[] toolItems) {
        for (IGTTool toolItem : toolItems) {
            int tier = toolItem.getElectricTier();
            ItemStack powerUnitStack = powerUnitItems.get(tier).getStackForm();
            IElectricItem powerUnit = powerUnitStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
            ItemStack tool = toolItem.get(material, 0, powerUnit.getMaxCharge());
            ModHandler.addShapedEnergyTransferRecipe(String.format("%s_%s", toolItem.getToolId(), material),
                    tool,
                    Ingredient.fromStacks(powerUnitStack), true, true,
                    "dHw", "PUP",
                    'P', new UnificationEntry(OrePrefix.plate, material),
                    'H', new UnificationEntry(toolHead, material),
                    'U', powerUnitStack);
        }
    }

    public static void addToolRecipe(@NotNull Material material, @NotNull IGTTool tool, boolean mirrored,
                                     Object... recipe) {
        String recipeName = ToolRecipeHelper.formatToolRecipeName(tool.getToolId(), material.toString());
        if (mirrored) {
            ModHandler.addMirroredShapedRecipe(recipeName, tool.get(material), recipe);
        } else {
            ModHandler.addShapedRecipe(recipeName, tool.get(material), recipe);
        }
    }

    public static void registerCustomToolRecipes() {
        registerFlintToolRecipes();
        registerMortarRecipes();
        if(!isModLoaded(GTQT_TEST))registerSoftToolRecipes();
        registerElectricRecipes();
    }

    private static void registerFlintToolRecipes() {
        final UnificationEntry flint = new UnificationEntry(OrePrefix.gem, Materials.Flint);
        final UnificationEntry stick = new UnificationEntry(OrePrefix.stick, Materials.Wood);

        addToolRecipe(Materials.Flint, ToolItems.MORTAR, false,
                " I ", "SIS", "SSS",
                'I', flint,
                'S', OrePrefix.stone);

        addToolRecipe(Materials.Flint, ToolItems.SWORD, false,
                "I", "I", "S",
                'I', flint,
                'S', stick);

        addToolRecipe(Materials.Flint, ToolItems.PICKAXE, false,
                "III", " S ", " S ",
                'I', flint,
                'S', stick);

        addToolRecipe(Materials.Flint, ToolItems.SHOVEL, false,
                "I", "S", "S",
                'I', flint,
                'S', stick);

        addToolRecipe(Materials.Flint, ToolItems.AXE, true,
                "II", "IS", " S",
                'I', flint,
                'S', stick);

        addToolRecipe(Materials.Flint, ToolItems.DOUBLE_AXE, true,
                "III", "ISI", " S ",
                'I', flint,
                'S', stick);

        addToolRecipe(Materials.Flint, ToolItems.HOE, true,
                "II", " S", " S",
                'I', flint,
                'S', stick);

        addToolRecipe(Materials.Flint, ToolItems.KNIFE, false,
                "I", "S",
                'I', flint,
                'S', stick);
    }

    private static void registerMortarRecipes() {
        for (Material material : new Material[] {
                Materials.Bronze, Materials.Iron, Materials.Invar, Materials.Steel, Materials.DamascusSteel,
                Materials.CobaltBrass, Materials.WroughtIron, TungstenSteel, NaquadahAlloy, Neutronium,
                StainlessSteel, VanadiumSteel, RedSteel, BlueSteel, HSSE }) {
            addToolRecipe(material, ToolItems.MORTAR, false,
                    " I ", "SIS", "SSS",
                    'I', new UnificationEntry(material.hasProperty(GEM) ? OrePrefix.gem : OrePrefix.ingot, material),
                    'S', OrePrefix.stone);
        }
    }

    private static void registerSoftToolRecipes() {
        final Material[] softMaterials = SoftToolAddition.softMaterials;

        final UnificationEntry stick = new UnificationEntry(OrePrefix.stick, Materials.Wood);

        for (Material material : softMaterials) {
            if (ModHandler.isMaterialWood(material)) {
                addToolRecipe(material, ToolItems.SOFT_MALLET, true,
                        "II ", "IIS", "II ",
                        'I', new UnificationEntry(OrePrefix.plank, material),
                        'S', stick);
            } else {
                addToolRecipe(material, ToolItems.SOFT_MALLET, true,
                        "II ", "IIS", "II ",
                        'I', new UnificationEntry(OrePrefix.ingot, material),
                        'S', stick);

                addToolRecipe(material, ToolItems.PLUNGER, true,
                        "xPP", " SP", "S f",
                        'P', new UnificationEntry(OrePrefix.plate, material),
                        'S', stick);
            }
        }
    }

    private static void registerElectricRecipes() {
        for (MetaValueItem batteryItem : batteryItems.get(LV)) {
            ModHandler.addShapedEnergyTransferRecipe("prospector_lv_" + batteryItem.unlocalizedName,
                    MetaItems.PROSPECTOR_LV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_LV.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, Materials.Steel),
                    'S', MetaItems.SENSOR_LV.getStackForm(),
                    'D', new UnificationEntry(OrePrefix.plate, Materials.Glass),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.LV),
                    'B', batteryItem.getStackForm());

            ModHandler.addShapedEnergyTransferRecipe("magnet_lv_" + batteryItem.unlocalizedName,
                    MetaItems.ITEM_MAGNET_LV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "MwM", "MBM", "CPC",
                    'M', new UnificationEntry(OrePrefix.stick, Materials.SteelMagnetic),
                    'P', new UnificationEntry(OrePrefix.plate, Materials.Steel),
                    'C', new UnificationEntry(OrePrefix.cableGtSingle, Materials.Tin),
                    'B', batteryItem.getStackForm());
        }

        for (MetaValueItem batteryItem : batteryItems.get(MV)) {
            ModHandler.addShapedEnergyTransferRecipe("prospector_mv_" + batteryItem.unlocalizedName,
                    MetaItems.PROSPECTOR_MV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_MV.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, Aluminium),
                    'S', MetaItems.SENSOR_MV.getStackForm(),
                    'D', new UnificationEntry(OrePrefix.plate, Materials.Glass),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.MV),
                    'B', batteryItem.getStackForm());

            ModHandler.addShapedEnergyTransferRecipe("tricorder_" + batteryItem.unlocalizedName,
                    MetaItems.TRICORDER_SCANNER.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_MV.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, Materials.Aluminium),
                    'S', MetaItems.SENSOR_MV.getStackForm(),
                    'D', MetaItems.COVER_SCREEN.getStackForm(),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.HV),
                    'B', batteryItem.getStackForm());

            ModHandler.addShapedEnergyTransferRecipe("cover_copy_paste_" + batteryItem.unlocalizedName,
                    MetaItems.TOOL_COVER_COPY_PASTE.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "PSP", "PCP", "PBP",
                    'P', new UnificationEntry(OrePrefix.plate, Materials.Aluminium),
                    'S', MetaItems.TOOL_DATA_STICK.getStackForm(),
                    'C', MetaItems.COVER_SCREEN.getStackForm(),
                    'B', batteryItem.getStackForm());
        }

        for (MetaValueItem batteryItem : batteryItems.get(HV)) {
            ModHandler.addShapedEnergyTransferRecipe("prospector_hv_" + batteryItem.unlocalizedName,
                    MetaItems.PROSPECTOR_HV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_HV.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, Materials.StainlessSteel),
                    'S', MetaItems.SENSOR_HV.getStackForm(),
                    'D', MetaItems.COVER_SCREEN.getStackForm(),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.HV),
                    'B', batteryItem.getStackForm());

            ModHandler.addShapedEnergyTransferRecipe("magnet_hv_" + batteryItem.unlocalizedName,
                    MetaItems.ITEM_MAGNET_HV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "MwM", "MBM", "CPC",
                    'M', new UnificationEntry(OrePrefix.stick, Materials.NeodymiumMagnetic),
                    'P', new UnificationEntry(OrePrefix.plate, Materials.StainlessSteel),
                    'C', new UnificationEntry(OrePrefix.cableGtSingle, Materials.Gold),
                    'B', batteryItem.getStackForm());
        }
        //ev
        for (MetaValueItem batteryItem : batteryItems.get(EV)) {
            ModHandler.addShapedEnergyTransferRecipe("prospector_ev_" + batteryItem.unlocalizedName,
                    MetaItems.PROSPECTOR_EV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_EV.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, Titanium),
                    'S', MetaItems.SENSOR_EV.getStackForm(),
                    'D', MetaItems.COVER_SCREEN.getStackForm(),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.EV),
                    'B', batteryItem.getStackForm());
        }
        //iv
        for (MetaValueItem batteryItem : batteryItems.get(IV)) {
            ModHandler.addShapedEnergyTransferRecipe("prospector_iv_" + batteryItem.unlocalizedName,
                    MetaItems.PROSPECTOR_IV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_IV.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, TungstenSteel),
                    'S', MetaItems.SENSOR_IV.getStackForm(),
                    'D', MetaItems.COVER_SCREEN.getStackForm(),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.IV),
                    'B', batteryItem.getStackForm());
        }
        for (MetaValueItem batteryItem : batteryItems.get(LuV)) {
            ModHandler.addShapedEnergyTransferRecipe("prospector_luv_" + batteryItem.unlocalizedName,
                    MetaItems.PROSPECTOR_LUV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_LuV.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, Materials.RhodiumPlatedPalladium),
                    'S', MetaItems.SENSOR_LuV.getStackForm(),
                    'D', MetaItems.COVER_SCREEN.getStackForm(),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.LuV),
                    'B', batteryItem.getStackForm());
        }
        //zpm
        for (MetaValueItem batteryItem : batteryItems.get(ZPM)) {
            ModHandler.addShapedEnergyTransferRecipe("prospector_zpm_" + batteryItem.unlocalizedName,
                    MetaItems.PROSPECTOR_ZPM.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_ZPM.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, NaquadahAlloy),
                    'S', MetaItems.SENSOR_ZPM.getStackForm(),
                    'D', MetaItems.COVER_SCREEN.getStackForm(),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.ZPM),
                    'B', batteryItem.getStackForm());
        }
        //uv
        for (MetaValueItem batteryItem : batteryItems.get(UV)) {
            ModHandler.addShapedEnergyTransferRecipe("prospector_uv_" + batteryItem.unlocalizedName,
                    MetaItems.PROSPECTOR_UV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_UV.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, Darmstadtium),
                    'S', MetaItems.SENSOR_UV.getStackForm(),
                    'D', MetaItems.COVER_SCREEN.getStackForm(),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.UV),
                    'B', batteryItem.getStackForm());
        }
        /*
        //uhv
        for (MetaValueItem batteryItem : batteryItems.get(UHV)) {
            ModHandler.addShapedEnergyTransferRecipe("prospector_uhv_" + batteryItem.unlocalizedName,
                    MetaItems.PROSPECTOR_UHV.getStackForm(),
                    batteryItem::isItemEqual, true, true,
                    "EPS", "CDC", "PBP",
                    'E', MetaItems.EMITTER_UHV.getStackForm(),
                    'P', new UnificationEntry(OrePrefix.plate, Neutronium),
                    'S', MetaItems.SENSOR_UHV.getStackForm(),
                    'D', MetaItems.COVER_SCREEN.getStackForm(),
                    'C', new UnificationEntry(OrePrefix.circuit, MarkerMaterials.Tier.UHV),
                    'B', batteryItem.getStackForm());
        }

         */
    }
}
