package gregtech.loaders.recipe;

import gregtech.api.GTValues;
import gregtech.api.items.OreDictNames;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.MarkerMaterial;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTUtility;
import gregtech.api.util.Mods;
import gregtech.api.util.recipeUtility;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.BlockAsphalt;
import gregtech.common.blocks.BlockCleanroomCasing;
import gregtech.common.blocks.BlockFusionCasing;
import gregtech.common.blocks.BlockGlassCasing;
import gregtech.common.blocks.BlockLamp;
import gregtech.common.blocks.BlockMachineCasing.MachineCasingType;
import gregtech.common.blocks.BlockMetalCasing.MetalCasingType;
import gregtech.common.blocks.BlockWireCoil.CoilType;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.blocks.StoneVariantBlock;
import gregtech.common.blocks.StoneVariantBlock.StoneVariant;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityMultiblockPart;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumTank;
import gregtech.loaders.recipe.chemistry.AssemblerRecipeLoader;
import gregtech.loaders.recipe.chemistry.ChemistryRecipes;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.oredict.OreDictionary;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.stream.Collectors;

import static gregtech.api.GTValues.EV;
import static gregtech.api.GTValues.HV;
import static gregtech.api.GTValues.IV;
import static gregtech.api.GTValues.L;
import static gregtech.api.GTValues.LV;
import static gregtech.api.GTValues.LuV;
import static gregtech.api.GTValues.MV;
import static gregtech.api.GTValues.SECOND;
import static gregtech.api.GTValues.ULV;
import static gregtech.api.GTValues.UV;
import static gregtech.api.GTValues.VA;
import static gregtech.api.GTValues.ZPM;
import static gregtech.api.recipes.RecipeMaps.ALLOY_SMELTER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.ASSEMBLER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.BATH_CONDENSER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.BENDER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.BLAST_RECIPES;
import static gregtech.api.recipes.RecipeMaps.CANNER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.CHEMICAL_BATH_RECIPES;
import static gregtech.api.recipes.RecipeMaps.COKE_OVEN_RECIPES;
import static gregtech.api.recipes.RecipeMaps.COMPRESSOR_RECIPES;
import static gregtech.api.recipes.RecipeMaps.EXTRACTOR_RECIPES;
import static gregtech.api.recipes.RecipeMaps.EXTRUDER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.FLUID_HEATER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.FLUID_SOLIDFICATION_RECIPES;
import static gregtech.api.recipes.RecipeMaps.FORGE_HAMMER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.FORMING_PRESS_RECIPES;
import static gregtech.api.recipes.RecipeMaps.LASER_ENGRAVER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.MACERATOR_RECIPES;
import static gregtech.api.recipes.RecipeMaps.MIXER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.PRIMITIVE_BLAST_FURNACE_RECIPES;
import static gregtech.api.recipes.RecipeMaps.ROASTER_RECIPES;
import static gregtech.api.unification.material.Materials.Acetone;
import static gregtech.api.unification.material.Materials.Aluminium;
import static gregtech.api.unification.material.Materials.Andesite;
import static gregtech.api.unification.material.Materials.AntimonyTrioxide;
import static gregtech.api.unification.material.Materials.ArsenicTrioxide;
import static gregtech.api.unification.material.Materials.Ash;
import static gregtech.api.unification.material.Materials.BandedIron;
import static gregtech.api.unification.material.Materials.Basalt;
import static gregtech.api.unification.material.Materials.Bone;
import static gregtech.api.unification.material.Materials.Brass;
import static gregtech.api.unification.material.Materials.Bronze;
import static gregtech.api.unification.material.Materials.Carbon;
import static gregtech.api.unification.material.Materials.CarbonMonoxide;
import static gregtech.api.unification.material.Materials.Chalcopyrite;
import static gregtech.api.unification.material.Materials.Charcoal;
import static gregtech.api.unification.material.Materials.Chrome;
import static gregtech.api.unification.material.Materials.Coal;
import static gregtech.api.unification.material.Materials.CobaltOxide;
import static gregtech.api.unification.material.Materials.Cobaltite;
import static gregtech.api.unification.material.Materials.Coke;
import static gregtech.api.unification.material.Materials.Concrete;
import static gregtech.api.unification.material.Materials.Copper;
import static gregtech.api.unification.material.Materials.Creosote;
import static gregtech.api.unification.material.Materials.CupricOxide;
import static gregtech.api.unification.material.Materials.DarkAsh;
import static gregtech.api.unification.material.Materials.Darmstadtium;
import static gregtech.api.unification.material.Materials.Diamond;
import static gregtech.api.unification.material.Materials.Diorite;
import static gregtech.api.unification.material.Materials.DistilledWater;
import static gregtech.api.unification.material.Materials.Electrum;
import static gregtech.api.unification.material.Materials.EnderPearl;
import static gregtech.api.unification.material.Materials.Endstone;
import static gregtech.api.unification.material.Materials.Ferrosilite;
import static gregtech.api.unification.material.Materials.Galena;
import static gregtech.api.unification.material.Materials.Garnierite;
import static gregtech.api.unification.material.Materials.Glass;
import static gregtech.api.unification.material.Materials.Glowstone;
import static gregtech.api.unification.material.Materials.Gold;
import static gregtech.api.unification.material.Materials.Granite;
import static gregtech.api.unification.material.Materials.GraniteBlack;
import static gregtech.api.unification.material.Materials.GraniteRed;
import static gregtech.api.unification.material.Materials.GreenSapphire;
import static gregtech.api.unification.material.Materials.HighPressureSteam;
import static gregtech.api.unification.material.Materials.Ice;
import static gregtech.api.unification.material.Materials.Iridium;
import static gregtech.api.unification.material.Materials.Iron;
import static gregtech.api.unification.material.Materials.Lead;
import static gregtech.api.unification.material.Materials.Magnesia;
import static gregtech.api.unification.material.Materials.Magnesite;
import static gregtech.api.unification.material.Materials.Marble;
import static gregtech.api.unification.material.Materials.Massicot;
import static gregtech.api.unification.material.Materials.Meat;
import static gregtech.api.unification.material.Materials.NaquadahAlloy;
import static gregtech.api.unification.material.Materials.Netherrack;
import static gregtech.api.unification.material.Materials.Neutronium;
import static gregtech.api.unification.material.Materials.Oxygen;
import static gregtech.api.unification.material.Materials.Paper;
import static gregtech.api.unification.material.Materials.Pentlandite;
import static gregtech.api.unification.material.Materials.Platinum;
import static gregtech.api.unification.material.Materials.Polybenzimidazole;
import static gregtech.api.unification.material.Materials.Polycaprolactam;
import static gregtech.api.unification.material.Materials.Polydimethylsiloxane;
import static gregtech.api.unification.material.Materials.Polyethylene;
import static gregtech.api.unification.material.Materials.Polytetrafluoroethylene;
import static gregtech.api.unification.material.Materials.PolyvinylAcetate;
import static gregtech.api.unification.material.Materials.Pyrite;
import static gregtech.api.unification.material.Materials.RawRubber;
import static gregtech.api.unification.material.Materials.Redrock;
import static gregtech.api.unification.material.Materials.RhodiumPlatedPalladium;
import static gregtech.api.unification.material.Materials.RoseGold;
import static gregtech.api.unification.material.Materials.Ruby;
import static gregtech.api.unification.material.Materials.Sapphire;
import static gregtech.api.unification.material.Materials.Silicon;
import static gregtech.api.unification.material.Materials.SiliconDioxide;
import static gregtech.api.unification.material.Materials.SiliconeRubber;
import static gregtech.api.unification.material.Materials.Silver;
import static gregtech.api.unification.material.Materials.Soapstone;
import static gregtech.api.unification.material.Materials.SolderingAlloy;
import static gregtech.api.unification.material.Materials.Sphalerite;
import static gregtech.api.unification.material.Materials.StainlessSteel;
import static gregtech.api.unification.material.Materials.Steam;
import static gregtech.api.unification.material.Materials.SteamExhaust;
import static gregtech.api.unification.material.Materials.Steel;
import static gregtech.api.unification.material.Materials.Stibnite;
import static gregtech.api.unification.material.Materials.Stone;
import static gregtech.api.unification.material.Materials.SulfurDioxide;
import static gregtech.api.unification.material.Materials.SupercriticalSteam;
import static gregtech.api.unification.material.Materials.Talc;
import static gregtech.api.unification.material.Materials.Tetrahedrite;
import static gregtech.api.unification.material.Materials.Titanium;
import static gregtech.api.unification.material.Materials.Toluene;
import static gregtech.api.unification.material.Materials.Tungsten;
import static gregtech.api.unification.material.Materials.TungstenSteel;
import static gregtech.api.unification.material.Materials.Water;
import static gregtech.api.unification.material.Materials.WaterproofPaint;
import static gregtech.api.unification.material.Materials.Wood;
import static gregtech.api.unification.material.Materials.WroughtIron;
import static gregtech.api.unification.material.Materials.Zincite;
import static gregtech.api.unification.ore.OrePrefix.block;
import static gregtech.api.unification.ore.OrePrefix.cableGtSingle;
import static gregtech.api.unification.ore.OrePrefix.circuit;
import static gregtech.api.unification.ore.OrePrefix.craftingLens;
import static gregtech.api.unification.ore.OrePrefix.dust;
import static gregtech.api.unification.ore.OrePrefix.dustImpure;
import static gregtech.api.unification.ore.OrePrefix.dustTiny;
import static gregtech.api.unification.ore.OrePrefix.foil;
import static gregtech.api.unification.ore.OrePrefix.gem;
import static gregtech.api.unification.ore.OrePrefix.ingot;
import static gregtech.api.unification.ore.OrePrefix.ingotHot;
import static gregtech.api.unification.ore.OrePrefix.lampGt;
import static gregtech.api.unification.ore.OrePrefix.log;
import static gregtech.api.unification.ore.OrePrefix.nugget;
import static gregtech.api.unification.ore.OrePrefix.pipeNormalFluid;
import static gregtech.api.unification.ore.OrePrefix.pipeNormalItem;
import static gregtech.api.unification.ore.OrePrefix.pipeSmallFluid;
import static gregtech.api.unification.ore.OrePrefix.plate;
import static gregtech.api.unification.ore.OrePrefix.plateDouble;
import static gregtech.api.unification.ore.OrePrefix.ring;
import static gregtech.api.unification.ore.OrePrefix.rotor;
import static gregtech.api.unification.ore.OrePrefix.screw;
import static gregtech.api.unification.ore.OrePrefix.springSmall;
import static gregtech.api.unification.ore.OrePrefix.stick;
import static gregtech.api.unification.ore.OrePrefix.stickLong;
import static gregtech.api.unification.ore.OrePrefix.stone;
import static gregtech.api.unification.ore.OrePrefix.wireFine;
import static gregtech.api.unification.ore.OrePrefix.wireGtSingle;
import static gregtech.api.util.Mods.Names.GTQT_CORE;
import static gregtech.api.util.Mods.Names.GTQT_TEST;
import static gregtech.api.util.Mods.Names.GT_STEAM;
import static gregtech.common.blocks.BlockMetalCasing.MetalCasingType.BRONZE_BRICKS;
import static gregtech.common.blocks.MetaBlocks.METAL_CASING;
import static gregtech.common.items.MetaItems.BASIC_TAPE;
import static gregtech.common.items.MetaItems.BATTERY_CASE;
import static gregtech.common.items.MetaItems.CARBON_MESH;
import static gregtech.common.items.MetaItems.CLIPBOARD;
import static gregtech.common.items.MetaItems.COKE_OVEN_BRICK;
import static gregtech.common.items.MetaItems.CONVEYOR_MODULE_HV;
import static gregtech.common.items.MetaItems.COVER_ACTIVITY_DETECTOR;
import static gregtech.common.items.MetaItems.COVER_ACTIVITY_DETECTOR_ADVANCED;
import static gregtech.common.items.MetaItems.COVER_AIR_VENT;
import static gregtech.common.items.MetaItems.COVER_DRAIN;
import static gregtech.common.items.MetaItems.COVER_ENDER_FLUID_LINK;
import static gregtech.common.items.MetaItems.COVER_ENDER_ITEM_LINK;
import static gregtech.common.items.MetaItems.COVER_ENERGY_DETECTOR;
import static gregtech.common.items.MetaItems.COVER_ENERGY_DETECTOR_ADVANCED;
import static gregtech.common.items.MetaItems.COVER_FLUID_DETECTOR;
import static gregtech.common.items.MetaItems.COVER_FLUID_DETECTOR_ADVANCED;
import static gregtech.common.items.MetaItems.COVER_FLUID_VOIDING;
import static gregtech.common.items.MetaItems.COVER_FLUID_VOIDING_ADVANCED;
import static gregtech.common.items.MetaItems.COVER_INFINITE_WATER_EV;
import static gregtech.common.items.MetaItems.COVER_INFINITE_WATER_HV;
import static gregtech.common.items.MetaItems.COVER_INFINITE_WATER_LV;
import static gregtech.common.items.MetaItems.COVER_INFINITE_WATER_MV;
import static gregtech.common.items.MetaItems.COVER_ITEM_DETECTOR;
import static gregtech.common.items.MetaItems.COVER_ITEM_DETECTOR_ADVANCED;
import static gregtech.common.items.MetaItems.COVER_ITEM_VOIDING;
import static gregtech.common.items.MetaItems.COVER_ITEM_VOIDING_ADVANCED;
import static gregtech.common.items.MetaItems.COVER_MAINTENANCE_DETECTOR;
import static gregtech.common.items.MetaItems.COVER_SCREEN;
import static gregtech.common.items.MetaItems.COVER_STORAGE;
import static gregtech.common.items.MetaItems.COVER_STORAGE_HUGE;
import static gregtech.common.items.MetaItems.COVER_STORAGE_LARGE;
import static gregtech.common.items.MetaItems.COVER_STORAGE_MEDIUM;
import static gregtech.common.items.MetaItems.DUCT_TAPE;
import static gregtech.common.items.MetaItems.ELECTRIC_PISTON_EV;
import static gregtech.common.items.MetaItems.ELECTRIC_PISTON_HV;
import static gregtech.common.items.MetaItems.ELECTRIC_PISTON_LV;
import static gregtech.common.items.MetaItems.ELECTRIC_PISTON_MV;
import static gregtech.common.items.MetaItems.ELECTRIC_PUMP_EV;
import static gregtech.common.items.MetaItems.ELECTRIC_PUMP_HV;
import static gregtech.common.items.MetaItems.ELECTRIC_PUMP_IV;
import static gregtech.common.items.MetaItems.ELECTRIC_PUMP_LuV;
import static gregtech.common.items.MetaItems.EMITTER_HV;
import static gregtech.common.items.MetaItems.EMITTER_LV;
import static gregtech.common.items.MetaItems.FLUID_CELL_LARGE_ALUMINIUM;
import static gregtech.common.items.MetaItems.FLUID_CELL_LARGE_STAINLESS_STEEL;
import static gregtech.common.items.MetaItems.FLUID_CELL_LARGE_STEEL;
import static gregtech.common.items.MetaItems.FLUID_CELL_LARGE_TITANIUM;
import static gregtech.common.items.MetaItems.FLUID_CELL_LARGE_TUNGSTEN_STEEL;
import static gregtech.common.items.MetaItems.FLUID_FILTER;
import static gregtech.common.items.MetaItems.GELLED_TOLUENE;
import static gregtech.common.items.MetaItems.ITEM_FILTER;
import static gregtech.common.items.MetaItems.ORE_DICTIONARY_FILTER;
import static gregtech.common.items.MetaItems.PLANT_BALL;
import static gregtech.common.items.MetaItems.SEMIFLUID_JETPACK;
import static gregtech.common.items.MetaItems.SENSOR_HV;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDERS;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDER_BLOCK;
import static gregtech.common.items.MetaItems.SHAPE_EXTRUDER_INGOT;
import static gregtech.common.items.MetaItems.SHAPE_MOLDS;
import static gregtech.common.items.MetaItems.SHAPE_MOLD_BALL;
import static gregtech.common.items.MetaItems.SMART_FILTER;
import static gregtech.common.items.MetaItems.SPRAY_CAN_DYES;
import static gregtech.common.items.MetaItems.SPRAY_EMPTY;
import static gregtech.common.items.MetaItems.SPRAY_SOLVENT;
import static gregtech.common.items.MetaItems.STICKY_RESIN;
import static gregtech.common.items.MetaItems.TOOL_DATA_MODULE;
import static gregtech.common.items.MetaItems.TOOL_DATA_ORB;
import static gregtech.common.items.MetaItems.TOOL_DATA_STICK;
import static gregtech.common.items.MetaItems.WATERPROOF_SPRAY_CAN;
import static gregtech.common.metatileentities.MetaTileEntities.ALUMINIUM_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.ALUMINIUM_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.BRONZE_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.BRONZE_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.CHROME_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.COPPER_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.COPPER_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.DARMSTADTIUM_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.DARMSTADTIUM_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.DIAMOND_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.FLUID_EXPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.FLUID_IMPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.GOLD_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.GOLD_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.HUGE_STEAM_EXPORT_BUS;
import static gregtech.common.metatileentities.MetaTileEntities.HUGE_STEAM_EXPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.HUGE_STEAM_IMPORT_BUS;
import static gregtech.common.metatileentities.MetaTileEntities.HUGE_STEAM_IMPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.IRIDIUM_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.IRON_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.IRON_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.ITEM_EXPORT_BUS;
import static gregtech.common.metatileentities.MetaTileEntities.ITEM_IMPORT_BUS;
import static gregtech.common.metatileentities.MetaTileEntities.LEAD_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.NAQUADAH_ALLOY_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.NAQUADAH_ALLOY_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.NEUTRONIUM_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.NEUTRONIUM_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.NONUPLE_EXPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.NONUPLE_IMPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.QUADRUPLE_EXPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.QUADRUPLE_IMPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.RHODIUM_PLATED_PALLADIUM_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.RHODIUM_PLATED_PALLADIUM_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.SILVER_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.SIXTEEN_EXPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.SIXTEEN_IMPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.STAINLESS_STEEL_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.STAINLESS_STEEL_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.STEAM_EXPORT_BUS;
import static gregtech.common.metatileentities.MetaTileEntities.STEAM_EXPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.STEAM_IMPORT_BUS;
import static gregtech.common.metatileentities.MetaTileEntities.STEAM_IMPORT_HATCH;
import static gregtech.common.metatileentities.MetaTileEntities.STEEL_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.STEEL_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.TITANIUM_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.TITANIUM_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.TUNGSTENSTEEL_CRATE;
import static gregtech.common.metatileentities.MetaTileEntities.TUNGSTENSTEEL_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.TUNGSTEN_DRUM;
import static gregtech.common.metatileentities.MetaTileEntities.WOODEN_CRATE;

