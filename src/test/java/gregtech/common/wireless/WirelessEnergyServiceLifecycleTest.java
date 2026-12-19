package gregtech.common.wireless;

import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.api.wireless.WirelessNetworkView;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessEnergyServiceLifecycleTest {

    private static final UUID OWNER = new UUID(0L, 101L);

    private LongDistanceTestWorld overworld;
    private WirelessEnergyServiceImpl service;

    @BeforeEach
    void setUp() {
        overworld = new LongDistanceTestWorld(false);
        service = new WirelessEnergyServiceImpl();
        WirelessTeamResolver.setOverride(OWNER, OWNER);
    }

    @AfterEach
    void tearDown() {
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        WirelessEnergySavedData.clearInstance();
        WirelessTeamResolver.clearOverrides();
    }

    @Test
    void lifecycleEventsIgnoreRemoteAndNonOverworldWorlds() {
        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        HeadlessServerWorld nether = new HeadlessServerWorld();
        nether.provider.setDimension(-1);

        service.onWorldLoad(new WorldEvent.Load(remote));
        service.onWorldLoad(new WorldEvent.Load(nether));
        assertNull(WirelessEnergyServiceImpl.getInstance());
        assertNull(WirelessEnergyServiceImpl.getService());

        service.onWorldLoad(new WorldEvent.Load(overworld));
        assertSame(service, WirelessEnergyServiceImpl.getInstance());
        assertSame(service, WirelessEnergyServiceImpl.getService());

        service.onWorldUnload(new WorldEvent.Unload(remote));
        service.onWorldUnload(new WorldEvent.Unload(nether));
        assertSame(service, WirelessEnergyServiceImpl.getInstance());
    }

    @Test
    void mutationsMarkSavedDataDirtyEagerly() {
        SpySavedData spy = new SpySavedData();
        overworld.getMapStorage().setData(WirelessEnergySavedData.DATA_NAME, spy);
        service.onWorldLoad(new WorldEvent.Load(overworld));

        assertMarksDirty(spy, () -> assertTrue(service.insert(OWNER, 0, 100L, TransferContext.ADMIN).isSuccess()));
        int[] aux = new int[1];
        assertMarksDirty(spy, () -> aux[0] = service.createChannel(OWNER, "Aux"));
        assertMarksDirty(spy, () -> assertTrue(service.renameChannel(OWNER, aux[0], "Power")));
        assertMarksDirty(spy, () -> assertTrue(service.setWirelessCharging(OWNER, aux[0], true, 1)));
        assertMarksDirty(spy, () -> service.updateEndpoint(OWNER, aux[0], "k", "t", 0, 1L, true, false, 1L));
        assertMarksDirty(spy, () -> assertTrue(service.transfer(OWNER, 0, aux[0], BigInteger.TEN, TransferContext.ADMIN).isSuccess()));
        assertMarksDirty(spy, () -> assertTrue(service.extract(OWNER, aux[0], 5L, TransferContext.ADMIN).isSuccess()));
        assertMarksDirty(spy, () -> assertTrue(service.extractUpTo(OWNER, aux[0], 5L, TransferContext.ADMIN).isSuccess()));
        assertMarksDirty(spy, () -> assertTrue(service.deleteChannel(OWNER, aux[0])));
    }

    @Test
    void worldUnloadAndServerTickFlushDirectChannelDirtinessAndClearState() {
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        SpySavedData spy = new SpySavedData();
        overworld.getMapStorage().setData(WirelessEnergySavedData.DATA_NAME, spy);
        service.onWorldLoad(new WorldEvent.Load(overworld));
        WirelessTeamResolver.setOverride(OWNER, OWNER);
        int aux = service.createChannel(OWNER, "Aux");
        service.insert(OWNER, aux, 200L, TransferContext.ADMIN);
        spy.setDirty(false); spy.dirtyCalls = 0;

        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertEquals(0, spy.dirtyCalls);
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertEquals(1, spy.dirtyCalls);
        spy.setDirty(false);
        for (int i = 0; i < 19; i++) service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertEquals(1, spy.dirtyCalls);
        assertEquals(BigInteger.valueOf(200L), service.getView(OWNER, aux).getInputPerSecond());
        spy.setDirty(false);
        spy.getNetwork(OWNER).getChannel(aux).setName("Direct");
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        assertEquals(2, spy.dirtyCalls);
        assertNull(WirelessEnergySavedData.getInstance());
        assertNull(WirelessEnergyServiceImpl.getInstance());
        assertTrue(WirelessTeamResolver.getOverrides().isEmpty());
    }

    @Test
    void viewsAndChannelQueriesHandleNullMissingAndPopulatedStates() {
        assertTrue(service.getView(OWNER).isEmpty());
        assertTrue(service.getView(OWNER, 0).isEmpty());
        assertTrue(service.getChannels(OWNER).isEmpty());

        service.onWorldLoad(new WorldEvent.Load(overworld));
        assertTrue(service.getView(OWNER).isEmpty());
        assertTrue(service.getChannels(OWNER).isEmpty());

        int aux = service.createChannel(OWNER, "Aux");
        service.insert(OWNER, aux, 75L, TransferContext.ADMIN);
        assertTrue(service.getView(OWNER, 99).isEmpty());
        WirelessNetworkView view = service.getView(OWNER, aux);
        assertFalse(view.isEmpty());
        assertEquals(OWNER, view.getNetworkId());
        assertEquals(aux, view.getChannelId());
        assertEquals("Aux", view.getNetworkName());
        assertEquals(BigInteger.valueOf(75L), view.getStored());
        assertEquals(2, service.getChannels(OWNER).size());
    }

    @Test
    void channelCrudAndEndpointUpdatesHandleMissingAndValidState() {
        assertEquals(-1, service.createChannel(OWNER, "NoData"));
        service.onWorldLoad(new WorldEvent.Load(overworld));
        assertEquals(-1, service.createChannel(null, "NullActor"));
        assertFalse(service.renameChannel(OWNER, 0, "Miss"));
        assertFalse(service.deleteChannel(OWNER, 0));
        assertFalse(service.setWirelessCharging(OWNER, 0, true, 1));
        service.updateEndpoint(OWNER, 0, "k", "t", 0, 1L, true, false, 10L);

        int aux = service.createChannel(OWNER, "Aux");
        assertTrue(service.renameChannel(OWNER, aux, "Power"));
        assertFalse(service.renameChannel(OWNER, 99, "Miss"));
        assertFalse(service.setWirelessCharging(OWNER, 99, true, 1));
        assertTrue(service.setWirelessCharging(OWNER, aux, true, 2));
        service.updateEndpoint(OWNER, 99, "miss", "t", 0, 1L, true, false, 10L);
        service.updateEndpoint(OWNER, aux, "k1", "hatch", 0, 12L, true, false, 20L);
        assertNotNull(WirelessEnergySavedData.getInstance().getNetwork(OWNER).getChannel(aux));
        assertTrue(service.getView(OWNER, aux).isWirelessChargingEnabled());
        assertEquals(2, service.getView(OWNER, aux).getWirelessChargingSlots());
        assertTrue(service.deleteChannel(OWNER, aux));
        assertFalse(service.deleteChannel(OWNER, 0));
    }

    @Test
    void transferHandlesNoOpMissingAccountsInsufficientAndSuccess() {
        service.onWorldLoad(new WorldEvent.Load(overworld));
        TransferContext ctx = TransferContext.ADMIN;

        assertEquals(BigInteger.ZERO, service.transfer(OWNER, 0, 1, BigInteger.ZERO, ctx).getAmount());
        assertEquals(BigInteger.ZERO, service.transfer(OWNER, 0, 0, BigInteger.TEN, ctx).getAmount());
        assertEquals(TransferResult.Status.NO_NETWORK, service.transfer(OWNER, 0, 1, BigInteger.TEN, ctx).getStatus());

        int aux = service.createChannel(OWNER, "Aux");
        assertEquals(TransferResult.Status.NO_NETWORK, service.transfer(OWNER, 0, 99, BigInteger.TEN, ctx).getStatus());
        assertEquals(TransferResult.Status.NO_NETWORK, service.transfer(OWNER, 99, aux, BigInteger.TEN, ctx).getStatus());
        assertEquals(TransferResult.Status.INSUFFICIENT_ENERGY, service.transfer(OWNER, 0, aux, BigInteger.TEN, ctx).getStatus());

        service.insert(OWNER, 0, 30L, ctx);
        TransferResult ok = service.transfer(OWNER, 0, aux, BigInteger.valueOf(12L), ctx);
        assertTrue(ok.isSuccess());
        assertEquals(BigInteger.valueOf(12L), ok.getAmount());
        assertEquals(BigInteger.valueOf(18L), service.getView(OWNER, 0).getStored());
        assertEquals(BigInteger.valueOf(12L), service.getView(OWNER, aux).getStored());
    }

    private static void assertMarksDirty(SpySavedData spy, Runnable action) {
        spy.setDirty(false);
        int before = spy.dirtyCalls;
        action.run();
        assertTrue(spy.isDirty());
        assertEquals(before + 1, spy.dirtyCalls);
    }

    private static final class SpySavedData extends WirelessEnergySavedData {
        int dirtyCalls;
        @Override public void markDirty() { dirtyCalls++; setDirty(true); }
    }
}
