package gregtech.common.wireless;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.wireless.WirelessComputationView;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WirelessComputationServiceEdgeTest {

    private static final UUID OWNER = new UUID(0L, 1001L);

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
        WirelessTeamResolver.clearOverrides();
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        WirelessComputationSavedData.clearInstance();
    }

    @Test
    void lifecycleEventsIgnoreRemoteAndNonOverworldWorlds() {
        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        LongDistanceTestWorld nether = new LongDistanceTestWorld(false);
        nether.provider.setDimension(-1);

        savedData.getOrCreateNetwork(OWNER, "Team").getChannel(0).setName("Dirty");
        service.onWorldLoad(new WorldEvent.Load(remote));
        service.onWorldLoad(new WorldEvent.Load(nether));
        service.onWorldUnload(new WorldEvent.Unload(remote));
        service.onWorldUnload(new WorldEvent.Unload(nether));

        assertSame(service, WirelessComputationServiceImpl.getInstance());
        assertSame(service, WirelessComputationServiceImpl.getService());
        assertEquals(0, savedData.markDirtyCalls);
    }

    @Test
    void worldUnloadFlushesDirtyNetworksAndHandlesNullSavedData() {
        WirelessComputationNetwork net = savedData.getOrCreateNetwork(OWNER, "Team");
        net.getChannel(0).setName("Unloaded");
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        assertEquals(1, savedData.markDirtyCalls);
        assertNull(WirelessComputationSavedData.getInstance());
        assertNull(WirelessComputationServiceImpl.getInstance());

        service.onWorldUnload(new WorldEvent.Unload(overworld));
        assertEquals(1, savedData.markDirtyCalls);
    }

    @Test
    void onServerTickIgnoresStartPhaseAndNullSavedDataAndMarksDirtyOnEnd() {
        WirelessComputationNetwork net = savedData.getOrCreateNetwork(OWNER, "Team");
        net.getChannel(0).setName("Ticked");

        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertEquals(0L, service.getServerTick());
        assertEquals(0, savedData.markDirtyCalls);

        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertEquals(1L, service.getServerTick());
        assertEquals(1, savedData.markDirtyCalls);

        service.onWorldUnload(new WorldEvent.Unload(overworld));
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertEquals(0L, service.getServerTick());
    }

    @Test
    void queriesReturnEmptyWhenSavedDataNetworkOrChannelIsMissing() {
        assertTrue(service.getView(OWNER, 0).isEmpty());
        assertTrue(service.getChannels(OWNER).isEmpty());

        int ch1 = service.createChannel(OWNER, "Extra");
        assertTrue(service.getView(OWNER, 99).isEmpty());
        assertEquals(2, service.getChannels(OWNER).size());
        WirelessComputationView view = service.getView(OWNER, ch1);
        assertEquals(ch1, view.getChannelId());
        assertEquals("Extra", view.getNetworkName());

        service.onWorldUnload(new WorldEvent.Unload(overworld));
        assertTrue(service.getView(OWNER, 0).isEmpty());
        assertTrue(service.getChannels(OWNER).isEmpty());
    }

    @Test
    void channelCrudHandlesNullActorMissingTargetsAndClearsChannelDirtyFlag() {
        assertEquals(-1, service.createChannel(null, "NoActor"));
        assertFalse(service.renameChannel(OWNER, 0, "MissingNet"));
        assertFalse(service.deleteChannel(OWNER, 0));

        int ch1 = service.createChannel(OWNER, "One");
        assertEquals(1, savedData.markDirtyCalls);
        savedData.reset();
        assertFalse(service.renameChannel(OWNER, 99, "MissingCh"));
        assertFalse(service.deleteChannel(OWNER, 99));
        assertTrue(service.renameChannel(OWNER, ch1, "Renamed"));
        assertEquals(1, savedData.markDirtyCalls);
        assertFalse(savedData.getNetwork(OWNER).getChannel(ch1).checkAndClearDirty());
        savedData.reset();
        assertTrue(service.deleteChannel(OWNER, ch1));
        assertEquals(1, savedData.markDirtyCalls);

        service.onWorldUnload(new WorldEvent.Unload(overworld));
        assertEquals(-1, service.createChannel(OWNER, "NoData"));
    }

    @Test
    void registerProviderAvoidsLeakingNetworkForMissingNonDefaultChannel() {
        IOpticalComputationProvider provider = mock(IOpticalComputationProvider.class);

        service.registerProvider(null, 0, "nullActor", GTValues.IV, 0, 1L, provider);
        service.registerProvider(OWNER, 99, "missingCh", GTValues.IV, 0, 1L, provider);
        assertNull(savedData.getNetwork(OWNER));
        assertEquals(0, savedData.markDirtyCalls);

        service.registerProvider(OWNER, 0, "ok", GTValues.IV, 0, 1L, provider);
        assertEquals(1, service.getView(OWNER, 0).getNodeCount());
        service.registerProvider(OWNER, 99, "missingOnExisting", GTValues.IV, 0, 2L, provider);
        assertEquals(1, service.getView(OWNER, 0).getNodeCount());

        service.onWorldUnload(new WorldEvent.Unload(overworld));
        service.registerProvider(OWNER, 0, "noData", GTValues.IV, 0, 3L, provider);
    }

    @Test
    void unregisterProviderVariantsAndRequestCWUtEnforceGuardsAndIdentity() {
        IOpticalComputationProvider providerA = mock(IOpticalComputationProvider.class);
        IOpticalComputationProvider providerB = mock(IOpticalComputationProvider.class);
        when(providerA.requestCWUt(anyInt(), anyBoolean(), any())).thenReturn(24);

        assertEquals(0, service.requestCWUt(OWNER, 0, 0, false, new ArrayList<>()));
        assertEquals(0, service.requestCWUt(OWNER, 0, 16, false, new ArrayList<>()));
        assertFalse(service.unregisterProvider(OWNER, 0, "k", providerA));
        assertFalse(service.unregisterProviderFromNetwork(null, 0, "k", providerA));
        service.unregisterProvider(OWNER, 0, "k");

        service.registerProvider(OWNER, 0, "k", GTValues.IV, 0, 1L, providerA);
        assertEquals(0, service.requestCWUt(OWNER, 99, 16, false, new ArrayList<>()));
        assertEquals(16, service.requestCWUt(OWNER, 0, 16, false, new ArrayList<>()));
        assertFalse(service.unregisterProvider(OWNER, 99, "k", providerA));
        assertFalse(service.unregisterProvider(OWNER, 0, "k", providerB));
        assertTrue(service.unregisterProvider(OWNER, 0, "k", providerA));
        service.unregisterProvider(OWNER, 99, "missing");

        service.onWorldUnload(new WorldEvent.Unload(overworld));
        assertFalse(service.unregisterProviderFromNetwork(OWNER, 0, "k", providerA));
    }

    @Test
    void staleNodeCleanupUsesSubtractionThreshold() {
        IOpticalComputationProvider provider = mock(IOpticalComputationProvider.class);
        service.registerProvider(OWNER, 0, "k", GTValues.IV, 0, 1L, provider);
        for (int i = 0; i < 100; i++) service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertEquals(1, service.getView(OWNER, 0).getNodeCount());
        for (int i = 0; i < 100; i++) service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertEquals(1, service.getView(OWNER, 0).getNodeCount());
        for (int i = 0; i < 100; i++) service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertEquals(0, service.getView(OWNER, 0).getNodeCount());
    }

    private static final class CountingComputeSavedData extends WirelessComputationSavedData {
        int markDirtyCalls;
        @Override public void markDirty() { markDirtyCalls++; setDirty(true); }
        void reset() { markDirtyCalls = 0; setDirty(false); }
    }
}
