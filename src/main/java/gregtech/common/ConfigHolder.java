package gregtech.common;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;

import net.minecraftforge.common.config.Config;

@Config(modid = GTValues.MODID, name = GTValues.MODID + '/' + GTValues.MODID)
public class ConfigHolder {

    @Config.Comment("Config options for client-only features")
    @Config.Name("Client Options")
    public static ClientOptions client = new ClientOptions();

    @Config.Comment("Config options for Mod Compatibility")
    @Config.Name("Compatibility Options")
    @Config.RequiresMcRestart
    public static CompatibilityOptions compat = new CompatibilityOptions();

    @Config.Comment("Config options for GT Machines, Pipes, Cables, and Electric Items")
    @Config.Name("Machine Options")
    @Config.RequiresMcRestart
    public static MachineOptions machines = new MachineOptions();

    @Config.Comment("Config options for miscellaneous features")
    @Config.Name("Miscellaneous Options")
    @Config.RequiresMcRestart
    public static MiscOptions misc = new MiscOptions();

    @Config.Comment("Config Options for GregTech and Vanilla Recipes")
    @Config.Name("Recipe Options")
    @Config.RequiresMcRestart
    public static RecipeOptions recipes = new RecipeOptions();

    // TODO move to ToolsModule config
    @Config.Comment("Config options for Tools and Armor")
    @Config.Name("Tool and Armor Options")
    public static ToolOptions tools = new ToolOptions();

    @Config.Comment("Multiblock universal tool mover limits and safety options")
    @Config.Name("Multiblock Universal Tool Options")
    public static MultiblockToolOptions multiblockMover = new MultiblockToolOptions();

    @Config.Comment("Config options for World Generation features")
    @Config.Name("Worldgen Options")
    @Config.RequiresMcRestart
    public static WorldGenOptions worldgen = new WorldGenOptions();

    public static class MultiblockToolOptions {

        @Config.RangeInt(min = 1, max = 16384)
        public int maxBlocks = 4096;

        @Config.RangeInt(min = 1, max = 256)
        public int maxAxisLength = 64;

        @Config.RangeInt(min = 1, max = 1024)
        public int maxDistance = 128;

        @Config.Comment("Distance used when placing a mover preview while pointing at air")
        @Config.RangeInt(min = 1, max = 64)
        public int airTargetDistance = 8;

        @Config.RangeInt(min = 100, max = 72000)
        public int sessionTimeoutTicks = 1200;

        @Config.RangeInt(min = 1, max = 20)
        public int previewCollisionRefreshTicks = 5;

        public boolean enableEffects = true;
        public boolean enableBlockModelPreview = true;

        @Config.RangeInt(min = 0, max = 16384)
        public int maxModelPreviewBlocks = 4096;

        public boolean enableRotation = true;

        @Config.RangeInt(min = 0)
        public int rotationEnergyPerQuarterTurn = 250000;

        @Config.RangeInt(min = 0)
        public int baseEnergyCost = 100000;

        @Config.RangeInt(min = 0)
        public int energyPerBlock = 1000;

        @Config.RangeInt(min = 0)
        public int energyPerTileEntity = 5000;
    }

    //原版优化 Vanilla Optimize
    @Config.Comment("Config options for Vanilla Optimize")
    @Config.Name("Vanilla Optimize")
    public static VanillaOptimizeOptions vanillaOptimizeOptions = new VanillaOptimizeOptions();
    @Config.Comment("Config options applying to all GCYM Multiblocks")
    @Config.Name("Global Multiblock Options")
    public static GlobalMultiblocks globalMultiblocks = new GlobalMultiblocks();

    @Config.Comment("Config options for integrated nuclear features")
    @Config.Name("Nuclear Options")
    @Config.RequiresMcRestart
    public static NuclearOptions nuclear = new NuclearOptions();

    @Config.Comment("Miscellaneous options for integrated nuclear features")
    @Config.Name("Nuclear Misc Options")
    @Config.RequiresMcRestart
    public static NuclearMiscOptions nuclearMisc = new NuclearMiscOptions();

    public static class NuclearOptions {

        @Config.Comment({ "Nuclear max power multiplier for balancing purposes.", "Default: 0.1" })
        @Config.RangeDouble(min = 0, max = 10000)
        public double nuclearPowerMultiplier = 0.1;

        @Config.Comment({ "How much the power required to boil a coolant is divided by.", "Default: 14" })
        @Config.RangeDouble(min = 0.1, max = 1000)
        public double fissionCoolantDivisor = 14;

        @Config.Comment({
                "Fission coolant throughput and turbine output multiplier.",
                "Default: 40"
        })
        @Config.RangeDouble(min = 0.1, max = 10000)
        public double fissionPowerMultiplier = 40;

        @Config.Comment({
                "The level of detail used to analyze fission reactors.",
                "Higher values may cause more lag. Default: 100"
        })
        @Config.RangeDouble(min = 5, max = 10000)
        public double fissionReactorResolution = 100;

        @Config.Comment({
                "The number of neutron multiplication calculations.",
                "Higher values may cause more lag. Default: 6"
        })
        public int fissionReactorPowerIterations = 6;

        @Config.Comment({ "Nuclear coolant heat exchanger recipe efficiency multiplier.", "Default: 0.25" })
        @Config.RangeDouble(min = 0, max = 1000)
        public double heatExchangerEfficiencyMultiplier = 0.25;

        @Config.Comment({ "Whether to enable meltdowns and associated explosions.", "Default: true" })
        public boolean enableMeltdown = true;
    }

    public static class NuclearMiscOptions {
        @Config.Comment({ "Allow extended facing for fission reactors.", "Default: false" })
        public boolean allowExtendedFacingForFissionReactor = false;
    }

    public static class VanillaOptimizeOptions {
        @Config.Comment({"对林业的蝴蝶进行立即处死", })
        @Config.Name("林业蝴蝶处死优化")
        public boolean killButterflyEnable = false;
    }
    //难度模式
    @Config.Comment("Config options for Difficulty Mode")
    @Config.Name("Difficulty Mode")
    public static DifficultyModeOptions difficultyMode = new DifficultyModeOptions();