public class MachineRecipeLoader {

    private static final MaterialStack[][] alloySmelterList = {
            { new MaterialStack(Materials.Copper, 3L), new MaterialStack(Materials.Tin, 1),
                    new MaterialStack(Materials.Bronze, 4L) },
            { new MaterialStack(Materials.Copper, 3L), new MaterialStack(Materials.Zinc, 1),
                    new MaterialStack(Materials.Brass, 4L) },
            { new MaterialStack(Materials.Copper, 1), new MaterialStack(Materials.Nickel, 1),
                    new MaterialStack(Materials.Cupronickel, 2L) },
            { new MaterialStack(Materials.Copper, 1), new MaterialStack(Materials.Redstone, 4L),
                    new MaterialStack(Materials.RedAlloy, 1) },
            { new MaterialStack(Materials.AnnealedCopper, 3L), new MaterialStack(Materials.Tin, 1),
                    new MaterialStack(Materials.Bronze, 4L) },
            { new MaterialStack(Materials.AnnealedCopper, 3L), new MaterialStack(Materials.Zinc, 1),
                    new MaterialStack(Materials.Brass, 4L) },
            { new MaterialStack(Materials.AnnealedCopper, 1), new MaterialStack(Materials.Nickel, 1),
                    new MaterialStack(Materials.Cupronickel, 2L) },
            { new MaterialStack(Materials.AnnealedCopper, 1), new MaterialStack(Materials.Redstone, 4L),
                    new MaterialStack(Materials.RedAlloy, 1) },
            { new MaterialStack(Materials.Iron, 1), new MaterialStack(Materials.Tin, 1),
                    new MaterialStack(Materials.TinAlloy, 2L) },
            { new MaterialStack(Materials.WroughtIron, 1), new MaterialStack(Materials.Tin, 1),
                    new MaterialStack(Materials.TinAlloy, 2L) },
            { new MaterialStack(Materials.Iron, 2L), new MaterialStack(Materials.Nickel, 1),
                    new MaterialStack(Materials.Invar, 3L) },
            { new MaterialStack(Materials.WroughtIron, 2L), new MaterialStack(Materials.Nickel, 1),
                    new MaterialStack(Materials.Invar, 3L) },
            { new MaterialStack(Materials.Lead, 4L), new MaterialStack(Materials.Antimony, 1),
                    new MaterialStack(Materials.BatteryAlloy, 5L) },
            { new MaterialStack(Materials.Gold, 1), new MaterialStack(Materials.Silver, 1),
                    new MaterialStack(Materials.Electrum, 2L) },
            { new MaterialStack(Materials.Magnesium, 1), new MaterialStack(Materials.Aluminium, 2L),
                    new MaterialStack(Materials.Magnalium, 3L) },
            { new MaterialStack(Materials.Silver, 1), new MaterialStack(Materials.Electrotine, 4),
                    new MaterialStack(Materials.BlueAlloy, 1) } };

    private MachineRecipeLoader() {}

    public static void init() {
        ChemistryRecipes.init();
        FuelRecipes.registerFuels();
        if (!Loader.isModLoaded(GTQT_TEST))
            AssemblyLineLoader.init();
        FusionLoader.init();
        UURecipes.init();
        AssemblerRecipeLoader.init();
        ComponentRecipes.register();
        MiscRecipeLoader.init();
        BatteryRecipes.init();
        DisposableBatteryRecipes.init();
        CircuitRecipes.init();
        ComputerRecipes.init();
        DecorationRecipes.init();
        WoodRecipeLoader.registerRecipes();

        registerDecompositionRecipes();
        registerBlastFurnaceRecipes();
        registerRoasterRecipes();
        registerAssemblerRecipes();
        registerAlloyRecipes();
        registerBendingCompressingRecipes();
        registerCokeOvenRecipes();
        registerFluidRecipes();
        registerMixingCrystallizationRecipes();
        registerPrimitiveBlastFurnaceRecipes();
        registerRecyclingRecipes();
        registerStoneBricksRecipes();
        registerNBTRemoval();
        ConvertHatchToHatch();
    }

