package gregtech.core;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.GregTechAPIInternal;
import gregtech.api.block.IHeatingCoilBlockStats;
import gregtech.api.block.coil.CoilManager;
import gregtech.api.capability.SimpleCapabilityManager;
import gregtech.api.color.ColoredBlockContainer;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.fluids.GTFluidRegistration;
import gregtech.api.gui.UIFactory;
import gregtech.api.items.gui.PlayerInventoryUIFactory;
import gregtech.api.metatileentity.MachineBlockHighlighter;
import gregtech.api.metatileentity.MetaTileEntityUIFactory;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.modules.GregTechModule;
import gregtech.api.modules.IGregTechModule;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuiTheme;
import gregtech.api.mui.GTGuis;
import gregtech.api.pattern.TemplatePool;
import gregtech.api.pattern.casing.GTCasingGroups;
import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.properties.impl.TemperatureProperty;
import gregtech.api.terminal2.Terminal2;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.event.MaterialEvent;
import gregtech.api.unification.material.event.MaterialRegistryEvent;
import gregtech.api.unification.material.event.PostMaterialEvent;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.CapesRegistry;
import gregtech.api.util.oreglob.OreGlob;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinSaveData;
import gregtech.api.worldgen.bedrockOres.BedrockOreVeinSaveData;
import gregtech.api.worldgen.bedrockOres.VeinSystemInit;
import gregtech.api.worldgen.config.WorldGenRegistry;
import gregtech.common.CommonProxy;
import gregtech.common.ConfigHolder;
import gregtech.common.MetaEntities;
import gregtech.common.blocks.BlockBatteryPart;
import gregtech.common.blocks.BlockCleanroomCasing;
import gregtech.common.blocks.BlockWireCoil;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.command.CommandHand;
import gregtech.common.command.CommandRecipeCheck;
import gregtech.common.command.CommandShaders;
import gregtech.common.command.CommandStructureTrace;
import gregtech.common.command.material.CommandMaterial;
import gregtech.common.command.wireless.CommandWireless;
import gregtech.common.covers.CoverBehaviors;
import gregtech.common.covers.filter.oreglob.impl.OreGlobParser;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;
import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.electric.MetaTileEntityAlarm;
import gregtech.common.wireless.WirelessComputationServiceImpl;
import gregtech.common.wireless.WirelessEnergyServiceImpl;
import gregtech.common.worldgen.LootTableHelper;
import gregtech.core.advancement.AdvancementTriggers;
import gregtech.core.advancement.internal.AdvancementManager;
import gregtech.core.command.internal.CommandManager;
import gregtech.core.network.internal.NetworkHandler;
import gregtech.core.network.packets.PacketBlockParticle;
import gregtech.core.network.packets.PacketClipboard;
import gregtech.core.network.packets.PacketClipboardNBTUpdate;
import gregtech.core.network.packets.PacketFluidVeinList;
import gregtech.core.network.packets.PacketItemMouseEvent;
import gregtech.core.network.packets.PacketKeysPressed;
import gregtech.core.network.packets.PacketMultiblockMover;
import gregtech.core.network.packets.PacketNotifyCapeChange;
import gregtech.core.network.packets.PacketPluginSynced;
import gregtech.core.network.packets.PacketRecoverMTE;
import gregtech.core.network.packets.PacketReloadShaders;
import gregtech.core.network.packets.PacketStructureBuildRequest;
import gregtech.core.network.packets.PacketStructureBuildResponse;
import gregtech.core.network.packets.PacketToolbeltSelectionChange;
import gregtech.core.network.packets.PacketUIClientAction;
import gregtech.core.network.packets.PacketUIOpen;
import gregtech.core.network.packets.PacketUIWidgetUpdate;
import gregtech.core.sound.GTSoundEvents;
import gregtech.core.sound.internal.SoundManager;
import gregtech.core.unification.material.internal.MaterialRegistryManager;
import gregtech.loaders.dungeon.DungeonLootLoader;
import gregtech.modules.GregTechModules;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.SoundEvents;
import net.minecraft.world.World;
import net.minecraftforge.classloading.FMLForgePlugin;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.LoaderException;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.relauncher.Side;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

import static gregtech.api.GregTechAPI.CLEANROOM_FILTERS;
import static gregtech.api.GregTechAPI.COVER_REGISTRY;
import static gregtech.api.GregTechAPI.HEATING_COILS;
import static gregtech.api.GregTechAPI.PSS_BATTERIES;
import static gregtech.api.GregTechAPI.RegisterEvent;
import static gregtech.api.GregTechAPI.UI_FACTORY_REGISTRY;
import static gregtech.api.GregTechAPI.mteManager;

@GregTechModule(
        moduleID = GregTechModules.MODULE_CORE,
        containerID = GTValues.MODID,
        name = "GregTech Core",
        description = "Core GregTech content. Disabling this disables the entire mod and all its addons.",
        coreModule = true)
