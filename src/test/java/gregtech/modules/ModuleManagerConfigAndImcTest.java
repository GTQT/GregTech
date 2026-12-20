package gregtech.modules;

import gregtech.api.modules.GregTechModule;
import gregtech.api.modules.IGregTechModule;
import gregtech.api.modules.IModuleContainer;
import gregtech.api.modules.ModuleContainer;

import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.discovery.ASMDataTable;
import net.minecraftforge.fml.common.event.FMLConstructionEvent;
import net.minecraftforge.fml.common.event.FMLInterModComms;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleManagerConfigAndImcTest {

    @ModuleContainer public static class CfgContainer implements IModuleContainer {
        @Override public String getID() { return "utcfg"; }
    }

    @GregTechModule(moduleID = "core", containerID = "utcfg", name = "Core", coreModule = true)
    public static class CfgCore implements IGregTechModule {
        static ModuleManager active;
        static IModuleContainer seenContainer;
        static boolean imcCalled;
        static boolean consumeImc = true;
        @Override public @NotNull Logger getLogger() { return LogManager.getLogger("ut-cfg-core"); }
        @Override public void construction(@NotNull FMLConstructionEvent e) {
            seenContainer = active.getLoadedContainer();
        }
        @Override public boolean processIMC(@NotNull FMLInterModComms.IMCMessage msg) {
            imcCalled = true;
            return consumeImc;
        }
    }

    @GregTechModule(moduleID = "opt", containerID = "utcfg", name = "Opt")
    public static class CfgOpt implements IGregTechModule {
        static boolean imcCalled;
        @Override public @NotNull Logger getLogger() { return LogManager.getLogger("ut-cfg-opt"); }
        @Override public boolean processIMC(@NotNull FMLInterModComms.IMCMessage msg) {
            imcCalled = true;
            return false;
        }
    }

    @Test
    void respectsDisabledConfigFlagExposesLoadedContainerAndShortCircuitsImc(@TempDir Path tempDir) throws Exception {
        Path cfgDir = tempDir.resolve("gregtech");
        Files.createDirectories(cfgDir);
        Files.write(cfgDir.resolve("modules.cfg"),
                "modules {\n    B:\"utcfg:opt\"=false\n}\n".getBytes(StandardCharsets.UTF_8));
        ASMDataTable table = tableFor(CfgCore.class, CfgOpt.class);
        File prevHome = (File) FMLInjectionData.data()[6];
        setMcHome(tempDir.toFile());
        try {
            ModuleManager mgr = new ModuleManager();
            CfgCore.active = mgr; CfgCore.seenContainer = null; CfgCore.imcCalled = false; CfgCore.consumeImc = true; CfgOpt.imcCalled = false;
            mgr.setup(table, tempDir.toFile());
            assertTrue(mgr.isModuleEnabled(new ResourceLocation("utcfg", "core")));
            assertFalse(mgr.isModuleEnabled(new ResourceLocation("utcfg", "opt")));
            mgr.onConstruction(Mockito.mock(FMLConstructionEvent.class));
            assertNotNull(CfgCore.seenContainer);
            assertEquals("utcfg", CfgCore.seenContainer.getID());
            mgr.processIMC(Collections.singletonList(null));
            assertTrue(CfgCore.imcCalled && !CfgOpt.imcCalled);
        } finally {
            setMcHome(prevHome);
        }
    }

    @Test
    void processImcRunsSecondModuleWhenFirstDoesNotConsume(@TempDir Path tempDir) throws Exception {
        ASMDataTable table = tableFor(CfgCore.class, CfgOpt.class);
        File prevHome = (File) FMLInjectionData.data()[6];
        setMcHome(tempDir.toFile());
        try {
            ModuleManager mgr = new ModuleManager();
            CfgCore.active = mgr; CfgCore.imcCalled = false; CfgCore.consumeImc = false; CfgOpt.imcCalled = false;
            mgr.setup(table, tempDir.toFile());
            assertTrue(mgr.isModuleEnabled(new ResourceLocation("utcfg", "opt")));
            mgr.processIMC(Collections.singletonList(null));
            assertTrue(CfgCore.imcCalled && CfgOpt.imcCalled);
        } finally {
            setMcHome(prevHome);
        }
    }

    private static ASMDataTable tableFor(Class<?> c1, Class<?> c2) {
        ASMDataTable table = Mockito.mock(ASMDataTable.class);
        Mockito.when(table.getAll(ModuleContainer.class.getCanonicalName())).thenReturn(
                Collections.singleton(data(CfgContainer.class, Collections.emptyMap())));
        Set<ASMDataTable.ASMData> mods = new HashSet<>(Arrays.asList(
                data(c1, Collections.singletonMap("moduleID", "core")),
                data(c2, Collections.singletonMap("moduleID", "opt"))));
        Mockito.when(table.getAll(GregTechModule.class.getCanonicalName())).thenReturn(mods);
        return table;
    }

    private static ASMDataTable.ASMData data(Class<?> c, Map<String, Object> info) {
        return new ASMDataTable.ASMData(null, null, c.getName(), null, new HashMap<>(info));
    }

    private static void setMcHome(File home) throws Exception {
        Method build = FMLInjectionData.class.getDeclaredMethod("build", File.class, LaunchClassLoader.class);
        build.setAccessible(true);
        build.invoke(null, home, null);
    }
}
