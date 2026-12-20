package gregtech.api.util;

import gregtech.api.util.world.DummyWorld;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchedulerAndCounterTest {

    private HeadlessServerWorld world;

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @AfterEach
    void cleanup() {
        if (world != null) {
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
            world = null;
        }
    }

    @Test
    void perTickIntCounterTracksCurrentLastGapAndNullWorld() {
        PerTickIntCounter counter = new PerTickIntCounter(5);
        assertEquals(5, counter.get(null));
        world = new HeadlessServerWorld();
        assertEquals(5, counter.get(world));
        counter.increment(world, 3);
        assertEquals(8, counter.get(world));
        world.setTotalWorldTime(1L);
        assertEquals(5, counter.get(world));
        assertEquals(8, counter.getLast(world));
        world.setTotalWorldTime(2L);
        counter.increment(world, 3);
        assertEquals(8, counter.get(world));
        world.setTotalWorldTime(3L);
        counter.set(world, 12);
        assertEquals(12, counter.get(world));
        world.setTotalWorldTime(5L);
        assertEquals(5, counter.getLast(world));
    }

    @Test
    void taskSchedulerRunsRecursiveTasksAndRespectsPhase() {
        world = new HeadlessServerWorld();
        List<String> log = new ArrayList<>();
        assertTrue(TaskScheduler.isPreviewWorld(DummyWorld.class));
        assertFalse(TaskScheduler.isPreviewWorld(HeadlessServerWorld.class));
        TaskScheduler.scheduleTask(world, () -> {
            log.add("first");
            TaskScheduler.scheduleTask(world, () -> {
                log.add("second");
                return false;
            });
            return false;
        });
        assertNotNull(TaskScheduler.get(world));
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.END, world));
        assertTrue(log.isEmpty());
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(Arrays.asList("first", "second"), log);
    }

    @Test
    void taskSchedulerResetsRunningAfterExceptionAndUnloads() {
        world = new HeadlessServerWorld();
        List<String> log = new ArrayList<>();
        TaskScheduler.scheduleTask(world, () -> {
            throw new IllegalStateException("boom");
        });
        assertThrows(IllegalStateException.class,
                () -> TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world)));
        TaskScheduler.get(world).unload();
        TaskScheduler.scheduleTask(world, () -> {
            log.add("after");
            return false;
        });
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(Collections.singletonList("after"), log);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertNull(TaskScheduler.get(world));
    }

    @Test
    void taskSchedulerHandlesRepeatingTaskAndUnloadClearsPending() {
        world = new HeadlessServerWorld();
        int[] runs = { 0 };
        TaskScheduler.scheduleTask(world, () -> ++runs[0] < 2);
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(1, runs[0]);
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(2, runs[0]);
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(2, runs[0]);
        TaskScheduler.scheduleTask(world, () -> {
            runs[0]++;
            TaskScheduler.scheduleTask(world, () -> { runs[0] += 10; return false; });
            return false;
        });
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        TaskScheduler.get(world).unload();
        TaskScheduler.onWorldTick(new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world));
        assertEquals(3, runs[0]);
    }

    @Test
    void gtControlledRegistryRejectsDuplicateIdWithoutCorruptingMaps() {
        GTControlledRegistry<ResourceLocation, String> reg = new GTControlledRegistry<>(10);
        assertTrue(reg.isFrozen());
        assertThrows(UnsupportedOperationException.class, () -> reg.putObject(new ResourceLocation("gt:a"), "a"));
        assertThrows(IndexOutOfBoundsException.class, () -> reg.register(-1, new ResourceLocation("gt:a"), "a"));
        assertThrows(IndexOutOfBoundsException.class, () -> reg.register(10, new ResourceLocation("gt:a"), "a"));
        ResourceLocation k1 = new ResourceLocation("gt:one");
        ResourceLocation k2 = new ResourceLocation("gt:two");
        reg.register(3, k1, "one");
        assertEquals(3, reg.getIdByObjectName(k1));
        assertEquals(0, reg.getIdByObjectName(k2));
        assertThrows(IllegalArgumentException.class, () -> reg.register(3, k2, "two"));
        assertNull(reg.getObject(k2));
        assertEquals("one", reg.getObjectById(3));
        assertFalse(reg.getKeys().contains(k2));
    }
}