    private static void registerBendingCompressingRecipes() {
        COMPRESSOR_RECIPES.recipeBuilder()
                .input(OrePrefix.dust, Materials.Fireclay)
                .outputs(MetaItems.COMPRESSED_FIRECLAY.getStackForm())
                .duration(80).EUt(4)
                .buildAndRegister();

        for (MetaItem<?>.MetaValueItem shapeMold : SHAPE_MOLDS) {
            FORMING_PRESS_RECIPES.recipeBuilder()
                    .duration(120).EUt(22)
                    .notConsumable(shapeMold.getStackForm())
                    .inputs(MetaItems.SHAPE_EMPTY.getStackForm())
                    .outputs(shapeMold.getStackForm())
                    .buildAndRegister();
        }

        for (MetaItem<?>.MetaValueItem shapeExtruder : SHAPE_EXTRUDERS) {
            if (shapeExtruder == null) continue;
            FORMING_PRESS_RECIPES.recipeBuilder()
                    .duration(120).EUt(22)
                    .notConsumable(shapeExtruder.getStackForm())
                    .inputs(MetaItems.SHAPE_EMPTY.getStackForm())
                    .outputs(shapeExtruder.getStackForm())
                    .buildAndRegister();
        }

        BENDER_RECIPES.recipeBuilder()
                .circuitMeta(4)
                .input(OrePrefix.plate, Materials.Steel, 4)
                .outputs(MetaItems.SHAPE_EMPTY.getStackForm())
                .duration(180).EUt(12)
                .buildAndRegister();

        BENDER_RECIPES.recipeBuilder()
                .circuitMeta(12)
                .input(OrePrefix.plate, Materials.Tin, 2)
                .outputs(MetaItems.FLUID_CELL.getStackForm())
                .duration(200).EUt(VA[ULV])
                .buildAndRegister();

        BENDER_RECIPES.recipeBuilder()
                .circuitMeta(12)
                .input(OrePrefix.plate, Materials.Steel)
                .outputs(MetaItems.FLUID_CELL.getStackForm())
                .duration(100).EUt(VA[ULV])
                .buildAndRegister();

        BENDER_RECIPES.recipeBuilder()
                .circuitMeta(12)
                .input(OrePrefix.plate, Polytetrafluoroethylene)
                .outputs(MetaItems.FLUID_CELL.getStackForm(4))
                .duration(100).EUt(VA[ULV])
                .buildAndRegister();

        BENDER_RECIPES.recipeBuilder()
                .circuitMeta(12)
                .input(OrePrefix.plate, Polybenzimidazole)
                .outputs(MetaItems.FLUID_CELL.getStackForm(16))
                .duration(100).EUt(VA[ULV])
                .buildAndRegister();

        EXTRUDER_RECIPES.recipeBuilder()
                .input(OrePrefix.ingot, Materials.Tin, 2)
                .notConsumable(MetaItems.SHAPE_EXTRUDER_CELL)
                .outputs(MetaItems.FLUID_CELL.getStackForm())
                .duration(128).EUt(VA[LV])
                .buildAndRegister();

        EXTRUDER_RECIPES.recipeBuilder()
                .input(OrePrefix.ingot, Materials.Steel)
                .notConsumable(MetaItems.SHAPE_EXTRUDER_CELL)
                .outputs(MetaItems.FLUID_CELL.getStackForm())
                .duration(128).EUt(VA[LV])
                .buildAndRegister();

        EXTRUDER_RECIPES.recipeBuilder()
                .input(OrePrefix.ingot, Polytetrafluoroethylene)
                .notConsumable(MetaItems.SHAPE_EXTRUDER_CELL)
                .outputs(MetaItems.FLUID_CELL.getStackForm(4))
                .duration(128).EUt(VA[LV])
                .buildAndRegister();

        EXTRUDER_RECIPES.recipeBuilder()
                .input(OrePrefix.ingot, Polybenzimidazole)
                .notConsumable(MetaItems.SHAPE_EXTRUDER_CELL)
                .outputs(MetaItems.FLUID_CELL.getStackForm(16))
                .duration(128).EUt(VA[LV])
                .buildAndRegister();

        EXTRUDER_RECIPES.recipeBuilder()
                .input(OrePrefix.dust, Glass)
                .notConsumable(MetaItems.SHAPE_EXTRUDER_CELL)
                .outputs(MetaItems.FLUID_CELL_GLASS_VIAL.getStackForm(4))
                .duration(128).EUt(VA[LV])
                .buildAndRegister();

        COMPRESSOR_RECIPES.recipeBuilder()
                .input(OrePrefix.dust, Materials.NetherQuartz)
                .output(OrePrefix.plate, Materials.NetherQuartz)
                .duration(400).EUt(2).buildAndRegister();

        COMPRESSOR_RECIPES.recipeBuilder()
                .input(OrePrefix.dust, Materials.CertusQuartz)
                .output(OrePrefix.plate, Materials.CertusQuartz)
                .duration(400).EUt(2).buildAndRegister();

        COMPRESSOR_RECIPES.recipeBuilder()
                .input(OrePrefix.dust, Materials.Quartzite)
                .output(OrePrefix.plate, Materials.Quartzite)
                .duration(400).EUt(2).buildAndRegister();

        COMPRESSOR_RECIPES.recipeBuilder()
                .input(COKE_OVEN_BRICK, 4)
                .outputs(MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.COKE_BRICKS))
                .duration(300).EUt(2).buildAndRegister();
    }

    public static void PrimitiveBlastFurnaceBuilder(Object fuel, Material dustType, double time) {
        int ingotDuration = MachineRecipeHelper.computePbfDuration(MachineRecipeHelper.PBF_INGOT_BASE_DURATION, time);
        int blockDuration = MachineRecipeHelper.computePbfDuration(MachineRecipeHelper.PBF_BLOCK_BASE_DURATION, time);
        if (fuel instanceof Material materialFuel) {
            if (materialFuel.hasProperty(PropertyKey.DUST)) {
                PRIMITIVE_BLAST_FURNACE_RECIPES.recipeBuilder()
                        .input(ingot, WroughtIron)
                        .input(dust, materialFuel, 2)
                        .output(ingot, Steel)
                        .output(dustTiny, dustType, 2)
                        .duration(ingotDuration)
                        .buildAndRegister();
            }
            if (materialFuel.hasProperty(PropertyKey.GEM)) {
                PRIMITIVE_BLAST_FURNACE_RECIPES.recipeBuilder()
                        .input(ingot, WroughtIron)
                        .input(gem, materialFuel, 2)
                        .output(ingot, Steel)
                        .output(dustTiny, dustType, 2)
                        .duration(ingotDuration)
                        .buildAndRegister();
            }
            PRIMITIVE_BLAST_FURNACE_RECIPES.recipeBuilder()
                    .input(block, WroughtIron)
                    .input(block, materialFuel)
                    .output(block, Steel)
                    .output(dust, dustType)
                    .duration(blockDuration)
                    .buildAndRegister();
        }
        if (fuel instanceof ItemStack itemFuel) {
            PRIMITIVE_BLAST_FURNACE_RECIPES.recipeBuilder()
                    .input(ingot, WroughtIron)
                    .inputs(GTUtility.copy(2, itemFuel))
                    .output(ingot, Steel)
                    .output(dustTiny, dustType, 2)
                    .duration(ingotDuration)
                    .buildAndRegister();

            PRIMITIVE_BLAST_FURNACE_RECIPES.recipeBuilder()
                    .input(block, WroughtIron)
                    .inputs(GTUtility.copy(18, itemFuel))
                    .output(block, Steel)
                    .output(dust, dustType)
                    .duration(blockDuration).buildAndRegister();
        }
    }

    private static void registerPrimitiveBlastFurnaceRecipes() {
        PrimitiveBlastFurnaceBuilder(Coal, DarkAsh, 2);
        PrimitiveBlastFurnaceBuilder(Charcoal, DarkAsh, 1.25);
        PrimitiveBlastFurnaceBuilder(Coke, Ash, 1);
    }

    private static void registerCokeOvenRecipes() {
        COKE_OVEN_RECIPES.recipeBuilder().input(log, Wood).output(gem, Charcoal).fluidOutputs(Creosote.getFluid(250))
                .duration(900).buildAndRegister();
        COKE_OVEN_RECIPES.recipeBuilder().input(gem, Coal).output(gem, Coke).fluidOutputs(Creosote.getFluid(500))
                .duration(900).buildAndRegister();
        COKE_OVEN_RECIPES.recipeBuilder().input(block, Coal).output(block, Coke).fluidOutputs(Creosote.getFluid(4500))
                .duration(8100).buildAndRegister();
    }

    private static void registerStoneBricksRecipes() {
        // normal variant -> cobble variant
        EnumMap<StoneVariant, List<ItemStack>> variantListMap = new EnumMap<>(StoneVariant.class);
        for (StoneVariant shape : StoneVariant.values()) {
            StoneVariantBlock block = MetaBlocks.STONE_BLOCKS.get(shape);
            variantListMap.put(shape,
                    Arrays.stream(StoneVariantBlock.StoneType.values())
                            .map(block::getItemVariant)
                            .collect(Collectors.toList()));
        }
        List<ItemStack> cobbles = variantListMap.get(StoneVariant.COBBLE);
        List<ItemStack> mossCobbles = variantListMap.get(StoneVariant.COBBLE_MOSSY);
        List<ItemStack> smooths = variantListMap.get(StoneVariant.SMOOTH);
        List<ItemStack> polisheds = variantListMap.get(StoneVariant.POLISHED);
        List<ItemStack> bricks = variantListMap.get(StoneVariant.BRICKS);
        List<ItemStack> crackedBricks = variantListMap.get(StoneVariant.BRICKS_CRACKED);
        List<ItemStack> mossBricks = variantListMap.get(StoneVariant.BRICKS_MOSSY);
        List<ItemStack> chiseledBricks = variantListMap.get(StoneVariant.CHISELED);
        List<ItemStack> tiledBricks = variantListMap.get(StoneVariant.TILED);
        List<ItemStack> smallTiledBricks = variantListMap.get(StoneVariant.TILED_SMALL);
        List<ItemStack> windmillA = variantListMap.get(StoneVariant.WINDMILL_A);
        List<ItemStack> windmillB = variantListMap.get(StoneVariant.WINDMILL_B);
        List<ItemStack> squareBricks = variantListMap.get(StoneVariant.BRICKS_SQUARE);
        List<ItemStack> smallBricks = variantListMap.get(StoneVariant.BRICKS_SMALL);

        registerSmoothRecipe(cobbles, smooths);
        registerCobbleRecipe(smooths, cobbles);
        registerMossRecipe(cobbles, mossCobbles);
        registerSmoothRecipe(smooths, polisheds);
        registerBricksRecipe(polisheds, bricks, MarkerMaterials.Color.LightBlue);
        registerCobbleRecipe(bricks, crackedBricks);
        registerMossRecipe(bricks, mossBricks);
        registerBricksRecipe(polisheds, chiseledBricks, MarkerMaterials.Color.White);
        registerBricksRecipe(polisheds, tiledBricks, MarkerMaterials.Color.Red);
        registerBricksRecipe(tiledBricks, smallTiledBricks, MarkerMaterials.Color.Red);
        registerBricksRecipe(polisheds, windmillA, MarkerMaterials.Color.Blue);
        registerBricksRecipe(polisheds, windmillB, MarkerMaterials.Color.Yellow);
        registerBricksRecipe(polisheds, squareBricks, MarkerMaterials.Color.Green);
        registerBricksRecipe(polisheds, smallBricks, MarkerMaterials.Color.Pink);

        for (int i = 0; i < smooths.size(); i++) {
            EXTRUDER_RECIPES.recipeBuilder()
                    .inputs(smooths.get(i))
                    .notConsumable(SHAPE_EXTRUDER_INGOT.getStackForm())
                    .outputs(bricks.get(i))
                    .duration(24).EUt(8).buildAndRegister();
        }
    }

    private static void registerMixingCrystallizationRecipes() {
        RecipeMaps.AUTOCLAVE_RECIPES.recipeBuilder()
                .input(OrePrefix.dust, Materials.SiliconDioxide)
                .fluidInputs(Materials.DistilledWater.getFluid(250))
                .chancedOutput(OreDictUnifier.get(OrePrefix.gem, Materials.Quartzite), 1000, 1000)
                .duration(1200).EUt(24).buildAndRegister();

        RecipeMaps.MIXER_RECIPES.recipeBuilder()
                .input(OrePrefix.crushedPurified, Materials.Sphalerite)
                .input(OrePrefix.crushedPurified, Materials.Galena)
                .fluidInputs(Materials.SulfuricAcid.getFluid(4000))
                .fluidOutputs(Materials.IndiumConcentrate.getFluid(1000))
                .duration(60).EUt(150).buildAndRegister();

        if (!Loader.isModLoaded(GTQT_TEST)) {
            RecipeMaps.MIXER_RECIPES.recipeBuilder()
                    .input(dust, Coal)
                    .fluidInputs(Concrete.getFluid(L))
                    .outputs(MetaBlocks.ASPHALT.getItemVariant(BlockAsphalt.BlockType.ASPHALT))
                    .duration(60).EUt(16).buildAndRegister();

            RecipeMaps.MIXER_RECIPES.recipeBuilder()
                    .input(dust, Charcoal)
                    .fluidInputs(Concrete.getFluid(L))
                    .outputs(MetaBlocks.ASPHALT.getItemVariant(BlockAsphalt.BlockType.ASPHALT))
                    .duration(60).EUt(16).buildAndRegister();

            RecipeMaps.MIXER_RECIPES.recipeBuilder()
                    .input(dust, Carbon)
                    .fluidInputs(Concrete.getFluid(L))
                    .outputs(MetaBlocks.ASPHALT.getItemVariant(BlockAsphalt.BlockType.ASPHALT))
                    .duration(60).EUt(16).buildAndRegister();
        }
    }

    private static void registerAlloyRecipes() {
        for (MaterialStack[] stack : alloySmelterList) {
            int duration = MachineRecipeHelper.computeAlloySmelterDuration(stack[2].amount);
            if (stack[0].material.hasProperty(PropertyKey.INGOT)) {
                RecipeMaps.ALLOY_SMELTER_RECIPES.recipeBuilder()
                        .duration(duration).EUt(16)
                        .input(OrePrefix.ingot, stack[0].material, (int) stack[0].amount)
                        .input(OrePrefix.dust, stack[1].material, (int) stack[1].amount)
                        .outputs(OreDictUnifier.get(OrePrefix.ingot, stack[2].material, (int) stack[2].amount))
                        .buildAndRegister();
            }
            if (stack[1].material.hasProperty(PropertyKey.INGOT)) {
                RecipeMaps.ALLOY_SMELTER_RECIPES.recipeBuilder()
                        .duration(duration).EUt(16)
                        .input(OrePrefix.dust, stack[0].material, (int) stack[0].amount)
                        .input(OrePrefix.ingot, stack[1].material, (int) stack[1].amount)
                        .outputs(OreDictUnifier.get(OrePrefix.ingot, stack[2].material, (int) stack[2].amount))
                        .buildAndRegister();
            }
            if (stack[0].material.hasProperty(PropertyKey.INGOT) && stack[1].material.hasProperty(PropertyKey.INGOT)) {
                RecipeMaps.ALLOY_SMELTER_RECIPES.recipeBuilder()
                        .duration(duration).EUt(16)
                        .input(OrePrefix.ingot, stack[0].material, (int) stack[0].amount)
                        .input(OrePrefix.ingot, stack[1].material, (int) stack[1].amount)
                        .outputs(OreDictUnifier.get(OrePrefix.ingot, stack[2].material, (int) stack[2].amount))
                        .buildAndRegister();
            }
            RecipeMaps.ALLOY_SMELTER_RECIPES.recipeBuilder()
                    .duration(duration).EUt(16)
                    .input(OrePrefix.dust, stack[0].material, (int) stack[0].amount)
                    .input(OrePrefix.dust, stack[1].material, (int) stack[1].amount)
                    .outputs(OreDictUnifier.get(OrePrefix.ingot, stack[2].material, (int) stack[2].amount))
                    .buildAndRegister();
        }

        COMPRESSOR_RECIPES.recipeBuilder().inputs(MetaItems.CARBON_FIBERS.getStackForm(2))
                .outputs(MetaItems.CARBON_MESH.getStackForm()).duration(100).buildAndRegister();
        COMPRESSOR_RECIPES.recipeBuilder().inputs(MetaItems.CARBON_MESH.getStackForm())
                .outputs(MetaItems.CARBON_FIBER_PLATE.getStackForm()).buildAndRegister();

        ALLOY_SMELTER_RECIPES.recipeBuilder().duration(150).EUt(VA[ULV]).inputs(OreDictUnifier.get("sand"))
                .inputs(new ItemStack(Items.CLAY_BALL)).outputs(COKE_OVEN_BRICK.getStackForm(2)).buildAndRegister();
    }

    private static void registerAssemblerRecipes() {
        for (int i = 0; i < Materials.CHEMICAL_DYES.length; i++) {
            CANNER_RECIPES.recipeBuilder()
                    .inputs(MetaItems.SPRAY_EMPTY.getStackForm())
                    .fluidInputs(Materials.CHEMICAL_DYES[i].getFluid(GTValues.L * 4))
                    .outputs(SPRAY_CAN_DYES.get(EnumDyeColor.values()[i]).getStackForm())
                    .EUt(VA[ULV]).duration(200)
                    .buildAndRegister();

            EnumDyeColor color = EnumDyeColor.byMetadata(i);
            BlockLamp lamp = MetaBlocks.LAMPS.get(color);
            for (int lampMeta = 0; lampMeta < lamp.getItemMetadataStates(); lampMeta++) {
                ASSEMBLER_RECIPES.recipeBuilder()
                        .input(plate, Glass, 6)
                        .input(dust, Glowstone, 1)
                        .fluidInputs(Materials.CHEMICAL_DYES[i].getFluid(GTValues.L))
                        .outputs(new ItemStack(lamp, 6, lampMeta))
                        .circuitMeta(lampMeta + 1).EUt(VA[ULV]).duration(40)
                        .buildAndRegister();

                ASSEMBLER_RECIPES.recipeBuilder()
                        .input(lampGt, MarkerMaterials.Color.COLORS.get(color))
                        .outputs(new ItemStack(lamp, 1, lampMeta))
                        .circuitMeta(lampMeta + 1).EUt(VA[ULV]).duration(10)
                        .buildAndRegister();
            }
            lamp = MetaBlocks.BORDERLESS_LAMPS.get(color);
            for (int lampMeta = 0; lampMeta < lamp.getItemMetadataStates(); lampMeta++) {
                ASSEMBLER_RECIPES.recipeBuilder()
                        .input(plate, Glass, 6)
                        .input(dust, Glowstone, 1)
                        .fluidInputs(Materials.CHEMICAL_DYES[i].getFluid(GTValues.L))
                        .outputs(new ItemStack(lamp, 6, lampMeta))
                        .circuitMeta(lampMeta + 9).EUt(VA[ULV]).duration(40)
                        .buildAndRegister();

                ASSEMBLER_RECIPES.recipeBuilder()
                        .input(lampGt, MarkerMaterials.Color.COLORS.get(color))
                        .outputs(new ItemStack(lamp, 1, lampMeta))
                        .circuitMeta(lampMeta + 9).EUt(VA[ULV]).duration(10)
                        .buildAndRegister();
            }
        }

        CANNER_RECIPES.recipeBuilder()
                .input(SPRAY_EMPTY)
                .fluidInputs(Acetone.getFluid(1000))
                .output(SPRAY_SOLVENT)
                .EUt(VA[ULV]).duration(200)
                .buildAndRegister();

        CANNER_RECIPES.recipeBuilder()
                .input(SPRAY_EMPTY)
                .fluidInputs(WaterproofPaint.getFluid(L * 4))
                .output(WATERPROOF_SPRAY_CAN)
                .EUt(VA[ULV]).duration(32)
                .buildAndRegister();

        MIXER_RECIPES.recipeBuilder()
                .fluidInputs(PolyvinylAcetate.getFluid(1000))
                .fluidInputs(SiliconeRubber.getFluid(250))
                .input(dust, Polydimethylsiloxane)
                .fluidOutputs(WaterproofPaint.getFluid(1152))
                .EUt(30).duration(160)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(plate, Steel, 4)
                .input(foil, Polyethylene, 4)
                .input(wireGtSingle, Copper, 4)
                .input(springSmall, Copper, 4)
                .input(foil, Copper, 4)
                .fluidInputs(SolderingAlloy.getFluid(L / 4))
                .output(BATTERY_CASE)
                .EUt(30).duration(200)
                .buildAndRegister();

        Material material = Materials.Iron;

        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Items.IRON_DOOR))
                .input(OrePrefix.plate, material, 2)
                .outputs(MetaItems.COVER_SHUTTER.getStackForm(2))
                .EUt(16).duration(100)
                .buildAndRegister();

        if (!Loader.isModLoaded(Mods.Names.GTQT_CORE)) {
            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder()
                    .inputs(MetaItems.COVER_SHUTTER.getStackForm())
                    .input(OrePrefix.plate, Materials.Copper, 2)
                    .input(OrePrefix.springSmall, Materials.Steel, 2)
                    .circuitMeta(2)
                    .outputs(MetaItems.COVER_HEAT_REGULATOR.getStackForm())
                    .EUt(16).duration(100)
                    .buildAndRegister();
        }

        FluidStack solder = SolderingAlloy.getFluid(L / 2);

        ASSEMBLER_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Blocks.LEVER))
                .input(plate, material)
                .fluidInputs(solder)
                .outputs(MetaItems.COVER_MACHINE_CONTROLLER.getStackForm(1))
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(cableGtSingle, Copper, 4)
                .input(circuit, MarkerMaterials.Tier.LV)
                .input(plate, material)
                .fluidInputs(solder)
                .outputs(COVER_ENERGY_DETECTOR.getStackForm())
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(COVER_ENERGY_DETECTOR)
                .input(SENSOR_HV)
                .fluidInputs(solder)
                .output(COVER_ENERGY_DETECTOR_ADVANCED)
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Blocks.REDSTONE_TORCH))
                .input(plate, material)
                .fluidInputs(solder)
                .outputs(COVER_ACTIVITY_DETECTOR.getStackForm())
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(wireFine, Gold, 4)
                .input(circuit, MarkerMaterials.Tier.HV)
                .input(plate, Aluminium)
                .fluidInputs(solder)
                .outputs(COVER_ACTIVITY_DETECTOR_ADVANCED.getStackForm())
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE))
                .input(plate, material)
                .fluidInputs(solder)
                .outputs(COVER_FLUID_DETECTOR.getStackForm())
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE))
                .input(plate, material)
                .fluidInputs(solder)
                .outputs(COVER_ITEM_DETECTOR.getStackForm())
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(COVER_FLUID_DETECTOR)
                .input(SENSOR_HV)
                .fluidInputs(solder)
                .outputs(COVER_FLUID_DETECTOR_ADVANCED.getStackForm())
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(COVER_ITEM_DETECTOR)
                .input(SENSOR_HV)
                .fluidInputs(solder)
                .outputs(COVER_ITEM_DETECTOR_ADVANCED.getStackForm())
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(EMITTER_LV)
                .input(plate, Steel)
                .circuitMeta(1)
                .fluidInputs(solder)
                .outputs(COVER_MAINTENANCE_DETECTOR.getStackForm())
                .EUt(16).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(plate, Glass)
                .input(foil, Aluminium, 4)
                .input(circuit, MarkerMaterials.Tier.LV)
                .input(wireFine, Copper, 4)
                .outputs(COVER_SCREEN.getStackForm())
                .EUt(16).duration(50)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(ELECTRIC_PUMP_HV, 2)
                .inputs(new ItemStack(Items.CAULDRON))
                .input(circuit, MarkerMaterials.Tier.HV)
                .output(COVER_INFINITE_WATER_LV)
                .EUt(VA[HV]).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(ELECTRIC_PUMP_EV, 2)
                .inputs(new ItemStack(Items.CAULDRON))
                .input(circuit, MarkerMaterials.Tier.EV)
                .output(COVER_INFINITE_WATER_MV)
                .EUt(VA[EV]).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(ELECTRIC_PUMP_IV, 2)
                .inputs(new ItemStack(Items.CAULDRON))
                .input(circuit, MarkerMaterials.Tier.IV)
                .output(COVER_INFINITE_WATER_HV)
                .EUt(VA[IV]).duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(ELECTRIC_PUMP_LuV, 2)
                .inputs(new ItemStack(Items.CAULDRON))
                .input(circuit, MarkerMaterials.Tier.LuV)
                .output(COVER_INFINITE_WATER_EV)
                .EUt(VA[LuV]).duration(100)
                .buildAndRegister();

        // Voiding Covers
        ModHandler.addShapedRecipe(true, "cover_item_voiding", COVER_ITEM_VOIDING.getStackForm(), "SDS", "dPw", " E ",
                'S', new UnificationEntry(screw, Steel), 'D', COVER_ITEM_DETECTOR.getStackForm(), 'P',
                new UnificationEntry(pipeNormalItem, Brass), 'E', Items.ENDER_PEARL);

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(screw, Steel, 2)
                .inputs(COVER_ITEM_DETECTOR.getStackForm())
                .input(pipeNormalItem, Brass)
                .input(Items.ENDER_PEARL)
                .outputs(COVER_ITEM_VOIDING.getStackForm())
                .duration(100).EUt(VA[LV]).buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(COVER_ITEM_VOIDING)
                .input(circuit, MarkerMaterials.Tier.MV, 1)
                .outputs(COVER_ITEM_VOIDING_ADVANCED.getStackForm())
                .duration(100).EUt(VA[LV]).buildAndRegister();

        ModHandler.addShapedRecipe(true, "cover_fluid_voiding", COVER_FLUID_VOIDING.getStackForm(), "SDS", "dPw", " E ",
                'S', new UnificationEntry(screw, Steel), 'D', COVER_FLUID_DETECTOR.getStackForm(), 'P',
                new UnificationEntry(pipeNormalFluid, Bronze), 'E', Items.ENDER_PEARL);

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(screw, Steel, 2)
                .inputs(COVER_FLUID_DETECTOR.getStackForm())
                .input(pipeNormalFluid, Bronze)
                .input(Items.ENDER_PEARL)
                .outputs(COVER_FLUID_VOIDING.getStackForm())
                .duration(100).EUt(VA[LV]).buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(COVER_FLUID_VOIDING)
                .input(circuit, MarkerMaterials.Tier.MV, 1)
                .outputs(COVER_FLUID_VOIDING_ADVANCED.getStackForm())
                .duration(100).EUt(VA[LV]).buildAndRegister();

        // Air Vent
        ModHandler.addShapedRecipe(true, "air_vent", COVER_AIR_VENT.getStackForm(),
                "SPS", "SRS", "SwS",
                'R', new UnificationEntry(rotor, Steel),
                'S', new UnificationEntry(stick, Steel),
                'P', new UnificationEntry(pipeSmallFluid, Bronze));

        // Drain
        ModHandler.addShapedRecipe(true, "drain", COVER_DRAIN.getStackForm(),
                "SSS", "BPB", "SSS",
                'B', new ItemStack(Blocks.IRON_BARS),
                'P', new UnificationEntry(pipeSmallFluid, Bronze),
                'S', new UnificationEntry(stick, Iron));

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(plate, EnderPearl, 9)
                .input(plateDouble, StainlessSteel)
                .input(SENSOR_HV)
                .input(EMITTER_HV)
                .input(ELECTRIC_PUMP_HV)
                .fluidInputs(Polyethylene.getFluid(L * 2))
                .output(COVER_ENDER_FLUID_LINK)
                .EUt(VA[HV]).duration(320)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(plate, EnderPearl, 9)
                .input(plateDouble, StainlessSteel)
                .input(SENSOR_HV)
                .input(EMITTER_HV)
                .input(CONVEYOR_MODULE_HV)
                .fluidInputs(Polyethylene.getFluid(L * 2))
                .output(COVER_ENDER_ITEM_LINK)
                .EUt(VA[HV]).duration(320)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(OreDictNames.chestWood.toString())
                .input(ELECTRIC_PISTON_LV)
                .input(plate, Steel)
                .fluidInputs(SolderingAlloy.getFluid(72))
                .output(COVER_STORAGE)
                .EUt(16)
                .duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(OreDictNames.chestWood.toString())
                .input(ELECTRIC_PISTON_MV)
                .input(plate, Aluminium)
                .fluidInputs(SolderingAlloy.getFluid(72))
                .output(COVER_STORAGE_MEDIUM)
                .EUt(16)
                .duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(OreDictNames.chestWood.toString())
                .input(ELECTRIC_PISTON_HV)
                .input(plate, StainlessSteel)
                .fluidInputs(SolderingAlloy.getFluid(72))
                .output(COVER_STORAGE_LARGE)
                .EUt(16)
                .duration(100)
                .buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(OreDictNames.chestWood.toString())
                .input(ELECTRIC_PISTON_EV)
                .input(plate, Titanium)
                .fluidInputs(SolderingAlloy.getFluid(72))
                .output(COVER_STORAGE_HUGE)
                .EUt(16)
                .duration(100)
                .buildAndRegister();

        if (!Loader.isModLoaded(GTQT_TEST) && !Loader.isModLoaded(GTQT_CORE)) {
            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[LV])
                    .input(OrePrefix.wireGtDouble, Materials.Cupronickel, 8)
                    .input(OrePrefix.foil, Materials.Bronze, 8).fluidInputs(Materials.TinAlloy.getFluid(GTValues.L))
                    .outputs(MetaBlocks.WIRE_COIL.getItemVariant(CoilType.CUPRONICKEL))
                    .duration(200)
                    .buildAndRegister();

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[MV])
                    .input(OrePrefix.wireGtDouble, Materials.Kanthal, 8)
                    .input(OrePrefix.foil, Materials.Aluminium, 8)
                    .fluidInputs(Materials.Copper.getFluid(GTValues.L))
                    .outputs(MetaBlocks.WIRE_COIL.getItemVariant(CoilType.KANTHAL))
                    .duration(300)
                    .buildAndRegister();

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[HV])
                    .input(OrePrefix.wireGtDouble, Materials.Nichrome, 8)
                    .input(OrePrefix.foil, Materials.StainlessSteel, 8)
                    .fluidInputs(Materials.Aluminium.getFluid(GTValues.L))
                    .outputs(MetaBlocks.WIRE_COIL.getItemVariant(CoilType.NICHROME))
                    .duration(400)
                    .buildAndRegister();

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[EV])
                    .input(OrePrefix.wireGtDouble, Materials.RTMAlloy, 8)
                    .input(OrePrefix.foil, Materials.VanadiumSteel, 8)
                    .fluidInputs(Materials.Nichrome.getFluid(GTValues.L))
                    .outputs(MetaBlocks.WIRE_COIL.getItemVariant(CoilType.RTM_ALLOY))
                    .duration(500)
                    .buildAndRegister();

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[IV])
                    .input(OrePrefix.wireGtDouble, Materials.HSSG, 8)
                    .input(OrePrefix.foil, Materials.TungstenCarbide, 8)
                    .fluidInputs(Materials.Tungsten.getFluid(GTValues.L))
                    .outputs(MetaBlocks.WIRE_COIL.getItemVariant(CoilType.HSS_G))
                    .duration(600)
                    .buildAndRegister();

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[LuV])
                    .input(OrePrefix.wireGtDouble, Materials.Naquadah, 8)
                    .input(OrePrefix.foil, Materials.Osmium, 8)
                    .fluidInputs(Materials.TungstenSteel.getFluid(GTValues.L))
                    .outputs(MetaBlocks.WIRE_COIL.getItemVariant(CoilType.NAQUADAH))
                    .duration(700)
                    .buildAndRegister();

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[ZPM])
                    .input(OrePrefix.wireGtDouble, Materials.Trinium, 8)
                    .input(OrePrefix.foil, Materials.NaquadahEnriched, 8)
                    .fluidInputs(Materials.Naquadah.getFluid(GTValues.L))
                    .outputs(MetaBlocks.WIRE_COIL.getItemVariant(CoilType.TRINIUM))
                    .duration(800)
                    .buildAndRegister();

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[UV])
                    .input(OrePrefix.wireGtDouble, Materials.Tritanium, 8)
                    .input(OrePrefix.foil, Materials.Naquadria, 8).fluidInputs(Materials.Trinium.getFluid(GTValues.L))
                    .outputs(MetaBlocks.WIRE_COIL.getItemVariant(CoilType.TRITANIUM))
                    .duration(900)
                    .buildAndRegister();
        }

        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(OrePrefix.plate, Materials.Bronze, 6)
                .inputs(new ItemStack(Blocks.BRICK_BLOCK, 1)).circuitMeta(6)
                .outputs(METAL_CASING.getItemVariant(BRONZE_BRICKS, ConfigHolder.recipes.casingsPerCraft)).duration(50)
                .buildAndRegister();

        recipeUtility.registerCasingRecipes(Materials.Invar,
                MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.INVAR_HEATPROOF), 1);
        recipeUtility.registerCasingRecipes(Materials.Steel,
                MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.STEEL_SOLID), 1);
        recipeUtility.registerCasingRecipes(Materials.Aluminium,
                MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.ALUMINIUM_FROSTPROOF), 1);
        recipeUtility.registerCasingRecipes(Materials.StainlessSteel,
                MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.STAINLESS_CLEAN), 1);
        recipeUtility.registerCasingRecipes(Materials.Titanium,
                MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.TITANIUM_STABLE), 1);
        recipeUtility.registerCasingRecipes(Materials.TungstenSteel,
                MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.TUNGSTENSTEEL_ROBUST), 1);
        recipeUtility.registerCasingRecipes(Materials.HSSE,
                MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.HSSE_STURDY), 1);
        recipeUtility.registerCasingRecipes(Materials.Palladium, Materials.Iridium,
                MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.PALLADIUM_SUBSTATION), 1);

        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(16)
                .inputs(MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.STEEL_SOLID))
                .fluidInputs(Materials.Polytetrafluoroethylene.getFluid(216)).circuitMeta(6)
                .outputs(MetaBlocks.METAL_CASING.getItemVariant(MetalCasingType.PTFE_INERT_CASING)).duration(50)
                .buildAndRegister();

        if (!Loader.isModLoaded(GTQT_TEST)) {
            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[LuV])
                    .input(OrePrefix.wireGtDouble, Materials.IndiumTinBariumTitaniumCuprate, 32)
                    .input(OrePrefix.foil, Materials.NiobiumTitanium, 32)
                    .fluidInputs(Materials.Trinium.getFluid(GTValues.L * 24))
                    .outputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.SUPERCONDUCTOR_COIL))
                    .duration(100).buildAndRegister();
            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[ZPM])
                    .input(OrePrefix.wireGtDouble, Materials.UraniumRhodiumDinaquadide, 16)
                    .input(OrePrefix.foil, Materials.NiobiumTitanium, 16)
                    .fluidInputs(Materials.Trinium.getFluid(GTValues.L * 16))
                    .outputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.SUPERCONDUCTOR_COIL))
                    .duration(100).buildAndRegister();
            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[UV])
                    .input(OrePrefix.wireGtDouble, Materials.EnrichedNaquadahTriniumEuropiumDuranide, 8)
                    .input(OrePrefix.foil, Materials.NiobiumTitanium, 8)
                    .fluidInputs(Materials.Trinium.getFluid(GTValues.L * 8))
                    .outputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.SUPERCONDUCTOR_COIL))
                    .duration(100).buildAndRegister();
            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[UV])
                    .input(OrePrefix.wireGtDouble, Materials.RutheniumTriniumAmericiumNeutronate, 4)
                    .input(OrePrefix.foil, Materials.NiobiumTitanium, 4)
                    .fluidInputs(Materials.Trinium.getFluid(GTValues.L * 4))
                    .outputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.SUPERCONDUCTOR_COIL))
                    .duration(200).buildAndRegister();

            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[ZPM])
                    .inputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.SUPERCONDUCTOR_COIL))
                    .inputs(MetaItems.FIELD_GENERATOR_IV.getStackForm(2))
                    .inputs(MetaItems.ELECTRIC_PUMP_IV.getStackForm())
                    .inputs(MetaItems.NEUTRON_REFLECTOR.getStackForm(2))
                    .input(OrePrefix.circuit, MarkerMaterials.Tier.LuV, 4)
                    .input(OrePrefix.pipeSmallFluid, Materials.Naquadah, 4)
                    .input(OrePrefix.plate, Materials.Europium, 4)
                    .fluidInputs(Materials.VanadiumGallium.getFluid(GTValues.L * 4))
                    .outputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.FUSION_COIL))
                    .duration(100).cleanroom(CleanroomType.CLEANROOM).buildAndRegister();
        }
        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[LuV])
                .inputs(MetaBlocks.TRANSPARENT_CASING.getItemVariant(BlockGlassCasing.CasingType.LAMINATED_GLASS))
                .input(OrePrefix.plate, Materials.Naquadah, 4).inputs(MetaItems.NEUTRON_REFLECTOR.getStackForm(4))
                .outputs(MetaBlocks.TRANSPARENT_CASING.getItemVariant(BlockGlassCasing.CasingType.FUSION_GLASS,
                        ConfigHolder.recipes.casingsPerCraft))
                .fluidInputs(Materials.Polybenzimidazole.getFluid(GTValues.L)).duration(50)
                .cleanroom(CleanroomType.CLEANROOM).buildAndRegister();

        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[LuV])
                .inputs(MetaBlocks.MACHINE_CASING.getItemVariant(MachineCasingType.LuV))
                .inputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.SUPERCONDUCTOR_COIL))
                .inputs(MetaItems.NEUTRON_REFLECTOR.getStackForm()).inputs(MetaItems.ELECTRIC_PUMP_LuV.getStackForm())
                .input(OrePrefix.plate, Materials.TungstenSteel, 6)
                .fluidInputs(Materials.Polybenzimidazole.getFluid(GTValues.L))
                .outputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.FUSION_CASING,
                        ConfigHolder.recipes.casingsPerCraft))
                .duration(100).cleanroom(CleanroomType.CLEANROOM).buildAndRegister();
        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[ZPM])
                .inputs(MetaBlocks.MACHINE_CASING.getItemVariant(MachineCasingType.ZPM))
                .inputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.FUSION_COIL))
                .inputs(MetaItems.VOLTAGE_COIL_ZPM.getStackForm(2)).inputs(MetaItems.FIELD_GENERATOR_LuV.getStackForm())
                .input(OrePrefix.plate, Materials.Europium, 6)
                .fluidInputs(Materials.Polybenzimidazole.getFluid(GTValues.L * 2))
                .outputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.FUSION_CASING_MK2,
                        ConfigHolder.recipes.casingsPerCraft))
                .duration(100).cleanroom(CleanroomType.CLEANROOM).buildAndRegister();
        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[UV])
                .inputs(MetaBlocks.MACHINE_CASING.getItemVariant(MachineCasingType.UV))
                .inputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.FUSION_COIL))
                .inputs(MetaItems.VOLTAGE_COIL_UV.getStackForm(2)).inputs(MetaItems.FIELD_GENERATOR_ZPM.getStackForm())
                .input(OrePrefix.plate, Materials.Americium, 6)
                .fluidInputs(Materials.Polybenzimidazole.getFluid(GTValues.L * 4))
                .outputs(MetaBlocks.FUSION_CASING.getItemVariant(BlockFusionCasing.CasingType.FUSION_CASING_MK3,
                        ConfigHolder.recipes.casingsPerCraft))
                .duration(100).cleanroom(CleanroomType.CLEANROOM).buildAndRegister();

        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(48).input(OrePrefix.frameGt, Materials.Steel)
                .input(OrePrefix.plate, Materials.Polyethylene, 6).fluidInputs(Concrete.getFluid(L))
                .outputs(MetaBlocks.CLEANROOM_CASING.getItemVariant(BlockCleanroomCasing.CasingType.PLASCRETE,
                        ConfigHolder.recipes.casingsPerCraft))
                .duration(200).buildAndRegister();
        RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder().EUt(48).input(OrePrefix.frameGt, Materials.Steel)
                .input(OrePrefix.plate, Materials.Polyethylene, 6).fluidInputs(Glass.getFluid(L))
                .outputs(MetaBlocks.TRANSPARENT_CASING.getItemVariant(BlockGlassCasing.CasingType.CLEANROOM_GLASS,
                        ConfigHolder.recipes.casingsPerCraft))
                .duration(200).buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder().EUt(2).input(OreDictNames.chestWood.toString()).input(plate, Iron, 5)
                .outputs(new ItemStack(Blocks.HOPPER)).duration(800).circuitMeta(1).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(2).input(OreDictNames.chestWood.toString()).input(plate, WroughtIron, 5)
                .outputs(new ItemStack(Blocks.HOPPER)).duration(800).circuitMeta(1).buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(OrePrefix.plank, Wood, 4).input(screw, Iron, 4)
                .outputs(WOODEN_CRATE.getStackForm()).duration(100).circuitMeta(5).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(OrePrefix.plank, Copper, 4).input(screw, Copper, 4)
                .outputs(COPPER_CRATE.getStackForm()).duration(100).circuitMeta(5).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(OrePrefix.plank, Iron, 4).input(screw, Iron, 4)
                .outputs(IRON_CRATE.getStackForm()).duration(100).circuitMeta(5).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Bronze, 4).input(plate, Bronze, 4)
                .outputs(BRONZE_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Silver, 4).input(plate, Silver, 4)
                .outputs(SILVER_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Steel, 4).input(plate, Steel, 4)
                .outputs(STEEL_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Gold, 4).input(plate, Gold, 4)
                .outputs(GOLD_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Aluminium, 4).input(plate, Aluminium, 4)
                .outputs(ALUMINIUM_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Diamond, 4).input(plate, Diamond, 4)
                .outputs(DIAMOND_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, StainlessSteel, 4).input(plate, StainlessSteel, 4)
                .outputs(STAINLESS_STEEL_CRATE.getStackForm()).circuitMeta(1).duration(200).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Titanium, 4).input(plate, Titanium, 4)
                .outputs(TITANIUM_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, TungstenSteel, 4).input(plate, TungstenSteel, 4)
                .outputs(TUNGSTENSTEEL_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        //RHODIUM_PLATED_PALLADIUM_CRATE
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, RhodiumPlatedPalladium, 2)
                .input(plate, RhodiumPlatedPalladium, 4)
                .outputs(RHODIUM_PLATED_PALLADIUM_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        //NAQUADAH_ALLOY_CRATE
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, NaquadahAlloy, 2).input(plate, NaquadahAlloy, 4)
                .outputs(NAQUADAH_ALLOY_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        //DARMSTADTIUM_CRATE
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Darmstadtium, 2).input(plate, Darmstadtium, 4)
                .outputs(DARMSTADTIUM_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();
        //NEUTRONIUM_CRATE
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Neutronium, 2).input(plate, Neutronium, 4)
                .outputs(NEUTRONIUM_CRATE.getStackForm()).duration(200).circuitMeta(1).buildAndRegister();

        //Drum
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Bronze, 2).input(plate, Bronze, 4)
                .outputs(BRONZE_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Steel, 2).input(plate, Steel, 4)
                .outputs(STEEL_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Chrome, 2).input(plate, Chrome, 4)
                .outputs(CHROME_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Aluminium, 2).input(plate, Aluminium, 4)
                .outputs(ALUMINIUM_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, StainlessSteel, 2).input(plate, StainlessSteel, 4)
                .outputs(STAINLESS_STEEL_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Titanium, 2).input(plate, Titanium, 4)
                .outputs(TITANIUM_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Tungsten, 2).input(plate, Tungsten, 4)
                .outputs(TUNGSTEN_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, TungstenSteel, 2).input(plate, TungstenSteel, 4)
                .outputs(TUNGSTENSTEEL_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Iridium, 2).input(plate, Iridium, 4)
                .outputs(IRIDIUM_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Gold, 2).input(plate, Gold, 4)
                .outputs(GOLD_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Lead, 2).input(plate, Lead, 4)
                .outputs(LEAD_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Iron, 2).input(plate, Iron, 4)
                .outputs(IRON_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Copper, 2).input(plate, Copper, 4)
                .outputs(COPPER_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, RhodiumPlatedPalladium, 2)
                .input(plate, RhodiumPlatedPalladium, 4).outputs(RHODIUM_PLATED_PALLADIUM_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, NaquadahAlloy, 2)
                .input(plate, NaquadahAlloy, 4).outputs(NAQUADAH_ALLOY_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Darmstadtium, 2)
                .input(plate, Darmstadtium, 4).outputs(DARMSTADTIUM_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();
        //NEUTRONIUM_DRUM
        ASSEMBLER_RECIPES.recipeBuilder().EUt(16).input(stickLong, Neutronium, 2)
                .input(plate, Neutronium, 4).outputs(NEUTRONIUM_DRUM.getStackForm()).duration(200).circuitMeta(2).buildAndRegister();


        ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[LV]).input(foil, Polyethylene, 4).input(CARBON_MESH)
                .fluidInputs(Polyethylene.getFluid(288)).output(DUCT_TAPE).duration(100).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[LV]).input(foil, SiliconeRubber, 2).input(CARBON_MESH)
                .fluidInputs(Polyethylene.getFluid(288)).output(DUCT_TAPE, 2).duration(100).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[LV]).input(foil, Polycaprolactam, 2).input(CARBON_MESH)
                .fluidInputs(Polyethylene.getFluid(144)).output(DUCT_TAPE, 4).duration(100).buildAndRegister();
        ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[LV]).input(foil, Polybenzimidazole).input(CARBON_MESH)
                .fluidInputs(Polyethylene.getFluid(72)).output(DUCT_TAPE, 8).duration(100).buildAndRegister();

        ModHandler.addShapedRecipe("basic_tape", BASIC_TAPE.getStackForm(), " P ", "PSP", " P ", 'P',
                new UnificationEntry(plate, Paper), 'S', STICKY_RESIN.getStackForm());
        ASSEMBLER_RECIPES.recipeBuilder().EUt(VA[ULV]).input(plate, Paper, 2).input(STICKY_RESIN).output(BASIC_TAPE, 2)
                .duration(100).buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(plateDouble, Steel, 2)
                .input(ring, Bronze, 2)
                .output(FLUID_CELL_LARGE_STEEL)
                .duration(200).EUt(VA[LV]).buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(plateDouble, Aluminium, 2)
                .input(ring, Silver, 2)
                .output(FLUID_CELL_LARGE_ALUMINIUM)
                .duration(200).EUt(64).buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(plateDouble, StainlessSteel, 3)
                .input(ring, Electrum, 3)
                .output(FLUID_CELL_LARGE_STAINLESS_STEEL)
                .duration(200).EUt(VA[MV]).buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(plateDouble, Titanium, 3)
                .input(ring, RoseGold, 3)
                .output(FLUID_CELL_LARGE_TITANIUM)
                .duration(200).EUt(256).buildAndRegister();

        ASSEMBLER_RECIPES.recipeBuilder()
                .input(plateDouble, TungstenSteel, 4)
                .input(ring, Platinum, 4)
                .output(FLUID_CELL_LARGE_TUNGSTEN_STEEL)
                .duration(200).EUt(VA[HV]).buildAndRegister();
    }

    private static void registerBlastFurnaceRecipes() {
        // Steel
        // LV 阶段 需要锻铁+焦煤粉+氧气
        BLAST_RECIPES.recipeBuilder().duration(600).EUt(VA[MV])
                .input(ingot, Iron)
                .input(dust, Coke)
                .fluidInputs(Oxygen.getFluid(200))
                .output(ingot, Steel)
                .chancedOutput(dust, Ash, 1111, 0)
                .blastFurnaceTemp(1000)
                .buildAndRegister();

        BLAST_RECIPES.recipeBuilder().duration(480).EUt(VA[MV])
                .input(dust, Iron)
                .input(dust, Coke)
                .fluidInputs(Oxygen.getFluid(200))
                .output(ingot, Steel)
                .chancedOutput(dust, Ash, 1111, 0)
                .circuitMeta(2)
                .blastFurnaceTemp(1000)
                .buildAndRegister();

        BLAST_RECIPES.recipeBuilder().duration(360).EUt(VA[MV])
                .input(ingot, WroughtIron)
                .input(dust, Coke)
                .output(ingot, Steel)
                .fluidInputs(Oxygen.getFluid(200))
                .chancedOutput(dust, Ash, 1111, 0)
                .blastFurnaceTemp(1000)
                .buildAndRegister();

        BLAST_RECIPES.recipeBuilder().duration(120).EUt(VA[MV])
                .input(dust, WroughtIron)
                .input(dust, Coke)
                .fluidInputs(Oxygen.getFluid(200))
                .output(ingot, Steel)
                .chancedOutput(dust, Ash, 1111, 0)
                .circuitMeta(2)
                .blastFurnaceTemp(1000)
                .buildAndRegister();

        // EV 阶段 需要锻铁+碳粉
        BLAST_RECIPES.recipeBuilder().duration(250).EUt(VA[EV])
                .input(dust, Iron, 4)
                .input(dust, Carbon)
                .output(ingot, Steel, 4)
                .chancedOutput(dust, Ash, 1111, 0)
                .circuitMeta(1)
                .blastFurnaceTemp(2000)
                .buildAndRegister();

        BLAST_RECIPES.recipeBuilder().duration(50).EUt(VA[EV])
                .input(dust, WroughtIron, 4)
                .input(dust, Carbon)
                .output(ingot, Steel, 4)
                .chancedOutput(dust, Ash, 1111, 0)
                .circuitMeta(1)
                .blastFurnaceTemp(2000)
                .buildAndRegister();

        // Aluminium from aluminium oxide gems
        BLAST_RECIPES.recipeBuilder().duration(600).EUt(480).input(dust, Ruby).output(nugget, Aluminium, 3)
                .chancedOutput(dust, Ash, 1111, 0).blastFurnaceTemp(1200).buildAndRegister();
        BLAST_RECIPES.recipeBuilder().duration(640).EUt(480).input(gem, Ruby).output(nugget, Aluminium, 3)
                .chancedOutput(dust, Ash, 1111, 0).blastFurnaceTemp(1200).buildAndRegister();
        BLAST_RECIPES.recipeBuilder().duration(600).EUt(480).input(dust, GreenSapphire).output(nugget, Aluminium, 3)
                .chancedOutput(dust, Ash, 1111, 0).blastFurnaceTemp(1200).buildAndRegister();
        BLAST_RECIPES.recipeBuilder().duration(640).EUt(480).input(gem, GreenSapphire).output(nugget, Aluminium, 3)
                .chancedOutput(dust, Ash, 1111, 0).blastFurnaceTemp(1200).buildAndRegister();
        BLAST_RECIPES.recipeBuilder().duration(600).EUt(480).input(dust, Sapphire).output(nugget, Aluminium, 3)
                .blastFurnaceTemp(1200).buildAndRegister();
        BLAST_RECIPES.recipeBuilder().duration(560).EUt(480).input(gem, Sapphire).output(nugget, Aluminium, 3)
                .blastFurnaceTemp(1200).buildAndRegister();

        // Tempered Glass
        BLAST_RECIPES.recipeBuilder()
                .input(block, Glass)
                .fluidInputs(Oxygen.getFluid(100))
                .outputs(MetaBlocks.TRANSPARENT_CASING.getItemVariant(
                        BlockGlassCasing.CasingType.TEMPERED_GLASS))
                .blastFurnaceTemp(1000)
                .duration(200).EUt(VA[MV]).buildAndRegister();

        registerBlastFurnaceMetallurgyRecipes();
    }

    private static void registerBlastFurnaceMetallurgyRecipes() {
        createSulfurDioxideRecipe(Stibnite, AntimonyTrioxide, 1500);
        createSulfurDioxideRecipe(Sphalerite, Zincite, 1000);
        createSulfurDioxideRecipe(Pyrite, BandedIron, 2000);
        createSulfurDioxideRecipe(Pentlandite, Garnierite, 1000);

        BLAST_RECIPES.recipeBuilder().duration(120).EUt(VA[MV]).blastFurnaceTemp(1200)
                .input(dust, Tetrahedrite)
                .fluidInputs(Oxygen.getFluid(3000))
                .output(dust, CupricOxide)
                .output(dustTiny, AntimonyTrioxide, 3)
                .fluidOutputs(SulfurDioxide.getFluid(2000))
                .buildAndRegister();

        BLAST_RECIPES.recipeBuilder().duration(120).EUt(VA[MV]).blastFurnaceTemp(1200)
                .input(dust, Cobaltite)
                .fluidInputs(Oxygen.getFluid(3000))
                .output(dust, CobaltOxide)
                .output(dust, ArsenicTrioxide)
                .fluidOutputs(SulfurDioxide.getFluid(1000))
                .buildAndRegister();

        BLAST_RECIPES.recipeBuilder().duration(120).EUt(VA[MV]).blastFurnaceTemp(1200)
                .input(dust, Galena)
                .fluidInputs(Oxygen.getFluid(3000))
                .output(dust, Massicot)
                .output(nugget, Silver, 6)
                .fluidOutputs(SulfurDioxide.getFluid(1000))
                .buildAndRegister();

        BLAST_RECIPES.recipeBuilder().duration(120).EUt(VA[MV]).blastFurnaceTemp(1200)
                .input(dust, Chalcopyrite)
                .input(dust, SiliconDioxide)
                .fluidInputs(Oxygen.getFluid(3000))
                .output(dust, CupricOxide)
                .output(dust, Ferrosilite)
                .fluidOutputs(SulfurDioxide.getFluid(2000))
                .buildAndRegister();

        BLAST_RECIPES.recipeBuilder().duration(240).EUt(VA[MV]).blastFurnaceTemp(2273)
                .input(dust, SiliconDioxide, 3)
                .input(dust, Carbon, 2)
                .output(ingotHot, Silicon)
                .chancedOutput(dust, Ash, 1111, 0)
                .fluidOutputs(CarbonMonoxide.getFluid(2000))
                .buildAndRegister();
    }

    private static void createSulfurDioxideRecipe(Material inputMaterial, Material outputMaterial,
                                                  int sulfurDioxideAmount) {
        BLAST_RECIPES.recipeBuilder().duration(120).EUt(VA[MV]).blastFurnaceTemp(1200)
                .input(dust, inputMaterial)
                .fluidInputs(Oxygen.getFluid(3000))
                .output(dust, outputMaterial)
                .chancedOutput(dust, Ash, 1111, 0)
                .fluidOutputs(SulfurDioxide.getFluid(sulfurDioxideAmount))
                .buildAndRegister();
    }

    public static void registerRoasterRecipes() {
        ROASTER_RECIPES.recipeBuilder()
                .input(dust, Magnesite, 5)
                .output(dust, Magnesia, 2)
                .EUt(VA[ULV])
                .duration(4 * SECOND)
                .buildAndRegister();
    }

    private static void registerDecompositionRecipes() {
        if (!Loader.isModLoaded(GT_STEAM)) {
            EXTRACTOR_RECIPES.recipeBuilder()
                    .inputs(STICKY_RESIN.getStackForm())
                    .output(dust, RawRubber, 3)
                    .duration(150).EUt(2)
                    .buildAndRegister();

            EXTRACTOR_RECIPES.recipeBuilder().duration(300).EUt(2)
                    .inputs(new ItemStack(MetaBlocks.RUBBER_LEAVES, 16))
                    .output(dust, RawRubber)
                    .buildAndRegister();

            EXTRACTOR_RECIPES.recipeBuilder().duration(300).EUt(2)
                    .inputs(new ItemStack(MetaBlocks.RUBBER_LOG))
                    .output(dust, RawRubber)
                    .buildAndRegister();

            EXTRACTOR_RECIPES.recipeBuilder().duration(300).EUt(2)
                    .inputs(new ItemStack(MetaBlocks.RUBBER_SAPLING))
                    .output(dust, RawRubber)
                    .buildAndRegister();

            EXTRACTOR_RECIPES.recipeBuilder().duration(150).EUt(2)
                    .inputs(new ItemStack(Items.SLIME_BALL))
                    .output(dust, RawRubber, 2)
                    .buildAndRegister();
        }

        COMPRESSOR_RECIPES.recipeBuilder().duration(300).EUt(2).input("treeSapling", 8).output(PLANT_BALL)
                .buildAndRegister();
        COMPRESSOR_RECIPES.recipeBuilder().duration(300).EUt(2).inputs(new ItemStack(Items.WHEAT, 8)).output(PLANT_BALL)
                .buildAndRegister();
        COMPRESSOR_RECIPES.recipeBuilder().duration(300).EUt(2).inputs(new ItemStack(Items.POTATO, 8))
                .output(PLANT_BALL).buildAndRegister();
        COMPRESSOR_RECIPES.recipeBuilder().duration(300).EUt(2).inputs(new ItemStack(Items.CARROT, 8))
                .output(PLANT_BALL).buildAndRegister();
        COMPRESSOR_RECIPES.recipeBuilder().duration(300).EUt(2).inputs(new ItemStack(Blocks.CACTUS, 8))
                .output(PLANT_BALL).buildAndRegister();
        COMPRESSOR_RECIPES.recipeBuilder().duration(300).EUt(2).inputs(new ItemStack(Items.REEDS, 8)).output(PLANT_BALL)
                .buildAndRegister();
        COMPRESSOR_RECIPES.recipeBuilder().duration(300).EUt(2).inputs(new ItemStack(Blocks.BROWN_MUSHROOM, 8))
                .output(PLANT_BALL).buildAndRegister();
        COMPRESSOR_RECIPES.recipeBuilder().duration(300).EUt(2).inputs(new ItemStack(Blocks.RED_MUSHROOM, 8))
                .output(PLANT_BALL).buildAndRegister();
        COMPRESSOR_RECIPES.recipeBuilder().duration(300).EUt(2).inputs(new ItemStack(Items.BEETROOT, 8))
                .output(PLANT_BALL).buildAndRegister();
    }

    private static void registerRecyclingRecipes() {
        MACERATOR_RECIPES.recipeBuilder()
                .input(stone, Endstone)
                .output(dust, Endstone)
                .chancedOutput(dust, Stone, 130, 30)
                .buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .input(stone, Netherrack)
                .output(dust, Netherrack)
                .chancedOutput(nugget, Stone, 500, 120)
                .buildAndRegister();

        if (!OreDictionary.getOres("stoneSoapstone").isEmpty())
            MACERATOR_RECIPES.recipeBuilder()
                    .input(stone, Soapstone)
                    .output(dustImpure, Talc)
                    .chancedOutput(dust, Stone, 111, 30)
                    .buildAndRegister();

        if (!OreDictionary.getOres("stoneRedrock").isEmpty())
            MACERATOR_RECIPES.recipeBuilder()
                    .input(stone, Redrock)
                    .output(dust, Redrock)
                    .chancedOutput(dust, Stone, 1000, 380)
                    .buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .input(stone, Marble)
                .output(dust, Marble)
                .chancedOutput(dust, Stone, 1000, 380)
                .buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .input(stone, Basalt)
                .output(dust, Basalt)
                .chancedOutput(dust, Stone, 1000, 380)
                .buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .input(stone, GraniteBlack)
                .output(dust, GraniteBlack)
                .chancedOutput(dust, Stone, 100, 40)
                .buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .input(stone, GraniteRed)
                .output(dust, GraniteRed)
                .chancedOutput(dust, Stone, 10, 5)
                .buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .input(stone, Andesite)
                .output(dust, Andesite)
                .chancedOutput(dust, Stone, 10, 5)
                .buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .input(stone, Diorite)
                .output(dust, Diorite)
                .chancedOutput(dust, Stone, 10, 5)
                .buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .input(stone, Granite)
                .output(dust, Granite)
                .chancedOutput(dust, Stone, 10, 5)
                .buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Items.PORKCHOP))
                .output(dust, Meat)
                .chancedOutput(dust, Meat, 5000, 0)
                .output(dustTiny, Bone)
                .duration(102).buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Items.FISH, 1, GTValues.W))
                .output(dust, Meat)
                .chancedOutput(dust, Meat, 5000, 0)
                .output(dustTiny, Bone)
                .duration(102).buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Items.CHICKEN))
                .output(dust, Meat)
                .output(dustTiny, Bone)
                .duration(102).buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Items.BEEF))
                .output(dust, Meat)
                .chancedOutput(dust, Meat, 5000, 0)
                .output(dustTiny, Bone)
                .duration(102).buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Items.RABBIT))
                .output(dust, Meat)
                .chancedOutput(dust, Meat, 5000, 0)
                .output(dustTiny, Bone)
                .duration(102).buildAndRegister();

        MACERATOR_RECIPES.recipeBuilder()
                .inputs(new ItemStack(Items.MUTTON))
                .output(dust, Meat)
                .output(dustTiny, Bone)
                .duration(102).buildAndRegister();
    }

    private static void registerFluidRecipes() {
        FLUID_HEATER_RECIPES.recipeBuilder().duration(32).EUt(4)
                .fluidInputs(Ice.getFluid(L))
                .circuitMeta(1)
                .fluidOutputs(Water.getFluid(L)).buildAndRegister();

        FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                .fluidInputs(Toluene.getFluid(100))
                .notConsumable(SHAPE_MOLD_BALL)
                .output(GELLED_TOLUENE)
                .duration(100).EUt(16).buildAndRegister();

        for (int i = 0; i < Materials.CHEMICAL_DYES.length; i++) {
            FLUID_SOLIDFICATION_RECIPES.recipeBuilder()
                    .fluidInputs(Materials.CHEMICAL_DYES[i].getFluid(GTValues.L / 2))
                    .notConsumable(MetaItems.SHAPE_MOLD_BALL.getStackForm())
                    .outputs(MetaItems.DYE_ONLY_ITEMS[i].getStackForm())
                    .duration(100).EUt(16).buildAndRegister();
        }

        //蒸汽废气
        BATH_CONDENSER_RECIPES.recipeBuilder()
                .fluidInputs(SteamExhaust.getFluid(1200))
                .fluidOutputs(Water.getFluid(6))
                .duration(10)
                .EUt(VA[ULV])
                .buildAndRegister();

        FLUID_HEATER_RECIPES.recipeBuilder()
                .duration(30)
                .EUt(VA[ULV])
                .fluidInputs(Water.getFluid(6))
                .circuitMeta(1)
                .fluidOutputs(SteamExhaust.getFluid(1200))
                .buildAndRegister();

        FLUID_HEATER_RECIPES.recipeBuilder()
                .duration(30)
                .EUt(VA[ULV])
                .fluidInputs(DistilledWater.getFluid(6))
                .circuitMeta(1)
                .fluidOutputs(SteamExhaust.getFluid(1200))
                .buildAndRegister();

        //蒸汽
        BATH_CONDENSER_RECIPES.recipeBuilder()
                .fluidInputs(Steam.getFluid(960))
                .fluidOutputs(Water.getFluid(6))
                .duration(10)
                .EUt(VA[LV])
                .buildAndRegister();

        FLUID_HEATER_RECIPES.recipeBuilder()
                .duration(30)
                .EUt(VA[LV])
                .fluidInputs(Water.getFluid(6))
                .circuitMeta(2)
                .fluidOutputs(Steam.getFluid(960))
                .buildAndRegister();

        FLUID_HEATER_RECIPES.recipeBuilder()
                .duration(30)
                .EUt(VA[LV])
                .fluidInputs(DistilledWater.getFluid(6))
                .circuitMeta(2)
                .fluidOutputs(Steam.getFluid(960))
                .buildAndRegister();

        //高压蒸汽
        BATH_CONDENSER_RECIPES.recipeBuilder()
                .fluidInputs(HighPressureSteam.getFluid(480))
                .fluidOutputs(Water.getFluid(6))
                .duration(10)
                .EUt(VA[MV])
                .buildAndRegister();

        FLUID_HEATER_RECIPES.recipeBuilder()
                .duration(30)
                .EUt(VA[EV])
                .fluidInputs(Water.getFluid(6))
                .circuitMeta(3)
                .fluidOutputs(HighPressureSteam.getFluid(480))
                .buildAndRegister();

        FLUID_HEATER_RECIPES.recipeBuilder()
                .duration(30)
                .EUt(VA[EV])
                .fluidInputs(DistilledWater.getFluid(6))
                .circuitMeta(3)
                .fluidOutputs(HighPressureSteam.getFluid(480))
                .buildAndRegister();

        //超临界蒸汽
        BATH_CONDENSER_RECIPES.recipeBuilder()
                .fluidInputs(SupercriticalSteam.getFluid(240))
                .fluidOutputs(Water.getFluid(6))
                .duration(10)
                .EUt(VA[HV])
                .buildAndRegister();

        FLUID_HEATER_RECIPES.recipeBuilder()
                .duration(30)
                .EUt(VA[LuV])
                .fluidInputs(Water.getFluid(6))
                .circuitMeta(4)
                .fluidOutputs(SupercriticalSteam.getFluid(240))
                .buildAndRegister();

        FLUID_HEATER_RECIPES.recipeBuilder()
                .duration(30)
                .EUt(VA[LuV])
                .fluidInputs(DistilledWater.getFluid(6))
                .circuitMeta(4)
                .fluidOutputs(SupercriticalSteam.getFluid(240))
                .buildAndRegister();
    }

    public static void registerSmoothRecipe(List<ItemStack> roughStack, List<ItemStack> smoothStack) {
        int count = MachineRecipeHelper.computePairedListSize(roughStack.size(), smoothStack.size());
        for (int i = 0; i < count; i++) {
            ModHandler.addSmeltingRecipe(roughStack.get(i), smoothStack.get(i), 0.1f);

            EXTRUDER_RECIPES.recipeBuilder()
                    .inputs(roughStack.get(i))
                    .notConsumable(SHAPE_EXTRUDER_BLOCK.getStackForm())
                    .outputs(smoothStack.get(i))
                    .duration(24).EUt(8).buildAndRegister();
        }
    }

    public static void registerCobbleRecipe(List<ItemStack> smoothStack, List<ItemStack> cobbleStack) {
        int count = MachineRecipeHelper.computePairedListSize(smoothStack.size(), cobbleStack.size());
        for (int i = 0; i < count; i++) {
            FORGE_HAMMER_RECIPES.recipeBuilder()
                    .inputs(smoothStack.get(i))
                    .outputs(cobbleStack.get(i))
                    .duration(12).EUt(4).buildAndRegister();
        }
    }

    public static void registerBricksRecipe(List<ItemStack> polishedStack, List<ItemStack> brickStack,
                                             MarkerMaterial color) {
        int count = MachineRecipeHelper.computePairedListSize(polishedStack.size(), brickStack.size());
        for (int i = 0; i < count; i++) {
            LASER_ENGRAVER_RECIPES.recipeBuilder()
                    .inputs(polishedStack.get(i))
                    .notConsumable(craftingLens, color)
                    .outputs(brickStack.get(i))
                    .duration(50).EUt(16).buildAndRegister();
        }
    }

    public static void registerMossRecipe(List<ItemStack> regularStack, List<ItemStack> mossStack) {
        int count = MachineRecipeHelper.computePairedListSize(regularStack.size(), mossStack.size());
        for (int i = 0; i < count; i++) {
            CHEMICAL_BATH_RECIPES.recipeBuilder()
                    .inputs(regularStack.get(i))
                    .fluidInputs(Water.getFluid(100))
                    .outputs(mossStack.get(i))
                    .duration(50).EUt(16).buildAndRegister();
        }
    }

    private static void registerNBTRemoval() {
        for (MetaTileEntityQuantumChest chest : MetaTileEntities.QUANTUM_CHEST)
            if (chest != null) {
                ModHandler.addShapelessNBTClearingRecipe("quantum_chest_nbt_" + chest.getTier() + chest.getMetaName(),
                        chest.getStackForm(), chest.getStackForm());
            }

        for (MetaTileEntityQuantumTank tank : MetaTileEntities.QUANTUM_TANK)
            if (tank != null) {
                ModHandler.addShapelessNBTClearingRecipe("quantum_tank_nbt_" + tank.getTier() + tank.getMetaName(),
                        tank.getStackForm(), tank.getStackForm());
            }

        // Drums
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_wood", MetaTileEntities.WOODEN_DRUM.getStackForm(),
                MetaTileEntities.WOODEN_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_bronze", MetaTileEntities.BRONZE_DRUM.getStackForm(),
                MetaTileEntities.BRONZE_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_steel", MetaTileEntities.STEEL_DRUM.getStackForm(),
                MetaTileEntities.STEEL_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_chrome", MetaTileEntities.CHROME_DRUM.getStackForm(),
                MetaTileEntities.CHROME_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_aluminium", MetaTileEntities.ALUMINIUM_DRUM.getStackForm(),
                MetaTileEntities.ALUMINIUM_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_stainless_steel",
                MetaTileEntities.STAINLESS_STEEL_DRUM.getStackForm(),
                MetaTileEntities.STAINLESS_STEEL_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_titanium", MetaTileEntities.TITANIUM_DRUM.getStackForm(),
                MetaTileEntities.TITANIUM_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_tungsten",
                MetaTileEntities.TUNGSTEN_DRUM.getStackForm(), MetaTileEntities.TUNGSTEN_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_tungstensteel",
                MetaTileEntities.TUNGSTENSTEEL_DRUM.getStackForm(), MetaTileEntities.TUNGSTENSTEEL_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_iridium",
                MetaTileEntities.IRIDIUM_DRUM.getStackForm(), MetaTileEntities.IRIDIUM_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_gold", MetaTileEntities.GOLD_DRUM.getStackForm(),
                MetaTileEntities.GOLD_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_lead", MetaTileEntities.LEAD_DRUM.getStackForm(),
                MetaTileEntities.LEAD_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_iron", MetaTileEntities.IRON_DRUM.getStackForm(),
                MetaTileEntities.IRON_DRUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_copper", MetaTileEntities.COPPER_DRUM.getStackForm(),
                MetaTileEntities.COPPER_DRUM.getStackForm());
        //RHODIUM_PLATED_PALLADIUM_DRUM
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_rhodium_plated_palladium",
                MetaTileEntities.RHODIUM_PLATED_PALLADIUM_DRUM.getStackForm(),
                MetaTileEntities.RHODIUM_PLATED_PALLADIUM_DRUM.getStackForm());
        //NAQUADAH_ALLOY_DRUM
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_naquadah_alloy",
                MetaTileEntities.NAQUADAH_ALLOY_DRUM.getStackForm(),
                MetaTileEntities.NAQUADAH_ALLOY_DRUM.getStackForm());
        //DARMSTADTIUM_DRUM
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_darmstadtium",
                MetaTileEntities.DARMSTADTIUM_DRUM.getStackForm(),
                MetaTileEntities.DARMSTADTIUM_DRUM.getStackForm());
        //NEUTRONIUM_DRUM
        ModHandler.addShapelessNBTClearingRecipe("drum_nbt_neutronium", MetaTileEntities.NEUTRONIUM_DRUM.getStackForm(),
                MetaTileEntities.NEUTRONIUM_DRUM.getStackForm());

        // Cells
        ModHandler.addShapedNBTClearingRecipe("cell_nbt_regular", MetaItems.FLUID_CELL.getStackForm(), " C", "  ", 'C',
                MetaItems.FLUID_CELL.getStackForm());
        ModHandler.addShapedNBTClearingRecipe("cell_nbt_universal", MetaItems.FLUID_CELL_UNIVERSAL.getStackForm(), " C",
                "  ", 'C', MetaItems.FLUID_CELL_UNIVERSAL.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("cell_nbt_steel", MetaItems.FLUID_CELL_LARGE_STEEL.getStackForm(),
                MetaItems.FLUID_CELL_LARGE_STEEL.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("cell_nbt_aluminium",
                MetaItems.FLUID_CELL_LARGE_ALUMINIUM.getStackForm(),
                MetaItems.FLUID_CELL_LARGE_ALUMINIUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("cell_nbt_stainless_steel",
                MetaItems.FLUID_CELL_LARGE_STAINLESS_STEEL.getStackForm(),
                MetaItems.FLUID_CELL_LARGE_STAINLESS_STEEL.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("cell_nbt_titanium",
                MetaItems.FLUID_CELL_LARGE_TITANIUM.getStackForm(), MetaItems.FLUID_CELL_LARGE_TITANIUM.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("cell_nbt_tungstensteel",
                MetaItems.FLUID_CELL_LARGE_TUNGSTEN_STEEL.getStackForm(),
                MetaItems.FLUID_CELL_LARGE_TUNGSTEN_STEEL.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("cell_vial_nbt", MetaItems.FLUID_CELL_GLASS_VIAL.getStackForm(),
                MetaItems.FLUID_CELL_GLASS_VIAL.getStackForm());

        // Data Items
        ModHandler.addShapelessNBTClearingRecipe("data_stick_nbt", TOOL_DATA_STICK.getStackForm(),
                TOOL_DATA_STICK.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("data_orb_nbt", TOOL_DATA_ORB.getStackForm(),
                TOOL_DATA_ORB.getStackForm());
        ModHandler.addShapelessNBTClearingRecipe("data_module_nbt", TOOL_DATA_MODULE.getStackForm(),
                TOOL_DATA_MODULE.getStackForm());

        // Filters
        ModHandler.addShapelessNBTClearingRecipe("clear_item_filter",
                ITEM_FILTER.getStackForm(), ITEM_FILTER);
        ModHandler.addShapelessNBTClearingRecipe("clear_fluid_filter",
                FLUID_FILTER.getStackForm(), FLUID_FILTER);
        ModHandler.addShapelessNBTClearingRecipe("clear_smart_filter",
                SMART_FILTER.getStackForm(), SMART_FILTER);
        ModHandler.addShapelessNBTClearingRecipe("clear_oredict_filter",
                ORE_DICTIONARY_FILTER.getStackForm(), ORE_DICTIONARY_FILTER);

        // Jetpacks
        ModHandler.addShapelessRecipe("fluid_jetpack_clear", SEMIFLUID_JETPACK.getStackForm(),
                SEMIFLUID_JETPACK.getStackForm());

        // ClipBoard
        ModHandler.addShapelessNBTClearingRecipe("clipboard_nbt", CLIPBOARD.getStackForm(), CLIPBOARD.getStackForm());
    }

    @FunctionalInterface
    interface HatchConversionRegistrar {

        void register(String recipeName, ItemStack output, ItemStack input);
    }

    static void registerHatchConversions(String prefix, MetaTileEntityMultiblockPart[] importHatches,
                                         MetaTileEntityMultiblockPart[] exportHatches,
                                         HatchConversionRegistrar registrar) {
        int count = Math.min(importHatches.length, exportHatches.length);
        for (int i = 0; i < count; i++) {
            if (importHatches[i] != null && exportHatches[i] != null) {
                registrar.register(prefix + "_output_to_input_" + importHatches[i].getTier(),
                        importHatches[i].getStackForm(), exportHatches[i].getStackForm());
                registrar.register(prefix + "_input_to_output_" + exportHatches[i].getTier(),
                        exportHatches[i].getStackForm(), importHatches[i].getStackForm());
            }
        }
    }

    static void registerMultiFluidHatchConversions(MetaTileEntityMultiblockPart[] quadrupleImport,
                                                   MetaTileEntityMultiblockPart[] quadrupleExport,
                                                   MetaTileEntityMultiblockPart[] nonupleImport,
                                                   MetaTileEntityMultiblockPart[] nonupleExport,
                                                   MetaTileEntityMultiblockPart[] sixteenImport,
                                                   MetaTileEntityMultiblockPart[] sixteenExport,
                                                   HatchConversionRegistrar registrar) {
        registerHatchConversions("quadruple_fluid_hatch", quadrupleImport, quadrupleExport, registrar);
        registerHatchConversions("nonuple_fluid_hatch", nonupleImport, nonupleExport, registrar);
        registerHatchConversions("sixteen_fluid_hatch", sixteenImport, sixteenExport, registrar);
    }

    private static void ConvertHatchToHatch() {
        HatchConversionRegistrar shapedRegistrar = (name, output, input) -> ModHandler.addShapedRecipe(
                name, output, "d", "B", 'B', input);
        registerHatchConversions("fluid_hatch", FLUID_IMPORT_HATCH, FLUID_EXPORT_HATCH, shapedRegistrar);
        // 巨型总线的IO互转已在 HatchHandlers 中处理 (2D数组)
        registerHatchConversions("item_bus", ITEM_IMPORT_BUS, ITEM_EXPORT_BUS, shapedRegistrar);
        registerMultiFluidHatchConversions(
                QUADRUPLE_IMPORT_HATCH, QUADRUPLE_EXPORT_HATCH,
                NONUPLE_IMPORT_HATCH, NONUPLE_EXPORT_HATCH,
                SIXTEEN_IMPORT_HATCH, SIXTEEN_EXPORT_HATCH,
                shapedRegistrar);

        if (STEAM_EXPORT_BUS != null && STEAM_IMPORT_BUS != null) {
            // Steam
            ModHandler.addShapedRecipe("steam_bus_output_to_input_" + STEAM_EXPORT_BUS.getTier(),
                    STEAM_EXPORT_BUS.getStackForm(),
                    "d", "B", 'B', STEAM_IMPORT_BUS.getStackForm());
            ModHandler.addShapedRecipe("steam_bus_input_to_output_" + STEAM_IMPORT_BUS.getTier(),
                    STEAM_IMPORT_BUS.getStackForm(),
                    "d", "B", 'B', STEAM_EXPORT_BUS.getStackForm());

            ModHandler.addShapedRecipe("huge_steam_bus_output_to_input_" + HUGE_STEAM_EXPORT_BUS.getTier(),
                    HUGE_STEAM_EXPORT_BUS.getStackForm(),
                    "d", "B", 'B', HUGE_STEAM_IMPORT_BUS.getStackForm());
            ModHandler.addShapedRecipe("huge_steam_bus_input_to_output_" + HUGE_STEAM_IMPORT_BUS.getTier(),
                    HUGE_STEAM_IMPORT_BUS.getStackForm(),
                    "d", "B", 'B', HUGE_STEAM_EXPORT_BUS.getStackForm());

            ModHandler.addShapedRecipe("steam_hatch_output_to_input_" + STEAM_EXPORT_HATCH.getTier(),
                    STEAM_EXPORT_HATCH.getStackForm(),
                    "d", "B", 'B', STEAM_IMPORT_HATCH.getStackForm());
            ModHandler.addShapedRecipe("steam_hatch_input_to_output_" + STEAM_IMPORT_HATCH.getTier(),
                    STEAM_IMPORT_HATCH.getStackForm(),
                    "d", "B", 'B', STEAM_EXPORT_HATCH.getStackForm());

            ModHandler.addShapedRecipe("huge_steam_hatch_output_to_input_" + HUGE_STEAM_EXPORT_HATCH.getTier(),
                    HUGE_STEAM_EXPORT_HATCH.getStackForm(),
                    "d", "B", 'B', HUGE_STEAM_IMPORT_HATCH.getStackForm());
            ModHandler.addShapedRecipe("huge_steam_hatch_input_to_output_" + HUGE_STEAM_IMPORT_HATCH.getTier(),
                    HUGE_STEAM_IMPORT_HATCH.getStackForm(),
                    "d", "B", 'B', HUGE_STEAM_EXPORT_HATCH.getStackForm());
        }
    }
}
