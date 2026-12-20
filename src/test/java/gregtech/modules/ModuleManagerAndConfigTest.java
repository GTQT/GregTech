package gregtech.modules;

import gregtech.api.modules.GregTechModule;
import gregtech.api.modules.IGregTechModule;
import gregtech.api.modules.IModuleContainer;
import gregtech.api.modules.ModuleContainer;
import gregtech.api.modules.ModuleStage;

import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.discovery.ASMDataTable;
import net.minecraftforge.fml.common.event.FMLConstructionEvent;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLInterModComms;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;
import net.minecraftforge.fml.relauncher.FMLInjectionData;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleManagerAndConfigTest {

    @ModuleContainer public static class TestContainer implements IModuleContainer {
        @Override public String getID() { return "utmod"; }
    }
    public static class AltContainer implements IModuleContainer {
        @Override public String getID() { return "utmod"; }
    }
    @GregTechModule(moduleID = "core", containerID = "utmod", name = "Core", coreModule = true, description = "core")
    public static class CoreMod implements IGregTechModule {
        static final List<String> EVENTS = new ArrayList<>();
        @Override public @NotNull Logger getLogger() { return LogManager.getLogger("ut-core"); }
        @Override public void construction(@NotNull FMLConstructionEvent e) { EVENTS.add("c"); }
        @Override public void registerPackets() { EVENTS.add("rp"); }
        @Override public void preInit(@NotNull FMLPreInitializationEvent e) { EVENTS.add("pre"); }
        @Override public void init(@NotNull FMLInitializationEvent e) { EVENTS.add("init"); }
        @Override public void postInit(@NotNull FMLPostInitializationEvent e) { EVENTS.add("post"); }
        @Override public void loadComplete(@NotNull FMLLoadCompleteEvent e) { EVENTS.add("done"); }
        @Override public void serverAboutToStart(@NotNull FMLServerAboutToStartEvent e) { EVENTS.add("sas"); }
        @Override public void serverStarting(@NotNull FMLServerStartingEvent e) { EVENTS.add("sg"); }
        @Override public void serverStarted(@NotNull FMLServerStartedEvent e) { EVENTS.add("sd"); }
        @Override public void serverStopping(@NotNull FMLServerStoppingEvent e) { EVENTS.add("spg"); }
        @Override public void serverStopped(@NotNull FMLServerStoppedEvent e) { EVENTS.add("spd"); }
        @Override public boolean processIMC(@NotNull FMLInterModComms.IMCMessage msg) { return true; }
    }
    @GregTechModule(moduleID = "extra", containerID = "utmod", name = "Extra", modDependencies = "mc", description = "ex")
    public static class ExtraMod implements IGregTechModule {
        @Override public @NotNull Logger getLogger() { return LogManager.getLogger("ut-extra"); }
        @Override public @NotNull Set<ResourceLocation> getDependencyUids() {
            return Collections.singleton(new ResourceLocation("utmod", "missing"));
        }
    }
    @GregTechModule(moduleID = "core2", containerID = "utmod", name = "Core2", coreModule = true)
    public static class SecondCoreMod implements IGregTechModule {
        @Override public @NotNull Logger getLogger() { return LogManager.getLogger("ut-core2"); }
    }
    @GregTechModule(moduleID = "boom", containerID = "utmod", name = "Boom", coreModule = true)
    public static class BoomCoreMod implements IGregTechModule {
        @Override public @NotNull Logger getLogger() { return LogManager.getLogger("ut-boom"); }
        @Override public void construction(@NotNull FMLConstructionEvent e) { throw new IllegalStateException("x"); }
    }

    @Test
    void helperFormatsCommentsFindsUniqueCoreSortsAndCopiesLists() {
        String c = ModuleConfigHelper.formatModuleComment("d",
                Arrays.asList(new ResourceLocation("a", "b"), new ResourceLocation("c", "d")), new String[] { "m1", "m2" });
        assertTrue(c.contains("Module Dependencies: [ a:b, c:d ]") && c.contains("Mod Dependencies: [ m1, m2 ]"));
        assertFalse(ModuleConfigHelper.formatModuleComment("d", Collections.emptyList(), new String[0]).contains("Mod"));
        CoreMod core = new CoreMod(); ExtraMod extra = new ExtraMod();
        assertSame(core, ModuleConfigHelper.findUniqueCoreModule("utmod", Arrays.asList(extra, core)));
        assertThrows(IllegalStateException.class, () -> ModuleConfigHelper.findUniqueCoreModule("utmod", Collections.singletonList(extra)));
        assertThrows(IllegalStateException.class, () -> ModuleConfigHelper.findUniqueCoreModule("utmod", Arrays.asList(core, new SecondCoreMod())));
        assertEquals(Arrays.asList(core, extra), ModuleConfigHelper.sortModulesByAnnotation(Arrays.asList(extra, core)));
        List<IGregTechModule> original = new ArrayList<>(Arrays.asList(extra, core));
        Map<String, List<IGregTechModule>> byC = Collections.singletonMap("utmod", original);
        List<ResourceLocation> skipped = new ArrayList<>();
        Map<ResourceLocation, Set<ResourceLocation>> deps = new LinkedHashMap<>();
        List<IModuleContainer> cs = Collections.singletonList(new TestContainer());
        assertThrows(IllegalStateException.class, () -> ModuleConfigHelper.resolveEnabledModules(
                Arrays.asList(new TestContainer(), new TestContainer()), byC, m -> true, new ArrayList<>(), new LinkedHashMap<>()));
        Map<ResourceLocation, IGregTechModule> ord = ModuleConfigHelper.resolveEnabledModules(cs, byC, m -> m == core, skipped, deps);
        assertEquals(Arrays.asList(extra, core), original);
        assertSame(core, ord.get(new ResourceLocation("utmod", "core")));
        skipped.clear(); deps.clear();
        ModuleConfigHelper.resolveEnabledModules(cs, byC, m -> true, skipped, deps);
        assertEquals(Collections.singletonList(new ResourceLocation("utmod", "extra")), skipped);
    }

    @Test
    void registerContainerValidatesNullEmptyDuplicateAndConflict() {
        ModuleManager mgr = new ModuleManager();
        assertThrows(NullPointerException.class, () -> mgr.registerContainer(null));
        IModuleContainer emptyId = () -> "";
        assertThrows(IllegalArgumentException.class, () -> mgr.registerContainer(emptyId));
        mgr.registerContainer(new TestContainer());
        mgr.registerContainer(new TestContainer());
        assertThrows(IllegalStateException.class, () -> mgr.registerContainer(new AltContainer()));
    }

    @Test
    void setupRunsLifecycleStagesProcessesImcAndIgnoresLateContainer(@TempDir Path tempDir) throws Exception {
        ASMDataTable table = Mockito.mock(ASMDataTable.class);
        Mockito.when(table.getAll(ModuleContainer.class.getCanonicalName())).thenReturn(
                Collections.singleton(asmData(TestContainer.class, Collections.emptyMap())));
        Set<ASMDataTable.ASMData> modData = new HashSet<>(Arrays.asList(
                asmData(CoreMod.class, Collections.singletonMap("moduleID", "core")),
                asmData(ExtraMod.class, Collections.singletonMap("moduleID", "extra"))));
        Mockito.when(table.getAll(GregTechModule.class.getCanonicalName())).thenReturn(modData);
        File prevHome = (File) FMLInjectionData.data()[6];
        setMcHome(tempDir.toFile());
        CoreMod.EVENTS.clear();
        try {
            ModuleManager mgr = new ModuleManager();
            mgr.setup(table, tempDir.toFile());
        assertTrue(mgr.isModuleEnabled(new ResourceLocation("utmod", "core")) && !mgr.isModuleEnabled(new ResourceLocation("utmod", "extra")));
        assertTrue(mgr.getStage() == ModuleStage.M_SETUP && mgr.hasPassedStage(ModuleStage.C_SETUP) && !mgr.hasPassedStage(ModuleStage.M_SETUP));
            mgr.registerContainer(() -> "late");
            runAllLifecycleHooks(mgr);
            mgr.processIMC(Collections.singletonList(null));
            assertEquals(Arrays.asList("c", "rp", "pre", "init", "post", "done", "sas", "sg", "sd", "spg", "spd"), CoreMod.EVENTS);
            String cfg = new String(Files.readAllBytes(tempDir.resolve("gregtech/modules.cfg")), StandardCharsets.UTF_8);
            assertTrue(cfg.contains("Module configuration file") && cfg.contains("Module Dependencies: [ utmod:missing ]"));
            assertTrue(ModuleManager.getInstance() != null && mgr.getLoadedContainer() == null);
        } finally {
            setMcHome(prevHome);
        }
    }

    private static void runAllLifecycleHooks(ModuleManager mgr) {
        mgr.onConstruction(Mockito.mock(FMLConstructionEvent.class)); mgr.onPreInit(Mockito.mock(FMLPreInitializationEvent.class));
        mgr.onInit(Mockito.mock(FMLInitializationEvent.class)); mgr.onPostInit(Mockito.mock(FMLPostInitializationEvent.class));
        mgr.onLoadComplete(Mockito.mock(FMLLoadCompleteEvent.class)); mgr.onServerAboutToStart(Mockito.mock(FMLServerAboutToStartEvent.class));
        mgr.onServerStarting(Mockito.mock(FMLServerStartingEvent.class)); mgr.onServerStarted(Mockito.mock(FMLServerStartedEvent.class));
        mgr.onServerStopping(Mockito.mock(FMLServerStoppingEvent.class)); mgr.onServerStopped(Mockito.mock(FMLServerStoppedEvent.class));
    }

    @Test
    void lifecycleClearsLoadedContainerWhenModuleThrows(@TempDir Path tempDir) throws Exception {
        ASMDataTable table = Mockito.mock(ASMDataTable.class);
        Mockito.when(table.getAll(ModuleContainer.class.getCanonicalName())).thenReturn(
                Collections.singleton(asmData(TestContainer.class, Collections.emptyMap())));
        Mockito.when(table.getAll(GregTechModule.class.getCanonicalName())).thenReturn(
                Collections.singleton(asmData(BoomCoreMod.class, Collections.singletonMap("moduleID", "boom"))));
        File prevHome = (File) FMLInjectionData.data()[6];
        setMcHome(tempDir.toFile());
        try {
            ModuleManager mgr = new ModuleManager();
            mgr.setup(table, tempDir.toFile());
            assertThrows(IllegalStateException.class,
                    () -> mgr.onConstruction(Mockito.mock(FMLConstructionEvent.class)));
            assertNull(mgr.getLoadedContainer());
        } finally {
            setMcHome(prevHome);
        }
    }

    private static void setMcHome(File home) throws Exception {
        Method build = FMLInjectionData.class.getDeclaredMethod("build", File.class, LaunchClassLoader.class);
        build.setAccessible(true);
        build.invoke(null, home, null);
    }

    private static ASMDataTable.ASMData asmData(Class<?> clazz, Map<String, Object> info) {
        return new ASMDataTable.ASMData(null, null, clazz.getName(), null, new HashMap<>(info));
    }
}
