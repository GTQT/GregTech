package gregtech.common.pipelike.heat.tile;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatConductorLightBandTest {

    @Test
    void sameBandChangesPersistWithoutLightingOrPacketsUntilAmbient() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        CountingConductor pipe = new CountingConductor();
        world.putTile(new BlockPos(1, 64, 1), pipe);

        for (int temperature : new int[] { 450, 501, 550, 599 }) {
            pipe.setTemperature(temperature);
            assertEquals(temperature, pipe.getTemperature());
            assertNull(pipe.getUpdatePacket());
        }
        assertEquals(4, pipe.dirtyCalls);
        assertEquals(0, world.lightChecks);

        pipe.setTemperature(293);
        assertEquals(293, pipe.getTemperature());
        assertNotNull(pipe.getUpdatePacket());
        assertEquals(0, world.lightChecks);
        pipe.setTemperature(293);
        assertNull(pipe.getUpdatePacket());
        assertEquals(5, pipe.dirtyCalls);
    }

    @Test
    void serverRelightsAndSendsOnlyOncePerCrossingInEitherDirection() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        TestConductor pipe = new TestConductor(2200, 100, 0.0f);
        world.putTile(new BlockPos(1, 64, 1), pipe);
        pipe.setTemperature(600);
        assertEquals(1, world.lightChecks);
        assertNotNull(pipe.getUpdatePacket());
        pipe.setTemperature(699);
        assertEquals(1, world.lightChecks);
        assertNull(pipe.getUpdatePacket());

        pipe.setTemperature(2000);
        assertEquals(2, world.lightChecks);
        assertNotNull(pipe.getUpdatePacket());
        pipe.setTemperature(2200);
        assertEquals(2, world.lightChecks);
        assertNull(pipe.getUpdatePacket());
        pipe.setTemperature(293);
        assertEquals(3, world.lightChecks);
        assertNotNull(pipe.getUpdatePacket());
    }

    @Test
    void clientStoresEveryPacketButRelightsOnlyOnBandChanges() {
        QueuedUnloadTestWorld client = new QueuedUnloadTestWorld(true);
        TestConductor pipe = new TestConductor(2200, 100, 0.0f);
        client.putTile(new BlockPos(1, 64, 1), pipe);
        int[] temperatures = { 450, 501, 550, 600, 699, 700, 700, 599, 293 };
        int[] checks = { 0, 0, 0, 1, 1, 2, 2, 3, 3 };
        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
        try {
            for (int i = 0; i < temperatures.length; i++) {
                buffer.writeVarInt(temperatures[i]);
                pipe.receiveCustomData(GregtechDataCodes.CONDUCTOR_TEMPERATURE, buffer);
                assertEquals(temperatures[i], pipe.getTemperature());
                assertEquals(checks[i], client.lightChecks);
                assertNull(pipe.getUpdatePacket());
            }
        } finally {
            buffer.release();
        }
    }

    private static final class CountingConductor extends TestConductor {

        private int dirtyCalls;

        private CountingConductor() {
            super(2200, 100, 0.0f);
        }

        @Override
        public void markDirty() {
            dirtyCalls++;
            super.markDirty();
        }
    }
}