public class CoreModule implements IGregTechModule {

    public static final Logger logger = LogManager.getLogger("GregTech Core");
    private final WirelessEnergyServiceImpl wirelessEnergyService = new WirelessEnergyServiceImpl();
    private final WirelessComputationServiceImpl wirelessComputationService = new WirelessComputationServiceImpl();

    @SidedProxy(modId = GTValues.MODID,
                clientSide = "gregtech.client.ClientProxy",
                serverSide = "gregtech.common.CommonProxy")
    public static CommonProxy proxy;

    public CoreModule() {
        GregTechAPI.networkHandler = NetworkHandler.getInstance();
        // must be set here because of GroovyScript compat
        // trying to read this before the pre-init stage
        GregTechAPI.materialManager = MaterialRegistryManager.getInstance();

        OreGlob.setCompiler((expr, ignoreCase) -> new OreGlobParser(expr, ignoreCase).compile());
    }

    @NotNull
    @Override
    public Logger getLogger() {
        return logger;
    }

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        MoverSessionManager.init();
        MinecraftForge.EVENT_BUS.register(wirelessEnergyService);
        MinecraftForge.EVENT_BUS.register(wirelessComputationService);
        GregTechAPIInternal.preInit();
        GregTechAPI.advancementManager = AdvancementManager.getInstance();
        AdvancementTriggers.register();

        GregTechAPI.soundManager = SoundManager.getInstance();
        GTSoundEvents.register();
        MetaTileEntityAlarm.addSound(GTSoundEvents.DEFAULT_ALARM);
        MetaTileEntityAlarm.addSound(GTSoundEvents.ARC);
        MetaTileEntityAlarm.addSound(SoundEvents.ENTITY_WOLF_HOWL);
        MetaTileEntityAlarm.addSound(SoundEvents.ENTITY_ENDERMEN_DEATH);

        /* MUI Initialization */
        GTGuis.registerFactories();
        GTGuiTextures.init();
        GTGuiTheme.registerThemes();

        /* Start UI Factory Registration */
        UI_FACTORY_REGISTRY.unfreeze();
        logger.info("Registering GTCEu UI Factories");
        MetaTileEntityUIFactory.INSTANCE.init();
        PlayerInventoryUIFactory.INSTANCE.init();
        logger.info("Registering addon UI Factories");
        MinecraftForge.EVENT_BUS.post(new GregTechAPI.RegisterEvent<>(UI_FACTORY_REGISTRY, UIFactory.class));
        UI_FACTORY_REGISTRY.freeze();
        /* End UI Factory Registration */

        SimpleCapabilityManager.init();

        /* Start Material Registration */

        GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();

        // First, register other mods' Registries
        MaterialRegistryManager managerInternal = (MaterialRegistryManager) GregTechAPI.materialManager;

        logger.info("Registering material registries");
        MinecraftForge.EVENT_BUS.post(new MaterialRegistryEvent());

        // First, register CEu Materials
        managerInternal.unfreezeRegistries();
        MaterialEvent materialEvent = new MaterialEvent();
        logger.info("Registering GTCEu Materials");
        Materials.register();
        MaterialRegistryManager.getInstance()
                .getRegistry(GTValues.MODID)
                .setFallbackMaterial(Materials.Aluminium);

        // Then, register addon Materials
        logger.info("Registering addon Materials");
        MinecraftForge.EVENT_BUS.post(materialEvent);

        // Fire Post-Material event, intended for when Materials need to be iterated over in-full before freezing
        // Block entirely new Materials from being added in the Post event
        managerInternal.closeRegistries();
        MinecraftForge.EVENT_BUS.post(new PostMaterialEvent());
        Materials.postMaterialLoad();

        // Freeze Material Registry before processing Items, Blocks, and Fluids
        managerInternal.freezeRegistries();
        /* End Material Registration */

        // need to do this before MetaBlocks runs, to make sure all addons get their own BlockMachine
        /* Start MTE Registry Addition */
        GregTechAPI.mteManager = MTEManager.getInstance();
        GregTechAPI.coilManager = CoilManager.getInstance();
        MinecraftForge.EVENT_BUS.post(new MTEManager.MTERegistryEvent());
        /* End MTE Registry Addition */

        OreDictUnifier.init();

        GTFluidRegistration.INSTANCE.register();
        MetaBlocks.init();
        logger.info("Registering Coils");
        MinecraftForge.EVENT_BUS.post(new CoilManager.CoilRegistryEvent());

        MetaItems.init();
        ToolItems.init();