    public static class DifficultyModeOptions {
        @Config.Comment({"Whether or not to enable the Expert Mode",
            "0:简单模式，1:标准模式，2:困难模式"})
        @Config.Name("Expert Mode Enable")
        public int difficultyMode = 1;
    }

    public static class MachineOptions {
        //启用污染机制？
        @Config.Comment({ "Whether to enable Pollution.", "Default: true" })
        public boolean enablePollution = true;

        @Config.Comment({ "Whether insufficient energy supply should reset Machine recipe progress to zero.",
                "If true, progress will reset.", "If false, progress will decrease to zero with 2x speed",
                "Default: false" })
        public boolean recipeProgressLowEnergy = true;

        @Config.Comment({ "Whether the machine should destroy the current recipe when power supply is interrupted.",
                "If true, the current recipe will be immediately destroyed upon power loss.",
                "If false, the recipe progress will be preserved when power is interrupted.",
                "Default: false" })
        public boolean resetRecipeOnPowerLoss = true;

        @Config.Comment({
                "Whether to require a Wrench, Wirecutter, or other GregTech tools to break machines, casings, wires, and more.",
                "Default: false" })
        public boolean requireGTToolsForBlocks = true;

        @Config.Comment({ "Whether to enable the Maintenance Hatch, required for Multiblocks.", "Default: true" })
        public boolean enableMaintenance = true;

        @Config.Comment({ "Whether to enable High-Tier Solar Panels (IV-UV). They will not have recipes.",
                "Default: false" })
        public boolean enableHighTierSolars = true;

        @Config.Comment({
                "Whether to enable World Accelerators, which accelerate ticks for surrounding Tile Entities, Crops, etc.",
                "Default: true" })
        public boolean enableWorldAccelerators = true;

        @Config.Comment({ "List of TileEntities that the World Accelerator should not accelerate.",
                "GregTech TileEntities are always blocked.",
                "Entries must be in a fully qualified format. For example: appeng.tile.networking.TileController",
                "Default: none" })
        public String[] worldAcceleratorBlacklist = new String[0];

        @Config.Comment({ "Whether to use GT6-style pipe and cable connections, meaning they will not auto-connect " +
                "unless placed directly onto another pipe or cable.", "Default: true" })
        public boolean gt6StylePipesCables = true;

        @Config.Comment({ "Minimum distance between Long Distance Item Pipe Endpoints", "Default: 50" })
        public int ldItemPipeMinDistance = 50;

        @Config.Comment({ "Minimum distance betweeb Long Distance Fluid Pipe Endpoints", "Default: 50" })
        public int ldFluidPipeMinDistance = 50;

        @Config.Comment({ "Steam to EU multiplier for Steam Multiblocks.",
                "1.0 means 1L Steam -> 1 EU. 0.5 means 2L Steam -> 1 EU.", "Default: 0.5" })
        public double multiblockSteamToEU = 0.5;

        @Config.Comment({ "Whether machines or boilers damage the terrain when they explode.",
                "Note machines and boilers always explode when overloaded with power or met with special conditions, regardless of this config.",
                "Default: true" })
        public boolean doesExplosionDamagesTerrain = true;

        @Config.Comment({
                "Whether machines explode in rainy weather or when placed next to certain terrain, such as fire or lava",
                "Default: false" })
        public boolean doTerrainExplosion = false;

        @Config.Comment({ "Energy use multiplier for electric items.", "Default: 100" })
        public int energyUsageMultiplier = 100;

        @Config.Comment({ "The EU/t drain for each screen of the Central Monitor.", "Default: 8" })
        @Config.RangeInt(min = 0)
        public int centralMonitorEuCost = 8;

        @Config.Comment({ "Whether to play machine sounds while machines are active.", "Default: true" })
        public boolean machineSounds = true;

        @Config.Comment({ "Additional Fluids to allow in GT Boilers in place of Water or Distilled Water.",
                "Useful for mods like TerraFirmaCraft with different Fluids for Water", "Default: none" })
        public String[] boilerFluids = new String[0];

        @Config.Comment({ "Blacklist of machines for the Processing Array.",
                "Add the unlocalized Recipe Map name to blacklist the machine.",
                "Default: All machines allowed" })
        public String[] processingArrayBlacklist = new String[0];

        @Config.Comment({ "Whether to enable the cleanroom, required for various recipes.", "Default: true" })
        public boolean enableCleanroom = true;

        @Config.Comment({ "Whether multiblocks should ignore all cleanroom requirements.",
                "This does nothing if B:enableCleanroom is false.",
                "Default: false" })
        public boolean cleanMultiblocks = false;

        @Config.Comment({ "Block to replace mined ores with in the miner and multiblock miner.",
                "Default: minecraft:cobblestone" })
        public String replaceMinedBlocksWith = "minecraft:cobblestone";

        @Config.Comment({ "Whether to enable Assembly Line research for recipes.", "Default: true" })
        @Config.RequiresMcRestart
        public boolean enableResearch = true;

        @Config.Comment({ "Whether the Assembly Line should require the item inputs to be in order.", "Default: true" })
        @Config.RequiresMcRestart
        public boolean orderedAssembly = true;

        @Config.Comment({ "Whether the Assembly Line should require the fluid inputs to be in order.",
                "This does nothing if B:orderedAssembly is false.",
                "Default: false" })
        @Config.RequiresMcRestart
        public boolean orderedFluidAssembly = false;

        /**
         * <strong>Addons mods should not reference this config directly.</strong>
         * Use {@link GregTechAPI#isHighTier()} instead.
         */
        @Config.Comment({ "If High Tier (>UV-tier) GT content should be registered.",
                "Items and Machines enabled with this config will have missing recipes by default.",
                "This is intended for modpack developers only, and is not playable without custom tweaks or addons.",
                "Other mods can override this to true, regardless of the config file.",
                "Default: false" })
        @Config.RequiresMcRestart
        public boolean highTierContent = true;

