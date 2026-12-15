package gregtech.gametest;

import gregtech.api.util.GTLog;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.discovery.ASMDataTable;
import net.minecraftforge.fml.common.event.FMLConstructionEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import com.google.common.base.Throwables;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

@Mod(modid = "gregtech_gametest", name = "GregTech GameTest", version = "1", dependencies = "required-after:gregtech",
     acceptableRemoteVersions = "*", serverSideOnly = true)
public final class GTGameTestRunner {

    private final List<Method> tests = new ArrayList<>();
    private final List<Result> results = new ArrayList<>();
    private ASMDataTable scan;
    private MinecraftServer server;
    private GTGameTestHelper helper;
    private final LongSet preSaveQueuedChunks = new LongOpenHashSet();
    private boolean saveQueuedActivePlot;
    private int exitCode;

    @Mod.EventHandler
    public void collect(FMLConstructionEvent event) {
        if (Boolean.getBoolean("gt.gametest")) {
            scan = event.getASMHarvestedData();
        }
    }

    @Mod.EventHandler
    public void start(FMLServerStartedEvent event) {
        if (!Boolean.getBoolean("gt.gametest")) return;

        server = FMLCommonHandler.instance().getMinecraftServerInstance();
        try {
            discover();
        } catch (ClassNotFoundException | LinkageError | RuntimeException failure) {
            results.add(new Result("gametest.discovery", null, failure));
            finish();
            return;
        }
        MinecraftForge.EVENT_BUS.register(this);
        GTLog.logger.info("Discovered {} GameTests", tests.size());
    }

    private void discover() throws ClassNotFoundException {
        Set<String> classes = new LinkedHashSet<>();
        for (ASMDataTable.ASMData entry : scan.getAll(GTGameTest.class.getName())) {
            classes.add(entry.getClassName());
        }
        for (String name : classes) {
            Class<?> type = Class.forName(name, false, getClass().getClassLoader());
            for (Method method : type.getDeclaredMethods()) {
                GTGameTest test = method.getAnnotation(GTGameTest.class);
                if (test == null) continue;
                if (!Modifier.isPublic(type.getModifiers()) || !Modifier.isPublic(method.getModifiers()) ||
                        !Modifier.isStatic(method.getModifiers()) || method.getReturnType() != void.class ||
                        method.getParameterCount() != 1 || method.getParameterTypes()[0] != GTGameTestHelper.class ||
                        test.timeoutTicks() < 1 || test.batch().trim().isEmpty()) {
                    throw new IllegalStateException("Invalid GameTest declaration: " + method);
                }
                tests.add(method);
            }
        }
        if (tests.isEmpty()) {
            throw new IllegalStateException("No @GTGameTest methods discovered");
        }
        tests.sort(Comparator.comparing(GTGameTestRunner::testName));
    }