        /* Start CEu MetaTileEntity Registration */
        for (MTERegistry registry : mteManager.getRegistries()) {
            registry.unfreeze();
        }
        logger.info("Registering GTCEu Meta Tile Entities");
        MetaTileEntities.init();
        /* End CEu MetaTileEntity Registration */
        /* Addons not done via an Event due to how much must be initialized for MTEs to register */

        MetaEntities.init();

        /* Start API Block Registration */
        for (BlockWireCoil.CoilType type : BlockWireCoil.getCoilTypes()) {
            HEATING_COILS.put(MetaBlocks.WIRE_COIL.getState(type), type);
        }
        for (BlockBatteryPart.BatteryPartType type : BlockBatteryPart.BatteryPartType.values()) {
            PSS_BATTERIES.put(MetaBlocks.BATTERY_BLOCK.getState(type), type);
        }
        for (BlockCleanroomCasing.CasingType type : BlockCleanroomCasing.CasingType.values()) {
            CLEANROOM_FILTERS.put(MetaBlocks.CLEANROOM_CASING.getState(type), type);
        }
        /* End API Block Registration */

        proxy.onPreLoad();

        // 虚拟矿脉系统：注册 Capability + ChunkLoad 事件监听
        // 必须在 preInit 完成，WorldGen 数据在 init() 阶段加载
        VeinSystemInit.init();
    }

    @Override
    public void registerPackets() {
        gregtech.common.network.NetworkHandler.registerMessages();
        GregTechAPI.networkHandler.registerPacket(PacketUIOpen.class);
        GregTechAPI.networkHandler.registerPacket(PacketUIWidgetUpdate.class);
        GregTechAPI.networkHandler.registerPacket(PacketUIClientAction.class);
        GregTechAPI.networkHandler.registerPacket(PacketBlockParticle.class);
        GregTechAPI.networkHandler.registerPacket(PacketClipboard.class);
        GregTechAPI.networkHandler.reservePacketId(6);
        GregTechAPI.networkHandler.registerPacket(PacketPluginSynced.class);
        GregTechAPI.networkHandler.registerPacket(PacketRecoverMTE.class);
        GregTechAPI.networkHandler.registerPacket(PacketKeysPressed.class);
        GregTechAPI.networkHandler.registerPacket(PacketFluidVeinList.class);
        GregTechAPI.networkHandler.registerPacket(PacketNotifyCapeChange.class);
        GregTechAPI.networkHandler.registerPacket(PacketReloadShaders.class);
        GregTechAPI.networkHandler.registerPacket(PacketClipboardNBTUpdate.class);
        GregTechAPI.networkHandler.registerPacket(MachineBlockHighlighter.PacketMachineHighlight.class);
        GregTechAPI.networkHandler.registerPacket(PacketToolbeltSelectionChange.Server.class);
        GregTechAPI.networkHandler.registerPacket(PacketToolbeltSelectionChange.Client.class);
        GregTechAPI.networkHandler.registerPacket(PacketMultiblockMover.Server.class);
        GregTechAPI.networkHandler.registerPacket(PacketMultiblockMover.Client.class);
        GregTechAPI.networkHandler.registerPacket(PacketStructureBuildRequest.class);
        GregTechAPI.networkHandler.registerPacket(PacketStructureBuildResponse.class);
        GregTechAPI.networkHandler.registerPacket(PacketItemMouseEvent.class);
    }

    @Override
    public void init(FMLInitializationEvent event) {
        // freeze once addon preInit is finished
        for (MTERegistry registry : mteManager.getRegistries()) {
            registry.freeze();
        }
        proxy.onLoad();
        if (RecipeMap.isFoundInvalidRecipe()) {
            logger.fatal("Seems like invalid recipe was found.");
            // crash if config setting is set to false, or we are in deobfuscated environment
            if (!ConfigHolder.misc.ignoreErrorOrInvalidRecipes || !FMLForgePlugin.RUNTIME_DEOBF) {
                logger.fatal(
                        "Loading cannot continue. Either fix or report invalid recipes, or enable ignoreErrorOrInvalidRecipes in the config as a temporary solution");
                throw new LoaderException(
                        "Found at least one invalid recipe. Please read the log above for more details.");
            } else {
                logger.fatal("~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~");
                logger.fatal("Ignoring invalid recipes and continuing loading");
                logger.fatal("Some things may lack recipes or have invalid ones, proceed at your own risk");
                logger.fatal("Report to GTCEu GitHub to get more help and fix the problem");
                logger.fatal("~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~");
            }
        }

        WorldGenRegistry.INSTANCE.initializeRegistry();

        LootTableHelper.initialize();

        /* Start Cover Definition Registration */
        COVER_REGISTRY.unfreeze();
        CoverBehaviors.init();
        MinecraftForge.EVENT_BUS.post(new RegisterEvent<>(COVER_REGISTRY, CoverDefinition.class));
        COVER_REGISTRY.freeze();
        /* End Cover Definition Registration */

        DungeonLootLoader.init();
        MetaBlocks.registerWalkingSpeedBonus();

        Terminal2.init();
    }

    @Override
    public void postInit(FMLPostInitializationEvent event) {
        proxy.onPostLoad();
        BedrockFluidVeinHandler.recalculateChances(true);

        // 虚拟矿脉系统：WorldGenRegistry 已在 init() 阶段完成 JSON 解析，
        // 此处读取所有 GT 矿脉定义并同步注册为虚拟矿脉
        VeinSystemInit.postInit();

        // registers coil types for the BlastTemperatureProperty used in Blast Furnace Recipes
        // runs AFTER craftTweaker
        for (Map.Entry<IBlockState, IHeatingCoilBlockStats> entry : GregTechAPI.HEATING_COILS.entrySet()) {
            IHeatingCoilBlockStats value = entry.getValue();
            if (value != null) {
                String name = entry.getKey().getBlock().getTranslationKey();
                if (!name.endsWith(".name")) name = String.format("%s.name", name);
                TemperatureProperty.registerCoilType(value.getCoilTemperature(), value.getMaterial(), name);
            }
        }

        ModHandler.postInit();
        ColoredBlockContainer.registerCEuContainers();
    }

    @Override
    public void loadComplete(FMLLoadCompleteEvent event) {
        proxy.onLoadComplete();

        // Rebuild all casing groups and re-register indicators after all mods have finished
        // registration (preInit/init/postInit). This ensures addon-added coils, casings, and
        // glasses are included in channel ranges and indicator lookups.
        GTCasingGroups.invalidateCache();
        // Force re-initialization so indicators are re-registered immediately
        GTCasingGroups.heatingCoils();
        GTCasingGroups.machineCasings();
        GTCasingGroups.borosilicateGlasses();
        TemplatePool.getInstance().evictAll();
    }

    @Override
    public void serverStarting(FMLServerStartingEvent event) {
        CommandManager commandManager = CommandManager.getInstance();
        GregTechAPI.commandManager = commandManager;
        commandManager.registerServerCommand(event);

        GregTechAPI.commandManager.addCommand(new CommandHand());
        GregTechAPI.commandManager.addCommand(new CommandMaterial());
        GregTechAPI.commandManager.addCommand(new CommandRecipeCheck());
        GregTechAPI.commandManager.addCommand(new CommandShaders());
        GregTechAPI.commandManager.addCommand(new CommandStructureTrace());
        GregTechAPI.commandManager.addCommand(new CommandWireless());
        CapesRegistry.load();
    }

    @Override
    public void serverStarted(FMLServerStartedEvent event) {
        if (FMLCommonHandler.instance().getEffectiveSide() == Side.SERVER) {
            World world = FMLCommonHandler.instance().getMinecraftServerInstance().getEntityWorld();
            if (!world.isRemote) {
                BedrockFluidVeinSaveData saveData = (BedrockFluidVeinSaveData) world
                        .loadData(BedrockFluidVeinSaveData.class, BedrockFluidVeinSaveData.DATA_NAME);
                if (saveData == null) {
                    saveData = new BedrockFluidVeinSaveData(BedrockFluidVeinSaveData.DATA_NAME);
                    world.setData(BedrockFluidVeinSaveData.DATA_NAME, saveData);
                    // the save data does not yet exist, use the latest version number
                    BedrockFluidVeinHandler.saveDataVersion = BedrockFluidVeinHandler.MAX_FLUID_SAVE_DATA_VERSION;
                }
                BedrockFluidVeinSaveData.setInstance(saveData);

                BedrockOreVeinSaveData oreSaveData = (BedrockOreVeinSaveData) world
                        .loadData(BedrockOreVeinSaveData.class, BedrockOreVeinSaveData.DATA_NAME);
                if (oreSaveData == null) {
                    oreSaveData = new BedrockOreVeinSaveData(BedrockOreVeinSaveData.DATA_NAME);
                    world.setData(BedrockOreVeinSaveData.DATA_NAME, oreSaveData);
                }
                BedrockOreVeinSaveData.setInstance(oreSaveData);
            }
        }
    }

    @Override
    public void serverStopping(FMLServerStoppingEvent event) {
        VirtualEnderRegistry.onServerStopping();
    }

    @Override
    public void serverStopped(FMLServerStoppedEvent event) {
        BedrockFluidVeinSaveData.clearWorld();
        BedrockOreVeinSaveData.clearWorld();
        VirtualEnderRegistry.onServerStopped();
        CapesRegistry.clearMaps();
        MoverSessionManager.INSTANCE.clearAll();
        PacketStructureBuildRequest.clearAllCooldowns();
        gregtech.api.metatileentity.multiblock.AsyncStructureChecker.getInstance().stop();
    }
}