        //是否开启抽样多方块成型检测
        @Config.Comment({ "Whether to enable sampling for structure checks for machines that require a structure.",
        "Note! Sampling molding testing will only be performed if the multi-block delay detection is turned on"})
        public boolean enableStructureCheckSample = true;

        //每次检查的抽样范围 默认20%
        @Config.Comment({ "The sampling rate for structure checks for machines that require a structure.",
        "Each failed sampling increases the proportion of the next sampling until the test is completed"})
        @Config.RangeDouble(min = 0.05,max = 1)
        public double delayStructureCheckSample = 0.20;

        @Config.Comment({ "Whether to enable async structure checking for unformed multiblocks.",
                "When enabled, unformed controllers check patterns on a background thread.",
                "Disable if you experience issues with structure formation.", "Default: true" })
        public boolean enableAsyncStructureCheck = true;

        @Config.Comment({ "Whether to enable event-driven structure checking for formed multiblocks.",
                "When enabled, formed multiblocks only re-check when a block change is detected.",
                "Disable to revert to periodic polling for formed multiblocks.", "Default: true" })
        public boolean enableEventDrivenStructureCheck = true;

        @Config.Comment({ "Whether to enable debug logging for structure check events.",
                "Logs event-driven triggers, async check results, and timing info.", "Default: false" })
        public boolean debugStructureCheck = false;

        @Config.Comment({ "Whether to enable verbose trace logging for multiblock structure decisions.",
                "Logs controller position, orientation, check path, missing abilities, and pattern error positions.",
                "Default: false" })
        public boolean debugStructureTrace = false;
    }

    public static class WorldGenOptions {

        @Config.Comment({ "Whether to place small ores as placer ores for an orevein.", "Default: true" })
        public boolean oreveinPlacerOres = true;

        @Config.Comment({ "Multiplier to control how many placer ores get generated.", "Default: 2" })
        @Config.RangeInt(min = 0)
        public int oreveinPlacerOresMultiplier = 2;

        @Config.Comment({ "Specifies the minimum number of veins in a section.", "Default: 1" })
        public int minVeinsInSection = 1;

        @Config.Comment({ "Specifies an additional random number of veins in a section.", "Default: 0" })
        public int additionalVeinsInSection = 0;

        @Config.Comment({ "Whether veins should be generated in the center of chunks.", "Default: true" })
        public boolean generateVeinsInCenterOfChunk = true;

        @Config.Comment({ "Whether to disable Vanilla ore generation in world.",
                "Also disables the Vanilla underground blobs of dirt, gravel and stone variants (diorite/granite/andesite).",
                "Default: true" })
        public boolean disableVanillaOres = true;

        @Config.Comment({ "Whether to disable Rubber Tree world generation.", "Default: false" })
        public boolean disableRubberTreeGeneration = false;

        @Config.Comment({
                "Multiplier for the chance to spawn a Rubber Tree on any given roll. Higher values make Rubber Trees more common.",
                "Default: 1.0" })
        @Config.RangeDouble(min = 0)
        public double rubberTreeRateIncrease = 1.0;

        @Config.Comment({ "Whether to increase number of rolls for dungeon chests. Increases dungeon loot drastically.",
                "Default: true" })
        public boolean increaseDungeonLoot = true;

        @Config.Comment({ "Allow GregTech to add additional GregTech Items as loot in various structures.",
                "Default: true" })
        public boolean addLoot = true;

        @Config.Comment({ "Should all Stone Types drop unique Ore Item Blocks?",
                "Default: false (meaning only Stone, Netherrack, and Endstone" })
        public boolean allUniqueStoneTypes = true;
    }

    public static class RecipeOptions {

        @Config.Comment({
                "Change the recipe of Rods in the Lathe to 1 Rod and 2 Small Piles of Dust, instead of 2 Rods.",
                "Default: false" })
        public boolean harderRods = false;

        @Config.Comment({ "Whether to make Glass related recipes harder. Default: true" })
        public boolean hardGlassRecipes = true;

        @Config.Comment({ "Whether to nerf Wood crafting to 2 Planks from 1 Log, and 2 Sticks from 2 Planks.",
                "Default: false" })
        public boolean nerfWoodCrafting = true;

        @Config.Comment({ "Whether to nerf the Paper crafting recipe.", "Default: true" })
        public boolean nerfPaperCrafting = true;

        @Config.Comment({ "Whether to make Wood related recipes harder.", "Excludes sticks and planks.",
                "Default: false" })
        public boolean hardWoodRecipes = false;

        @Config.Comment({ "Whether to make Redstone related recipes harder.", "Default: false" })
        public boolean hardRedstoneRecipes = false;

        @Config.Comment({ "Recipes for Buckets, Cauldrons, Hoppers, and Iron Bars" +
                " require Iron Plates, Rods, and more.", "Default: true" })
        public boolean hardIronRecipes = true;

        @Config.Comment({ "Recipes for items like Iron Doors, Trapdoors, Anvil" +
                " require Iron Plates, Rods, and more.", "Default: false" })
        public boolean hardAdvancedIronRecipes = false;

        @Config.Comment({ "Whether to make miscellaneous recipes harder.", "Default: false" })
        public boolean hardMiscRecipes = false;

        @Config.Comment({ "Whether to make coloring blocks like Concrete or Glass harder.", "Default: false" })
        public boolean hardDyeRecipes = false;

        @Config.Comment({ "Whether to remove charcoal smelting recipes from the vanilla furnace.", "Default: true" })
        public boolean harderCharcoalRecipe = true;

        @Config.Comment({ "Whether to make the Flint and Steel recipe require steel parts.", "Default: true." })
        public boolean flintAndSteelRequireSteel = true;

        @Config.Comment({ "Whether to make Vanilla Tools and Armor recipes harder.",
                "Excludes Flint and Steel, and Buckets.", "Default: false" })
        public boolean hardToolArmorRecipes = false;

        @Config.Comment({
                "Whether to disable the Vanilla Concrete from Powder with Water behavior, forcing the GT recipe.",
                "Default: false" })
        public boolean disableConcreteInWorld = false;

