package gregtech.common.wireless;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class WirelessComputationChannelServiceTest {

    private static final UUID OWNER = new UUID(0L, 601L);

    private LongDistanceTestWorld overworld;
    private CountingComputeSavedData savedData;
    private WirelessComputationServiceImpl service;

    @BeforeEach
    void setUp() {
        overworld = new LongDistanceTestWorld(false);
        savedData = new CountingComputeSavedData();
        overworld.setData(WirelessComputationSavedData.DATA_NAME, savedData);
        service = new WirelessComputationServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(overworld));
        WirelessTeamResolver.setOverride(OWNER, OWNER);
        savedData.reset();
    }

    @AfterEach
    void tearDown() {
        WirelessTeamResolver.removeOverride(OWNER);
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        WirelessComputationSavedData.clearInstance();
    }

    @Test
    void registerNodeTouchesInPlaceRecalculatesTierCapacityAndStaysClean() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        IOpticalComputationProvider providerA = mock(IOpticalComputationProvider.class);
        IOpticalComputationProvider providerB = mock(IOpticalComputationProvider.class);

        assertTrue(channel.registerNode("uplink:0:1", GTValues.IV, 0, 1L, providerA, 100L));
        ComputationNode initial = channel.getNodes().iterator().next();
        assertEquals(GTValues.CWT[GTValues.IV], channel.getMaxCWUt());
        assertFalse(channel.checkAndClearDirty());

        assertFalse(channel.registerNode("uplink:0:1", GTValues.IV, 0, 1L, providerA, 120L));
        ComputationNode renewed = channel.getNodes().iterator().next();
        assertSame(initial, renewed);
        assertEquals(120L, renewed.getLastSeen());
        assertFalse(channel.checkAndClearDirty());

        assertFalse(channel.registerNode("uplink:0:1", GTValues.LuV, 0, 1L, providerB, 140L));
        assertEquals(GTValues.CWT[GTValues.LuV], channel.getMaxCWUt());
        assertFalse(channel.unregisterNode("uplink:0:1", providerA));
        assertEquals(1, channel.getNodeCount());
        assertTrue(channel.touchNode("uplink:0:1", 160L));
        assertFalse(channel.checkAndClearDirty());

        assertEquals(1, channel.removeStaleNodes(200L));
        assertEquals(0, channel.getMaxCWUt());
        assertFalse(channel.checkAndClearDirty());
    }

    @Test
    void runtimeNodeOpsDoNotMarkSavedDataDirtyAfterFirstCreate() {
        IOpticalComputationProvider providerA = mock(IOpticalComputationProvider.class);
        IOpticalComputationProvider providerB = mock(IOpticalComputationProvider.class);

        service.registerProvider(OWNER, 0, "uplink:0:1", GTValues.IV, 0, 1L, providerA);
        assertEquals(1, savedData.markDirtyCalls);
        savedData.reset();

        service.registerProvider(OWNER, 0, "uplink:0:1", GTValues.IV, 0, 1L, providerA);
        service.registerProvider(OWNER, 0, "uplink:0:2", GTValues.LuV, 0, 2L, providerB);
        service.unregisterProvider(OWNER, 0, "uplink:0:2");
        assertEquals(0, savedData.markDirtyCalls);

        for (int i = 0; i < 300; i++) {
            service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        }
        assertEquals(0, service.getView(OWNER, 0).getNodeCount());
        assertEquals(0, savedData.markDirtyCalls);
    }

    @Test
    void persistentChannelCrudMarksSavedDataDirty() {
        int ch1 = service.createChannel(OWNER, "Compute-1");
        assertTrue(ch1 > 0);
        assertEquals(1, savedData.markDirtyCalls);

        savedData.reset();
        assertTrue(service.renameChannel(OWNER, ch1, "Compute-Primary"));
        assertEquals(1, savedData.markDirtyCalls);

        savedData.reset();
        assertTrue(service.deleteChannel(OWNER, ch1));
        assertEquals(1, savedData.markDirtyCalls);
    }

    @Test
    void channelRequestBreaksCyclesWithArrayListSeenAndPreservesOtherNodes() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        IOpticalComputationProvider cyclic = new IOpticalComputationProvider() {
            @Override
            public int requestCWUt(int cwut, boolean simulate, @NotNull Collection<IOpticalComputationProvider> seen) {
                if (!seen.contains(this)) seen.add(this);
                return channel.requestCWUt(cwut, simulate, seen);
            }

            @Override
            public int getMaxCWUt(@NotNull Collection<IOpticalComputationProvider> seen) {
                return 0;
            }

            @Override
            public boolean canBridge(@NotNull Collection<IOpticalComputationProvider> seen) {
                return true;
            }
        };
        IOpticalComputationProvider healthy = new IOpticalComputationProvider() {
            @Override
            public int requestCWUt(int cwut, boolean simulate, @NotNull Collection<IOpticalComputationProvider> seen) {
                if (!seen.contains(this)) seen.add(this);
                return Math.min(cwut, 64);
            }

            @Override
            public int getMaxCWUt(@NotNull Collection<IOpticalComputationProvider> seen) {
                return 64;
            }

            @Override
            public boolean canBridge(@NotNull Collection<IOpticalComputationProvider> seen) {
                return true;
            }
        };

        channel.registerNode("uplink:0:1", GTValues.IV, 0, 1L, cyclic, 0L);
        channel.registerNode("uplink:0:2", GTValues.IV, 0, 2L, healthy, 0L);

        assertEquals(64, channel.requestCWUt(128, false, new ArrayList<>()));
        assertEquals(64, channel.requestCWUt(128, true, new ArrayList<>()));
    }

    private static final class CountingComputeSavedData extends WirelessComputationSavedData {

        int markDirtyCalls;

        @Override
        public void markDirty() {
            markDirtyCalls++;
            setDirty(true);
        }

        void reset() {
            markDirtyCalls = 0;
            setDirty(false);
        }
    }
}
