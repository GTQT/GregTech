package gregtech.common.wireless;

import gregtech.testutil.LongDistanceTestWorld;

import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessTeamResolverAndUiTest {

    @AfterEach
    void tearDown() {
        WirelessTeamResolver.clearOverrides();
        WirelessEnergySavedData.clearInstance();
    }

    @Test
    void resolveNetworkIdEnforcesPriorityOverrideOverFtbOverSelf() {
        UUID player = UUID.randomUUID();
        UUID override = UUID.randomUUID();
        UUID teamOwner = UUID.randomUUID();

        assertNull(WirelessTeamResolver.resolveNetworkId(null, () -> true, id -> teamOwner));
        assertEquals(player, WirelessTeamResolver.resolveNetworkId(player, () -> false, id -> {
            throw new AssertionError("FTB lookup must not run when mod is absent");
        }));
        assertEquals(teamOwner, WirelessTeamResolver.resolveNetworkId(player, () -> true, id -> teamOwner));
        assertEquals(player, WirelessTeamResolver.resolveNetworkId(player, () -> true, id -> player));
        assertEquals(player, WirelessTeamResolver.resolveNetworkId(player, () -> true, id -> null));

        WirelessTeamResolver.setOverride(player, override);
        assertEquals(override, WirelessTeamResolver.resolveNetworkId(player, () -> true, id -> {
            throw new AssertionError("Override must short-circuit FTB lookup");
        }));
    }

    @Test
    void setAndRemoveOverrideMarkSavedDataDirtyOnlyOnActualChange() {
        UUID player = UUID.randomUUID();
        UUID firstOwner = UUID.randomUUID();
        UUID secondOwner = UUID.randomUUID();
        SpySavedData spy = new SpySavedData();
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        world.getMapStorage().setData(WirelessEnergySavedData.DATA_NAME, spy);
        WirelessEnergySavedData.loadOrCreate(world);

        WirelessTeamResolver.setOverride(player, firstOwner);
        assertEquals(1, spy.dirtyCalls);
        WirelessTeamResolver.setOverride(player, firstOwner);
        assertEquals(1, spy.dirtyCalls);
        WirelessTeamResolver.setOverride(player, secondOwner);
        assertEquals(2, spy.dirtyCalls);

        assertFalse(WirelessTeamResolver.removeOverride(UUID.randomUUID()));
        assertEquals(2, spy.dirtyCalls);
        assertTrue(WirelessTeamResolver.removeOverride(player));
        assertEquals(3, spy.dirtyCalls);
    }

    @Test
    void overrideMapRejectsNullArgumentsIsUnmodifiableAndLoadSkipsDirty() {
        UUID player = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        SpySavedData spy = new SpySavedData();
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        world.getMapStorage().setData(WirelessEnergySavedData.DATA_NAME, spy);
        WirelessEnergySavedData.loadOrCreate(world);

        assertThrows(NullPointerException.class, () -> WirelessTeamResolver.setOverride(null, owner));
        assertThrows(NullPointerException.class, () -> WirelessTeamResolver.setOverride(player, null));

        WirelessTeamResolver.loadOverrides(Collections.singletonMap(player, owner));
        assertEquals(0, spy.dirtyCalls);
        Map<UUID, UUID> view = WirelessTeamResolver.getOverrides();
        assertEquals(owner, view.get(player));
        assertThrows(UnsupportedOperationException.class, () -> view.put(UUID.randomUUID(), owner));

        WirelessTeamResolver.clearOverrides();
        assertEquals(0, spy.dirtyCalls);
        assertTrue(WirelessTeamResolver.getOverrides().isEmpty());
    }

    @Test
    void channelUiHandlesNullServiceAndEmptyNetwork() {
        UUID owner = UUID.randomUUID();
        WirelessTeamResolver.setOverride(owner, owner);

        assertTrue(WirelessChannelUi.getChannels(owner).isEmpty());
        assertArrayEquals(new String[] { "Main" }, WirelessChannelUi.getChannelNames(owner));
        assertEquals(0, WirelessChannelUi.indexOf(owner, 5));
        assertEquals(0, WirelessChannelUi.channelIdAt(owner, 0));
        assertEquals(7, WirelessChannelUi.nextChannelId(owner, 7));

        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WirelessEnergyServiceImpl service = new WirelessEnergyServiceImpl();
        try {
            service.onWorldLoad(new WorldEvent.Load(world));
            assertTrue(WirelessChannelUi.getChannels(owner).isEmpty());
            assertArrayEquals(new String[] { "Main" }, WirelessChannelUi.getChannelNames(owner));
            assertEquals(0, WirelessChannelUi.channelIdAt(owner, 0));
        } finally {
            service.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Test
    void channelUiIndexesAndCyclesAcrossSingleAndMultipleChannels() {
        UUID owner = UUID.randomUUID();
        WirelessTeamResolver.setOverride(owner, owner);
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WirelessEnergyServiceImpl service = new WirelessEnergyServiceImpl();
        try {
            service.onWorldLoad(new WorldEvent.Load(world));
            WirelessEnergySavedData.getInstance().getOrCreateNetwork(owner, "Net");
            assertEquals(7, WirelessChannelUi.nextChannelId(owner, 7));

            int ch1 = service.createChannel(owner, "Aux");
            assertEquals(ch1, WirelessChannelUi.nextChannelId(owner, 0));
            int ch2 = service.createChannel(owner, "Lab");
            assertArrayEquals(new String[] { "0: Main", ch1 + ": Aux", ch2 + ": Lab" },
                    WirelessChannelUi.getChannelNames(owner));
            assertEquals(1, WirelessChannelUi.indexOf(owner, ch1));
            assertEquals(0, WirelessChannelUi.indexOf(owner, 999));
            assertEquals(0, WirelessChannelUi.channelIdAt(owner, -1));
            assertEquals(ch1, WirelessChannelUi.channelIdAt(owner, 1));
            assertEquals(0, WirelessChannelUi.channelIdAt(owner, 99));
            assertEquals(ch1, WirelessChannelUi.nextChannelId(owner, 0));
            assertEquals(0, WirelessChannelUi.nextChannelId(owner, ch2));
            assertEquals(ch1, WirelessChannelUi.nextChannelId(owner, 999));
            assertTrue(service.deleteChannel(owner, 0));
            assertEquals(ch1, WirelessChannelUi.channelIdAt(owner, 0));
        } finally {
            service.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    private static final class SpySavedData extends WirelessEnergySavedData {
        int dirtyCalls;

        @Override
        public void markDirty() {
            dirtyCalls++;
        }
    }
}