        @Config.Comment({ "Whether to generate Flawed and Chipped Gems for materials and recipes involving them.",
                "Useful for mods like TerraFirmaCraft.", "Default: false" })
        public boolean generateLowQualityGems = false;

        @Config.Comment({ "Whether to remove Block/Ingot compression and decompression in the Crafting Table.",
                "Default: false" })
        public boolean disableManualCompression = false;

        @Config.Comment({ "Whether to remove Vanilla Block Recipes from the Crafting Table.", "Default: false" })
        public boolean removeVanillaBlockRecipes = false;

        @Config.Comment({
                "Whether to make crafting recipes for Bricks, Nether Bricks, Firebricks, and Coke Bricks harder.",
                "Default: false" })
        public boolean harderBrickRecipes = false;

        @Config.Comment({ "Whether to make the recipe for the EBF Controller harder.", "Default: false" })
        public boolean harderEBFControllerRecipe = false;

        @Config.Comment({
                "How many Multiblock Casings to make per craft. Must be greater than 0 and fit in a stack.",
                "'Normal' values would be 1, 2, or 3.",
                "Default: 2" })
        @Config.RangeInt(min = 1, max = 64)
        public int casingsPerCraft = 2;

        @Config.Comment({
                "Whether to nerf the output amounts of the first circuit in a set to 1 (from 2) and SoC to 2 (from 4).",
                "Default: false" })
        public boolean harderCircuitRecipes = false;

        @Config.Comment({ "Allows HotIngot to be cooled by throwing it into water.", "Default: false" })
        public boolean easyCooling = true;

        @Config.Comment({ "Allows cleaning by water instead of a cauldron.", "Default: false" })
        public boolean easyCleaning = true;
    }

    public static class CompatibilityOptions {

        @Config.Comment("Config options regarding GTEU compatibility with other energy systems")
        @Config.Name("Energy Compat Options")
        public EnergyCompatOptions energy = new EnergyCompatOptions();

        @Config.Comment("Config options regarding GTEU compatibility with AE2")
        @Config.Name("Energy Compat Options")
        public AE2CompatOptions ae2 = new AE2CompatOptions();

        @Config.Comment({ "Whether to hide facades of all blocks in JEI and creative search menu.", "Default: true" })
        public boolean hideFacadesInJEI = true;

        @Config.Comment({ "Whether to hide filled cells in JEI and creative search menu.", "Default: true" })
        public boolean hideFilledCellsInJEI = true;

        @Config.Comment({ "Specifies priorities of mods in Ore Dictionary item registration.",
                "First ModID has highest priority, last has lowest. " +
                        "Unspecified ModIDs follow standard sorting, but always have lower priority than the last specified ModID.",
                "Default: [\"minecraft\", \"gregtech\"]" })
        public String[] modPriorities = {
                "minecraft",
                "gregtech"
        };

        @Config.Comment({
                "Whether Gregtech should remove smelting recipes from the vanilla furnace for ingots requiring the Electric Blast Furnace.",
                "Default: true" })
        public boolean removeSmeltingForEBFMetals = true;

        public static class EnergyCompatOptions {

            @Config.Comment({ "Enable Native GTEU to Forge Energy (RF and alike) on GT Cables and Wires.",
                    "This does not enable nor disable Converters.", "Default: true" })
            public boolean nativeEUToFE = true;

            @Config.Comment({ "Enable GTEU to FE (and vice versa) Converters.", "Default: false" })
            public boolean enableFEConverters = false;

            @Config.Comment({ "Forge Energy to GTEU ratio for converting FE to EU.", "Only affects converters.",
                    "Default: 4 FE == 1 EU" })
            @Config.RangeInt(min = 1, max = 16)
            public int feToEuRatio = 4;

            @Config.Comment({ "GTEU to Forge Energy ratio for converting EU to FE.",
                    "Affects native conversion and Converters.", "Default: 4 FE == 1 EU" })
            @Config.RangeInt(min = 1, max = 16)
            public int euToFeRatio = 4;
        }

        public static class AE2CompatOptions {

            @Config.Comment({ "The default refresh rate of ME I/O hatches",
                    "Setting this low may cause lag.", "Default: 40 ticks" })
            @Config.RangeInt(min = 1)
            public int updateIntervals = 40;

            @Config.Comment({ "The energy consumption of ME Hatch/Bus.", "Default: 1.0AE/t" })
            @Config.RangeDouble(min = 0)
            public double meHatchEnergyUsage = 1.0;
        }
    }

    public static class MiscOptions {

        @Config.Comment({ "Whether to enable more verbose logging.", "Default: false" })
        public boolean debug = false;

        @Config.Comment({ "Whether to enable Special Event features (e.g. Christmas, etc).", "Default: true" })
        public boolean specialEvents = true;

        @Config.Comment({
                "Setting this to true makes GTCEu ignore error and invalid recipes that would otherwise cause crash.",
                "Default: true" })
        public boolean ignoreErrorOrInvalidRecipes = true;

        @Config.Comment({ "Whether to enable a login message to players when they join the world.", "Default: true" })
        public boolean loginMessage = true;

        @Config.RangeInt(min = 0, max = 100)
        @Config.Comment({ "Chance with which flint and steel will create fire.", "Default: 50" })
        @Config.SlidingOption
        public int flintChanceToCreateFire = 50;

        @Config.Comment({ "Whether to give the terminal to new players on login", "Default: true" })
        public boolean spawnTerminal = true;

        @Config.Comment({
                "Make auto-filled fluid block showup in the JEI / in-world preview.",
                "Default: true"
        })
        @Config.RequiresMcRestart
        public boolean showFluidsForAutoFillingMultiblocks = true;

        @Config.Comment({
                "Whether to broadcast lag warnings to all online players in chat.",
                "When a machine exceeds 100ms per tick multiple times within a time window,",
                "a warning message is sent to all players.", "Default: true"
        })
        public boolean lagBroadcastEnabled = true;

