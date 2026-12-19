package gregtech.common.wireless;

import gregtech.testutil.LongDistanceTestWorld;

import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessComputationChannelUiTest {

    private static final UUID OWNER = new UUID(0L, 901L);

    private LongDistanceTestWorld overworld;
    private WirelessComputationServiceImpl service;

    @BeforeEach
    void setUp() {
        overworld = new LongDistanceTestWorld(false);
        service = new WirelessComputationServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(overworld));
        WirelessTeamResolver.setOverride(OWNER, OWNER);
    }

    @AfterEach
    void tearDown() {
        WirelessTeamResolver.clearOverrides();
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        WirelessComputationSavedData.clearInstance();
    }

    @Test
    void getChannelsReturnsEmptyWhenServiceIsAbsent() {
        service.onWorldUnload(new WorldEvent.Unload(overworld));

        assertTrue(WirelessComputationChannelUi.getChannels(OWNER).isEmpty());
        assertEquals(0, WirelessComputationChannelUi.indexOf(OWNER, 5));
        assertEquals(0, WirelessComputationChannelUi.channelIdAt(OWNER, 0));
        assertEquals(7, WirelessComputationChannelUi.nextChannelId(OWNER, 7));
    }

    @Test
    void indexOfAndChannelIdAtHandleEmptyNegativeInBoundsAndOutOfBounds() {
        assertEquals(0, WirelessComputationChannelUi.indexOf(OWNER, 0));
        assertEquals(0, WirelessComputationChannelUi.channelIdAt(OWNER, 0));

        int ch1 = service.createChannel(OWNER, "One");
        int ch2 = service.createChannel(OWNER, "Two");

        assertEquals(0, WirelessComputationChannelUi.indexOf(OWNER, 0));
        assertEquals(1, WirelessComputationChannelUi.indexOf(OWNER, ch1));
        assertEquals(2, WirelessComputationChannelUi.indexOf(OWNER, ch2));
        assertEquals(0, WirelessComputationChannelUi.indexOf(OWNER, 999));

        assertEquals(0, WirelessComputationChannelUi.channelIdAt(OWNER, -1));
        assertEquals(ch1, WirelessComputationChannelUi.channelIdAt(OWNER, 1));
        assertEquals(ch2, WirelessComputationChannelUi.channelIdAt(OWNER, 2));
        assertEquals(0, WirelessComputationChannelUi.channelIdAt(OWNER, 3));
        assertTrue(service.deleteChannel(OWNER, 0));
        assertEquals(ch1, WirelessComputationChannelUi.channelIdAt(OWNER, 0));
    }

    @Test
    void nextChannelIdHandlesSingleMultipleWrapAroundAndUnknownId() {
        assertEquals(4, WirelessComputationChannelUi.nextChannelId(OWNER, 4));
        WirelessComputationSavedData.getInstance().getOrCreateNetwork(OWNER, "Team");
        assertEquals(7, WirelessComputationChannelUi.nextChannelId(OWNER, 7));
        assertEquals(0, WirelessComputationChannelUi.nextChannelId(OWNER, 0));

        int ch1 = service.createChannel(OWNER, "One");
        assertEquals(ch1, WirelessComputationChannelUi.nextChannelId(OWNER, 0));
        assertEquals(0, WirelessComputationChannelUi.nextChannelId(OWNER, ch1));

        int ch2 = service.createChannel(OWNER, "Two");
        assertEquals(ch1, WirelessComputationChannelUi.nextChannelId(OWNER, 0));
        assertEquals(ch2, WirelessComputationChannelUi.nextChannelId(OWNER, ch1));
        assertEquals(0, WirelessComputationChannelUi.nextChannelId(OWNER, ch2));
        assertEquals(ch1, WirelessComputationChannelUi.nextChannelId(OWNER, 999));
    }
}