    @SubscribeEvent
    public void beforeWorldSave(WorldEvent.Save event) {
        if (helper == null || event.getWorld() != helper.world()) return;
        ChunkProviderServer provider = helper.world().getChunkProvider();
        preSaveQueuedChunks.clear();
        int baseX = helper.origin().getX() >> 4;
        int baseZ = helper.origin().getZ() >> 4;
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                long key = ChunkPos.asLong(baseX + dx, baseZ + dz);
                Chunk chunk = provider.loadedChunks.get(key);
                if (chunk != null && chunk.unloadQueued) {
                    preSaveQueuedChunks.add(key);
                }
            }
        }
        saveQueuedActivePlot = true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void restoreActivePlotAfterAutosave(TickEvent.ServerTickEvent event) {
        if (!saveQueuedActivePlot) return;
        saveQueuedActivePlot = false;
        if (helper == null) {
            preSaveQueuedChunks.clear();
            return;
        }
        ChunkProviderServer provider = helper.world().getChunkProvider();
        int baseX = helper.origin().getX() >> 4;
        int baseZ = helper.origin().getZ() >> 4;
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                long key = ChunkPos.asLong(baseX + dx, baseZ + dz);
                if (preSaveQueuedChunks.contains(key)) continue;
                Chunk chunk = provider.loadedChunks.get(key);
                if (chunk != null) {
                    chunk.unloadQueued = false;
                    provider.droppedChunks.remove(key);
                }
            }
        }
        preSaveQueuedChunks.clear();
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        int index = results.size();
        Method method = tests.get(index);
        Throwable failure = null;
        try {
            if (helper == null) {
                // Keep fixtures outside the spawn chunks so a test can freely unload either half of its plot.
                BlockPos origin = new BlockPos(1024 + 32 * (index % 32), 64, 1024 + 32 * (index / 32));
                helper = new GTGameTestHelper(server.getWorld(0), origin);
                // WorldServer stops ticking tile entities after 300 ticks without a player.
                helper.world().resetUpdateEntityTick();
                method.invoke(null, helper);
            }
            helper.advance();
            int timeout = method.getAnnotation(GTGameTest.class).timeoutTicks();
            if (!helper.isComplete() && helper.tick() >= timeout) {
                helper.fail("Timed out after " + timeout + " ticks");
            }
        } catch (InvocationTargetException exception) {
            failure = exception.getCause();
        } catch (ReflectiveOperationException | AssertionError | RuntimeException | LinkageError exception) {
            failure = exception;
        }
        if (failure != null || helper.isComplete()) {
            Result result = new Result(testName(method), helper, failure);
            results.add(result);
            helper = null;
            saveQueuedActivePlot = false;
            preSaveQueuedChunks.clear();
            if (results.size() == tests.size()) {
                MinecraftForge.EVENT_BUS.unregister(this);
                finish();
            }
        }
    }

    private static String testName(Method method) {
        return method.getAnnotation(GTGameTest.class).batch() + "." +
                method.getDeclaringClass().getSimpleName() + "." + method.getName();
    }

    private void finish() {
        int failures = 0;
        int errors = 0;
        for (Result result : results) {
            if (result.failure instanceof AssertionError) failures++;
            else if (result.failure != null) errors++;
        }
        exitCode = failures + errors == 0 ? 0 : 1;
        GTLog.logger.info("GameTests complete: {} tests, {} failures, {} errors", results.size(), failures, errors);
        try {
            writeReport(failures, errors);
        } catch (IOException | XMLStreamException exception) {
            exitCode = 1;
            GTLog.logger.error("Could not write GameTest report", exception);
        } finally {
            server.initiateShutdown();
        }
    }

    private void writeReport(int failures, int errors) throws IOException, XMLStreamException {
        Path report = Paths.get(System.getProperty("gt.gametest.report"));
        Files.createDirectories(report.getParent());
        try (OutputStream output = Files.newOutputStream(report)) {
            XMLStreamWriter xml = XMLOutputFactory.newFactory().createXMLStreamWriter(output, "UTF-8");
            try {
                xml.writeStartDocument("UTF-8", "1.0");
                xml.writeStartElement("testsuite");
                xml.writeAttribute("name", "gametest");
                xml.writeAttribute("tests", Integer.toString(results.size()));
                xml.writeAttribute("failures", Integer.toString(failures));
                xml.writeAttribute("errors", Integer.toString(errors));
                xml.writeAttribute("skipped", "0");
                for (Result result : results) {
                    xml.writeStartElement("testcase");
                    xml.writeAttribute("classname", "gregtech.gametest");
                    xml.writeAttribute("name", result.name);
                    xml.writeAttribute("time", Double.toString(result.seconds));
                    if (result.failure != null) {
                        xml.writeStartElement(result.failure instanceof AssertionError ? "failure" : "error");
                        xml.writeAttribute("type", result.failure.getClass().getName());
                        xml.writeAttribute("message", result.location + " " + result.failure);
                        xml.writeCharacters(result.location + "\n" + Throwables.getStackTraceAsString(result.failure));
                        xml.writeEndElement();
                    }
                    xml.writeEndElement();
                }
                xml.writeEndElement();
                xml.writeEndDocument();
            } finally {
                xml.close();
            }
        }
    }

    @Mod.EventHandler
    public void stopped(FMLServerStoppedEvent event) {
        // The dedicated server has flushed its world by this event and defaults to exit(0).
        if (exitCode != 0) FMLCommonHandler.instance().exitJava(exitCode, false);
    }

    private static final class Result {

        final String name;
        final double seconds;
        final String location;
        final Throwable failure;

        Result(String name, GTGameTestHelper helper, Throwable failure) {
            this.name = name;
            this.failure = failure;
            this.seconds = helper == null ? 0 : (System.nanoTime() - helper.startedAt) / 1_000_000_000.0;
            this.location = helper == null ? "before setup" : helper.origin() + " tick " + helper.tick();
            if (failure == null) GTLog.logger.info("GameTest passed: {} at {}", name, location);
            else GTLog.logger.error("GameTest failed: {} at {}", name, location, failure);
        }
    }
}