        @Config.Comment({
                "Time window size (in ticks) for lag broadcast accumulation.",
                "If a machine triggers lag warnings more than 'lagBroadcastThreshold' times",
                "within this window, a chat broadcast is sent.", "Default: 6000 (5 minutes)"
        })
        @Config.RangeInt(min = 200, max = 72000)
        public int lagBroadcastWindowTicks = 6000;

        @Config.Comment({
                "Number of lag warnings within the time window required to trigger a chat broadcast.",
                "Default: 5"
        })
        @Config.RangeInt(min = 1, max = 100)
        public int lagBroadcastThreshold = 5;

    }

    public static class ClientOptions {

        @Config.LangKey("gregtech.config.client.showPostUhvContent")
        @Config.Comment("Show UEV and higher tiers in creative tabs, creative search and JEI/HEI. " +
                "This only affects display. Machines and recipes remain available.")
        @Config.RequiresMcRestart
        public boolean showPostUhvContent = false;

        @Config.Name("Gui Config")
        public GuiConfig guiConfig = new GuiConfig();

        @Config.Name("Armor HUD Location")
        @Config.RequiresMcRestart
        public ArmorHud armorHud = new ArmorHud();

        @Config.Name("Wireless HUD Location")
        public WirelessHud wirelessHud = new WirelessHud();

        @Config.Comment("Configuration for the wireless computation HUD.")
        @Config.Name("Wireless Computation HUD")
        public WirelessComputationHud wirelessComputationHud = new WirelessComputationHud();

        @Config.Comment("Config options for Shaders and Post-processing Effects")
        @Config.Name("Shader Options")
        public ShaderOptions shader = new ShaderOptions();

        @Config.Name("Toolbelt Config")
        public ToolbeltConfig toolbeltConfig = new ToolbeltConfig();

        @Config.Comment({ "Terminal root path.", "Default: {.../config}/gregtech/terminal" })
        @Config.RequiresMcRestart
        public String terminalRootPath = "gregtech/terminal";

        @Config.Comment({
                "Whether to hook depth texture. Has no effect on performance, but if there is a problem with rendering, try disabling it.",
                "Default: true" })
        public boolean hookDepthTexture = true;

        @Config.Comment({ "Resolution level for fragment shaders.",
                "Higher values increase quality (limited by the resolution of your screen) but are more GPU intensive.",
                "Default: 2" })
        @Config.RangeDouble(min = 0, max = 5)
        @Config.SlidingOption
        public double resolution = 2;

        @Config.Comment({ "Whether or not to enable Emissive Textures for GregTech Machines and multiblock parts.",
                "Default: true" })
        public boolean machinesEmissiveTextures = true;

        @Config.Comment({
                "Whether or not to enable Emissive Textures for Electric Blast Furnace Coils when the multiblock is working.",
                "Default: true" })
        public boolean coilsActiveEmissiveTextures = true;

        @Config.Comment({ "Whether or not sounds should be played when using tools outside of crafting.",
                "Default: true" })
        public boolean toolUseSounds = true;

        @Config.Comment({ "Whether or not sounds should be played when crafting with tools.", "Default: true" })
        public boolean toolCraftingSounds = true;

        @Config.Comment({
                "Overrides the MC total playable sounds limit. MC's default is 28, which causes problems with many machine sounds at once",
                "If sounds are causing large amounts of lag, try lowering this.",
                "If sounds are not working at all, try setting this to the lowest value (28).", "Default: 512" })
        @Config.RangeInt(min = 28, max = 2048)
        @Config.RequiresMcRestart
        public int maxNumSounds = 512;

        @Config.Comment({ "The default color to overlay onto machines.",
                "16777215 (0xFFFFFF in decimal) is no coloring (like GTCE).",
                "13819135 (0xD2DCFF in decimal) is the classic blue from GT5 (default)." })
        @Config.RangeInt(min = 0, max = 0xFFFFFF)
        public int defaultPaintingColor = 0xFFFFFF;

        @Config.Comment({ "The default color to overlay onto Machine (and other) UIs.",
                "16777215 (0xFFFFFF) is no coloring (like GTCE).",
                "13819135 (0xD2DCFF in decimal) is the classic blue from GT5 (default)." })
        @Config.RangeInt(min = 0, max = 0xFFFFFF)
        public int defaultUIColor = 0xFFFFFF;

        // requires mc restart, color is set upon jei plugin registration
        @Config.Comment({ "The color to use as a background for the Multiblock Preview JEI Page.",
                "Default: 13027014 (0xC6C6C6), which is JEI's background color." })
        @Config.RangeInt(min = 0, max = 0xFFFFFF)
        @Config.RequiresMcRestart
        public int multiblockPreviewColor = 0xC6C6C6;

        @Config.Comment({ "Whether to use the Spray Can color in UIs when a machine is painted.", "Default: true" })
        public boolean useSprayCanColorInUI = true;

        // does not require mc restart, drawn dynamically
        @Config.Comment({ "The color to use for the text in the Multiblock Preview JEI Page.",
                "Default: 3355443 (0x333333), which is minecraft's dark gray color." })
        @Config.RangeInt(min = 0, max = 0xFFFFFF)
        public int multiblockPreviewFontColor = 0x333333;

        @Config.Comment("Prevent tooltips from blinking for better visibility")
        public boolean preventBlinkingTooltips = false;

        @Config.Comment({ "Prevent optical and laser cables from animating when active.", "Default: false" })
        public boolean preventAnimatedCables = false;

        @Config.Comment({ "Enable the fancy rendering for Super/Quantum Chests/Tanks.",
                "Default: true" })
        public boolean enableFancyChestRender = true;

        @Config.Comment({ "Whether to prefer the Material Tree over other categories in JEI", "Default: false" })
        public boolean preferMaterialTreeInJEI = false;

        @Config.Comment({ "Collapse GT MetaPrefixItems and other variant-heavy items into JEI collapsible groups.",
                "When enabled, items like dusts, plates, cables, pipes, etc. are folded into expandable groups.",
                "Default: true" })
        @Config.RequiresMcRestart
        public boolean collapseGTItems = true;

