package gregtech.api.modules;

import gregtech.modules.BaseGregTechModule;
import gregtech.modules.GregTechModules;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.event.FMLConstructionEvent;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModulesApiContractTest {

    private static final class MinimalModule extends BaseGregTechModule {
        private final Logger logger = LogManager.getLogger("ut-module");

        @Override
        public @NotNull Logger getLogger() {
            return logger;
        }
    }

    @Test
    void gregTechModuleDefaultsAndBaseModuleCoreDependencyWork() {
        IGregTechModule base = new MinimalModule();
        IGregTechModule raw = () -> LogManager.getLogger("ut-raw");
        assertTrue(raw.getDependencyUids().isEmpty());
        assertEquals(Collections.singleton(new ResourceLocation("gregtech", "core")), base.getDependencyUids());
        assertTrue(base.getEventBusSubscribers().isEmpty());
        assertTrue(base.getTerrainGenBusSubscribers().isEmpty());
        assertTrue(base.getOreGenBusSubscribers().isEmpty());
        assertFalse(base.processIMC(null));
        base.registerPackets();
        base.construction(Mockito.mock(FMLConstructionEvent.class));
        base.preInit(Mockito.mock(FMLPreInitializationEvent.class));
        base.init(Mockito.mock(FMLInitializationEvent.class));
        base.postInit(Mockito.mock(FMLPostInitializationEvent.class));
        base.loadComplete(Mockito.mock(FMLLoadCompleteEvent.class));
        base.serverAboutToStart(Mockito.mock(FMLServerAboutToStartEvent.class));
        base.serverStarting(Mockito.mock(FMLServerStartingEvent.class));
        base.serverStarted(Mockito.mock(FMLServerStartedEvent.class));
        base.serverStopping(Mockito.mock(FMLServerStoppingEvent.class));
        base.serverStopped(Mockito.mock(FMLServerStoppedEvent.class));
    }

    @Test
    void iModuleManagerDefaultOverloadsDelegateToResourceLocation() {
        Set<ResourceLocation> enabled = new HashSet<>(Arrays.asList(
                new ResourceLocation("gregtech", "tools"),
                new ResourceLocation("addon", "extra")));
        IModuleManager mgr = Mockito.mock(IModuleManager.class);
        Mockito.when(mgr.isModuleEnabled(Mockito.any(ResourceLocation.class)))
                .thenAnswer(inv -> enabled.contains(inv.getArgument(0)));
        Mockito.when(mgr.isModuleEnabled(Mockito.anyString())).thenCallRealMethod();
        Mockito.when(mgr.isModuleEnabled(Mockito.anyString(), Mockito.anyString())).thenCallRealMethod();
        assertTrue(mgr.isModuleEnabled("tools"));
        assertFalse(mgr.isModuleEnabled("missing"));
        assertTrue(mgr.isModuleEnabled("addon", "extra"));
        assertFalse(mgr.isModuleEnabled("addon", "other"));
    }

    @Test
    void moduleStageOrderAndGregTechModulesConstantsAreDistinct() {
        assertEquals(Arrays.asList(
                ModuleStage.C_SETUP, ModuleStage.M_SETUP, ModuleStage.CONSTRUCTION,
                ModuleStage.PRE_INIT, ModuleStage.INIT, ModuleStage.POST_INIT,
                ModuleStage.FINISHED, ModuleStage.SERVER_ABOUT_TO_START,
                ModuleStage.SERVER_STARTING, ModuleStage.SERVER_STARTED),
                Arrays.asList(ModuleStage.values()));
        assertEquals("gregtech", new GregTechModules().getID());
        Set<String> ids = new HashSet<>(Arrays.asList(
                GregTechModules.MODULE_CORE, GregTechModules.MODULE_TOOLS,
                GregTechModules.MODULE_INTEGRATION, GregTechModules.MODULE_WORLDGEN,
                GregTechModules.MODULE_JEI, GregTechModules.MODULE_TOP,
                GregTechModules.MODULE_CT, GregTechModules.MODULE_GRS,
                GregTechModules.MODULE_OC, GregTechModules.MODULE_BAUBLES,
                GregTechModules.MODULE_FR, GregTechModules.MODULE_CHISEL,
                GregTechModules.MODULE_VINTAGEFIX, GregTechModules.MODULE_EXTREES,
                GregTechModules.MODULE_BETWEENLANDS, GregTechModules.MODULE_TIC));
        assertEquals(16, ids.size());
    }
}
