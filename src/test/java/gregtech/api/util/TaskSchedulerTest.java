package gregtech.api.util;

import gregtech.api.util.world.DummyWorld;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldServerMulti;

import com.cleanroommc.modularui.utils.fakeworld.SchemaWorld;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskSchedulerTest {

    @Test
    void distinguishesPreviewWorldsAndTheirSubclassesFromServerAndHeadlessWorlds() {
        assertTrue(TaskScheduler.isPreviewWorld(DummyWorld.class));
        assertTrue(TaskScheduler.isPreviewWorld(com.cleanroommc.modularui.utils.fakeworld.DummyWorld.class));
        assertTrue(TaskScheduler.isPreviewWorld(SchemaWorld.class));

        assertFalse(TaskScheduler.isPreviewWorld(WorldServer.class));
        assertFalse(TaskScheduler.isPreviewWorld(WorldServerMulti.class));
        assertFalse(TaskScheduler.isPreviewWorld(HeadlessServerWorld.class));
        assertFalse(TaskScheduler.isPreviewWorld(QueuedUnloadTestWorld.class));
    }
}