        @Config.Comment({ "Whether machines' MUI2 GUIs show a world preview next to the cover buttons.",
                "Default: true" })
        public boolean enableMachineWorldPreview = true;

        public static class GuiConfig {

            @Config.Comment({ "The scrolling speed of widgets", "Default: 13" })
            @Config.RangeInt(min = 1)
            public int scrollSpeed = 13;

            @Config.Comment({ "If progress bars should move smoothly.",
                    "False is incremental like the Minecraft furnace.",
                    "Default: true" })
            public boolean smoothProgressBars = true;

            @Config.Comment({ "If MUI2 screens play a jelly-like pop animation when they are opened.",
                    "Ignored while NeverEnoughAnimations is installed, since that mod already animates GUI openings.",
                    "Default: true" })
            public boolean jellyOpeningAnimation = true;
        }

        public static class WirelessHud {
            @Config.Comment({ "Whether the wireless HUD is enabled.", "Default: true" })
            public boolean enabled = true;

            @Config.Comment({ "X of HUD.", "Default: 5" })
            @Config.RangeInt(min = 0, max = 255)
            public int hudOffsetX = 5;

            @Config.Comment({ "Y of HUD.", "Default: 40" })
            @Config.RangeInt(min = 0, max = 255)
            public int hudOffsetY = 40;

            @Config.Comment({ "Whether to show the gradient power bar.", "Default: true" })
            public boolean showPowerBar = true;

            @Config.Comment({ "Whether to show the 5m/1h difference text.", "Default: true" })
            public boolean showTimeDifference = true;

            @Config.Comment({ "Whether to show the power chart.", "Default: true" })
            public boolean showPowerChart = true;

            @Config.Comment({ "Width of the power chart.", "Default: 150" })
            @Config.RangeInt(min = 50, max = 500)
            public int chartWidth = 150;

            @Config.Comment({ "Height of the power chart.", "Default: 100" })
            @Config.RangeInt(min = 30, max = 300)
            public int chartHeight = 100;

            @Config.Comment({ "Draw the stored energy line in the power chart.", "Default: true" })
            public boolean chartShowStored = true;

            @Config.Comment({ "Draw the input rate line in the power chart.", "Default: false" })
            public boolean chartShowInput = false;

            @Config.Comment({ "Draw the output rate line in the power chart.", "Default: false" })
            public boolean chartShowOutput = false;
        }
        public static class WirelessComputationHud {
            @Config.Comment({ "Whether the wireless computation HUD is enabled.", "Default: true" })
            public boolean enabled = true;

            @Config.Comment({ "X of HUD.", "Default: 5" })
            @Config.RangeInt(min = 0, max = 255)
            public int hudOffsetX = 5;

            @Config.Comment({ "Y of HUD.", "Default: 40" })
            @Config.RangeInt(min = 0, max = 255)
            public int hudOffsetY = 40;

            @Config.Comment({ "Whether to show the utilization gradient bar.", "Default: true" })
            public boolean showUtilizationBar = true;

            @Config.Comment({ "Whether to show the 5m/1h difference text.", "Default: true" })
            public boolean showTimeDifference = true;

            @Config.Comment({ "Whether to show the allocation chart.", "Default: true" })
            public boolean showChart = true;

            @Config.Comment({ "Width of the chart.", "Default: 150" })
            @Config.RangeInt(min = 50, max = 500)
            public int chartWidth = 150;

            @Config.Comment({ "Height of the chart.", "Default: 100" })
            @Config.RangeInt(min = 30, max = 300)
            public int chartHeight = 100;

            @Config.Comment({ "Draw the allocated CWU/t line in the chart.", "Default: true" })
            public boolean chartShowAllocated = true;

            @Config.Comment({ "Draw the allocation rate line in the chart.", "Default: false" })
            public boolean chartShowRate = false;
        }

        public static class ArmorHud {

            @Config.Comment({ "Sets HUD location", "1 - left-upper corner", "2 - right-upper corner",
                    "3 - left-bottom corner", "4 - right-bottom corner", "Default: 1" })
            @Config.RangeInt(min = 1, max = 4)
            @Config.SlidingOption
            public int hudLocation = 1;

            @Config.Comment({ "Horizontal offset of HUD.", "Default: 0" })
            @Config.RangeInt(min = 0, max = 100)
            @Config.SlidingOption
            public int hudOffsetX = 0;

            @Config.Comment({ "Vertical offset of HUD.", "Default: 0" })
            @Config.RangeInt(min = 0, max = 100)
            @Config.SlidingOption
            public int hudOffsetY = 0;
        }

        public static class ShaderOptions {

            @Config.Comment("Bloom config options for the fusion reactor.")
            @Config.Name("Fusion Reactor")
            public FusionBloom fusionBloom = new FusionBloom();

            @Config.Comment("Particle config option for the Assembly Line")
            public boolean assemblyLineParticles = true;

            @Config.Comment("Bloom config options for the heat effect (cable burning).")
            @Config.Name("Heat Effect")
            public HeatEffectBloom heatEffectBloom = new HeatEffectBloom();

            @Config.Comment({ "Whether to use shader programs.", "Default: true" })
            public boolean useShader = true;

            @Config.Comment({ "Whether or not to enable Emissive Textures with bloom effect.", "Default: true" })
            public boolean emissiveTexturesBloom = true;

            @Config.Comment({ "Bloom Algorithm", "0 - Simple Gaussian Blur Bloom (Fast)", "1 - Unity Bloom",
                    "2 - Unreal Bloom", "Default: 2" })
            @Config.RangeInt(min = 0, max = 2)
            @Config.SlidingOption
            public int bloomStyle = 2;

            @Config.Comment({
                    "The brightness after bloom should not exceed this value. It can be used to limit the brightness of highlights " +
                            "(e.g., daytime).",
                    "OUTPUT = BACKGROUND + BLOOM * strength * (base + LT + (1 - BACKGROUND_BRIGHTNESS)*({HT}-LT)))",
                    "This value should be greater than lowBrightnessThreshold.", "Default: 0.5" })
            @Config.RangeDouble(min = 0)
            public double highBrightnessThreshold = 0.5;

            @Config.Comment({
                    "The brightness after bloom should not smaller than this value. It can be used to limit the brightness of dusky parts " +
                            "(e.g., night/caves).",
                    "OUTPUT = BACKGROUND + BLOOM * strength * (base + {LT} + (1 - BACKGROUND_BRIGHTNESS)*(HT-{LT})))",
                    "This value should be smaller than highBrightnessThreshold.", "Default: 0.2" })
            @Config.RangeDouble(min = 0)
            public double lowBrightnessThreshold = 0.2;

            @Config.Comment({ "The base brightness of the bloom.", "It is similar to strength",
                    "This value should be smaller than highBrightnessThreshold.",
                    "OUTPUT = BACKGROUND + BLOOM * strength * ({base} + LT + (1 - BACKGROUND_BRIGHTNESS)*(HT-LT)))",
                    "Default: 0.1" })
            @Config.RangeDouble(min = 0)
            public double baseBrightness = 0.1;

            @Config.Comment({ "Mipmap Size.", "Higher values increase quality, but are slower to render.",
                    "Default: 5" })
            @Config.RangeInt(min = 2, max = 5)
            @Config.SlidingOption
            public int nMips = 5;

            @Config.Comment({ "Bloom Strength",
                    "OUTPUT = BACKGROUND + BLOOM * {strength} * (base + LT + (1 - BACKGROUND_BRIGHTNESS)*(HT-LT)))",
                    "Default: 2" })
            @Config.RangeDouble(min = 0)
            public double strength = 1.5;

            @Config.Comment({ "Blur Step (bloom range)", "Default: 1" })
            @Config.RangeDouble(min = 0)
            public double step = 1;
        }

        public static class ToolbeltConfig {

            @Config.Comment({ "Enable the capturing of hotbar scroll while sneaking by a selected toolbelt.",
                    "Default: true" })
            public boolean enableToolbeltScrollingCapture = true;

            @Config.Comment({ "Enable the capturing of hotbar keypresses while sneaking by a selected toolbelt.",
                    "Default: true" })
            public boolean enableToolbeltKeypressCapture = true;

            @Config.Comment({
                    "Enable the display of a second hotbar representing the toolbelt's inventory when one is selected.",
                    "Default: true" })
            public boolean enableToolbeltHotbarDisplay = true;
        }

        @Config.Comment("Config options for The One Probe integration")
        @Config.Name("TOP Config")
        public TOPConfig topConfig = new TOPConfig();

        public static class TOPConfig {
            @Config.Comment({"How many items and fluids can be shown at once before it starts hiding names.", "Default: 4", "Range: 1 ~ 40"})
            @Config.RangeInt(min = 1, max = 40)
            @Config.Name("物品流体详细显示限制")
            public int itemFluidDetailLimit = 4;

            @Config.Comment({"How many items and fluids are shown in seperate rows (when ItemFluidDetailLimit is exceeded)", "Default: 12", "Range: 1 ~ 40"})
            @Config.RangeInt(min = 1, max = 40)
            @Config.Name("每行最大显示数量")
            public int maxEntriesToShowInRow = 12;

            @Config.Comment({"How far items and fluids are seperated when shown in rows.", "Default: 2", "Range: 0 ~ 10"})
            @Config.RangeInt(min = 0, max = 10)
            @Config.Name("行间距")
            public int rowDistanceSeperation = 2;
        }
    }

    public static class FusionBloom {

        @Config.Comment({ "Whether to use shader programs.", "Default: true" })
        public boolean useShader = true;

        @Config.Comment({ "Bloom Strength",
                "OUTPUT = BACKGROUND + BLOOM * {strength} * (base + LT + (1 - BACKGROUND_BRIGHTNESS)*(HT-LT)))",
                "Default: 2" })
        @Config.RangeDouble(min = 0)
        public double strength = 1.5;

        @Config.Comment({ "Bloom Algorithm", "0 - Simple Gaussian Blur Bloom (Fast)", "1 - Unity Bloom",
                "2 - Unreal Bloom", "Default: 2" })
        @Config.RangeInt(min = 0, max = 2)
        @Config.SlidingOption
        public int bloomStyle = 1;

        @Config.Comment({
                "The brightness after bloom should not exceed this value. It can be used to limit the brightness of highlights " +
                        "(e.g., daytime).",
                "OUTPUT = BACKGROUND + BLOOM * strength * (base + LT + (1 - BACKGROUND_BRIGHTNESS)*({HT}-LT)))",
                "This value should be greater than lowBrightnessThreshold.", "Default: 0.5" })
        @Config.RangeDouble(min = 0)
        public double highBrightnessThreshold = 1.3;

        @Config.Comment({
                "The brightness after bloom should not smaller than this value. It can be used to limit the brightness of dusky parts " +
                        "(e.g., night/caves).",
                "OUTPUT = BACKGROUND + BLOOM * strength * (base + {LT} + (1 - BACKGROUND_BRIGHTNESS)*(HT-{LT})))",
                "This value should be smaller than highBrightnessThreshold.", "Default: 0.2" })
        @Config.RangeDouble(min = 0)
        public double lowBrightnessThreshold = 0.3;

        @Config.Comment({ "The base brightness of the bloom.", "It is similar to strength",
                "This value should be smaller than highBrightnessThreshold.",
                "OUTPUT = BACKGROUND + BLOOM * strength * ({base} + LT + (1 - BACKGROUND_BRIGHTNESS)*(HT-LT)))",
                "Default: 0.1" })
        @Config.RangeDouble(min = 0)
        public double baseBrightness = 0;
    }

    public static class HeatEffectBloom {

        @Config.Comment({ "Whether to use shader programs.", "Default: true" })
        public boolean useShader = true;

        @Config.Comment({ "Bloom Strength",
                "OUTPUT = BACKGROUND + BLOOM * {strength} * (base + LT + (1 - BACKGROUND_BRIGHTNESS)*(HT-LT)))",
                "Default: 2" })
        @Config.RangeDouble(min = 0)
        public double strength = 1.1;

        @Config.Comment({ "Bloom Algorithm", "0 - Simple Gaussian Blur Bloom (Fast)", "1 - Unity Bloom",
                "2 - Unreal Bloom", "Default: 2" })
        @Config.RangeInt(min = 0, max = 2)
        @Config.SlidingOption
        public int bloomStyle = 2;

        @Config.Comment({
                "The brightness after bloom should not exceed this value. It can be used to limit the brightness of highlights " +
                        "(e.g., daytime).",
                "OUTPUT = BACKGROUND + BLOOM * strength * (base + LT + (1 - BACKGROUND_BRIGHTNESS)*({HT}-LT)))",
                "This value should be greater than lowBrightnessThreshold.", "Default: 0.5" })
        @Config.RangeDouble(min = 0)
        public double highBrightnessThreshold = 1.4;

        @Config.Comment({
                "The brightness after bloom should not smaller than this value. It can be used to limit the brightness of dusky parts " +
                        "(e.g., night/caves).",
                "OUTPUT = BACKGROUND + BLOOM * strength * (base + {LT} + (1 - BACKGROUND_BRIGHTNESS)*(HT-{LT})))",
                "This value should be smaller than highBrightnessThreshold.", "Default: 0.2" })
        @Config.RangeDouble(min = 0)
        public double lowBrightnessThreshold = 0.6;

        @Config.Comment({ "The base brightness of the bloom.", "It is similar to strength",
                "This value should be smaller than highBrightnessThreshold.",
                "OUTPUT = BACKGROUND + BLOOM * strength * ({base} + LT + (1 - BACKGROUND_BRIGHTNESS)*(HT-LT)))",
                "Default: 0.1" })
        @Config.RangeDouble(min = 0)
        public double baseBrightness = 0;
    }

    public static class ToolOptions {

        @Config.RequiresMcRestart
        @Config.Name("NanoSaber Options")
        public NanoSaber nanoSaber = new NanoSaber();

        @Config.RequiresMcRestart
        @Config.Comment("NightVision Goggles Voltage Tier. Default: 1 (LV)")
        @Config.RangeInt(min = 0, max = 14)
        public int voltageTierNightVision = 1;

        @Config.RequiresMcRestart
        @Config.Comment("NanoSuit Voltage Tier. Default: 3 (HV)")
        @Config.RangeInt(min = 0, max = 14)
        public int voltageTierNanoSuit = 3;

        @Config.RequiresMcRestart
        @Config.Comment({ "Advanced NanoSuit Chestplate Voltage Tier.", "Default: 3 (HV)" })
        @Config.RangeInt(min = 0, max = 14)
        public int voltageTierAdvNanoSuit = 3;

        @Config.RequiresMcRestart
        @Config.Comment({ "QuarkTech Suit Voltage Tier.", "Default: 5 (IV)" })
        @Config.RangeInt(min = 0, max = 14)
        @Config.SlidingOption
        public int voltageTierQuarkTech = 5;

        @Config.RequiresMcRestart
        @Config.Comment({ "Advanced QuarkTech Suit Chestplate Voltage Tier.", "Default: 5 (LuV)" })
        @Config.RangeInt(min = 0, max = 14)
        public int voltageTierAdvQuarkTech = 6;

        @Config.RequiresMcRestart
        @Config.Comment({ "Electric Impeller Jetpack Voltage Tier.", "Default: 2 (MV)" })
        @Config.RangeInt(min = 0, max = 14)
        public int voltageTierImpeller = 2;

        @Config.RequiresMcRestart
        @Config.Comment({ "Advanced Electric Jetpack Voltage Tier.", "Default: 3 (HV)" })
        @Config.RangeInt(min = 0, max = 14)
        public int voltageTierAdvImpeller = 3;

        @Config.Comment({ "Random chance for electric tools to take actual damage", "Default: 10%" })
        @Config.RangeInt(min = 0, max = 100)
        @Config.SlidingOption
        public int rngDamageElectricTools = 10;

        @Config.Comment("Armor HUD Location")
        public ArmorHud armorHud = new ArmorHud();

        @Config.Comment({ "How often items should be moved by a magnet", "Default: 10 ticks" })
        @Config.RangeInt(min = 1, max = 100)
        @Config.SlidingOption
        public int magnetDelay = 10;


        @Config.Comment({ "The maximum amount of pipes a recursive spray can do at once", "Default: 128 blocks" })
        @Config.RangeInt(min = 1, max = 1024)
        public int maxRecursiveSprayLength = 128;
    }

    public static class ArmorHud {

        @Config.Comment({ "Sets HUD location", "1 - left-upper corner", "2 - right-upper corner",
                "3 - left-bottom corner", "4 - right-bottom corner" })
        public byte hudLocation = 1;
        @Config.Comment("Horizontal offset of HUD [0 ~ 100)")
        public byte hudOffsetX = 0;
        @Config.Comment("Vertical offset of HUD [0 ~ 100)")
        public byte hudOffsetY = 0;
    }

    public static class NanoSaber {

        @Config.RangeDouble(min = 0, max = 100)
        @Config.Comment({ "The additional damage added when the NanoSaber is powered.", "Default: 20.0" })
        public double nanoSaberDamageBoost = 20;

        @Config.RangeDouble(min = 0, max = 100)
        @Config.Comment({ "The base damage of the NanoSaber.", "Default: 5.0" })
        public double nanoSaberBaseDamage = 5;

        @Config.Comment({ "Should Zombies spawn with charged, active NanoSabers on hard difficulty?", "Default: true" })
        public boolean zombieSpawnWithSabers = true;

        @Config.RangeInt(min = 1, max = 512)
        @Config.Comment({ "The EU/t consumption of the NanoSaber.", "Default: 64" })
        public int energyConsumption = 64;
    }

    public static class GlobalMultiblocks {

        @Config.Comment({ "Makes nearly every GCYM Multiblock require blocks which set their maximum voltages.",
                "Default: false" })
        public boolean enableTieredCasings = true;
    }
}
