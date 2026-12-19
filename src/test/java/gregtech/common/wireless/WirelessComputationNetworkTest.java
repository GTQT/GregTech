package gregtech.common.wireless;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WirelessComputationNetworkTest {

    private static final UUID NET_ID = new UUID(0L, 701L);

    @Test
    void createChannelNormalizesNullBlankTrimmedAndLengthBounds() {
        WirelessComputationNetwork network = new WirelessComputationNetwork(NET_ID, "Team");
        String exactly32 = "12345678901234567890123456789012";

        assertEquals("Channel 1", network.createChannel(null).getName());
        assertEquals("Channel 2", network.createChannel("   ").getName());
        assertEquals("Alpha", network.createChannel("  Alpha  ").getName());
        assertEquals(exactly32, network.createChannel(exactly32).getName());
        assertEquals(exactly32, network.createChannel(exactly32 + "XYZ").getName());
    }

    @Test
    void createChannelThrowsWhenChannelIdsReachIntegerMaxValue() {
        NBTTagCompound tag = new WirelessComputationNetwork(NET_ID, "Team").writeToNBT();
        tag.setInteger("nextChannelId", Integer.MAX_VALUE);

        WirelessComputationNetwork exhausted = WirelessComputationNetwork.readFromNBT(tag);
        assertThrows(IllegalStateException.class, () -> exhausted.createChannel("Overflow"));
    }

    @Test
    void renameAndDeleteChannelEnforceExistenceAndLastChannelRule() {
        WirelessComputationNetwork network = new WirelessComputationNetwork(NET_ID, "Team");

        assertFalse(network.renameChannel(99, "Missing"));
        assertFalse(network.deleteChannel(99));
        assertFalse(network.deleteChannel(WirelessComputationNetwork.DEFAULT_CHANNEL_ID));

        WirelessComputationChannel ch1 = network.createChannel("Raw");
        WirelessComputationChannel ch2 = network.createChannel("Two");
        assertTrue(network.renameChannel(ch1.getChannelId(), "  Renamed  "));
        assertEquals("Renamed", ch1.getName());
        assertTrue(network.deleteChannel(ch2.getChannelId()));
        WirelessComputationNetwork reloaded = WirelessComputationNetwork.readFromNBT(network.writeToNBT());
        assertEquals(ch2.getChannelId() + 1, reloaded.createChannel("Next").getChannelId());
        assertTrue(network.deleteChannel(ch1.getChannelId()));
        assertFalse(network.deleteChannel(WirelessComputationNetwork.DEFAULT_CHANNEL_ID));
    }

    @Test
    void readFromNbtRestoresMainWhenEmptyAndClampsMaxValueChannelId() {
        NBTTagCompound emptyTag = new NBTTagCompound();
        emptyTag.setString("id", NET_ID.toString());
        emptyTag.setString("name", "Empty");
        emptyTag.setTag("channels", new NBTTagList());
        emptyTag.setInteger("nextChannelId", 5);

        WirelessComputationNetwork restored = WirelessComputationNetwork.readFromNBT(emptyTag);
        assertNotNull(restored.getChannel(WirelessComputationNetwork.DEFAULT_CHANNEL_ID));
        assertEquals("Main", restored.getChannel(0).getName());
        assertEquals(5, restored.createChannel("Next").getChannelId());

        NBTTagList maxList = new NBTTagList();
        maxList.appendTag(channelTag(Integer.MAX_VALUE, "Edge"));
        emptyTag.setTag("channels", maxList);
        emptyTag.setInteger("nextChannelId", 1);
        WirelessComputationNetwork clamped = WirelessComputationNetwork.readFromNBT(emptyTag);
        assertEquals("Edge", clamped.getChannel(Integer.MAX_VALUE).getName());
        assertThrows(IllegalStateException.class, () -> clamped.createChannel("Fail"));
    }

    @Test
    void readFromNbtSkipsMissingNonIntNegativeAndDuplicateChannelIds() {
        NBTTagList list = new NBTTagList();
        NBTTagCompound missingId = new NBTTagCompound();
        missingId.setString("name", "NoId");
        NBTTagCompound stringId = new NBTTagCompound();
        stringId.setString("id", "3");
        stringId.setString("name", "StrId");
        list.appendTag(missingId);
        list.appendTag(stringId);
        list.appendTag(channelTag(-1, "Negative"));
        list.appendTag(channelTag(4, "First"));
        list.appendTag(channelTag(4, "Duplicate"));

        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", NET_ID.toString());
        tag.setString("name", "Filtered");
        tag.setTag("channels", list);

        WirelessComputationNetwork network = WirelessComputationNetwork.readFromNBT(tag);
        assertEquals(1, network.getChannels().size());
        assertEquals("First", network.getChannel(4).getName());
        assertEquals(5, network.createChannel("After").getChannelId());
    }

    @Test
    void checkAndClearDirtyClearsEveryChannelWithoutShortCircuiting() {
        WirelessComputationNetwork network = new WirelessComputationNetwork(NET_ID, "Team");
        WirelessComputationChannel ch0 = network.getChannel(0);
        WirelessComputationChannel ch1 = network.createChannel("One");
        ch0.setName("Dirty0");
        ch1.setName("Dirty1");

        assertTrue(network.checkAndClearDirty());
        assertFalse(ch0.checkAndClearDirty());
        assertFalse(ch1.checkAndClearDirty());
        assertFalse(network.checkAndClearDirty());
    }

    @Test
    void setNetworkNameTickStatsAndResetDelegateToChannels() {
        WirelessComputationNetwork network = new WirelessComputationNetwork(NET_ID, "Old");
        network.setNetworkName("New");
        assertEquals("New", network.getNetworkName());
        assertEquals(NET_ID, network.getNetworkId());

        IOpticalComputationProvider provider = mock(IOpticalComputationProvider.class);
        when(provider.requestCWUt(anyInt(), anyBoolean(), any())).thenReturn(16);
        WirelessComputationChannel ch0 = network.getChannel(0);
        ch0.registerNode("k", GTValues.IV, 0, 1L, provider, 0L);
        assertEquals(16, ch0.requestCWUt(16, false, new ArrayList<>()));

        network.resetTickAccounting();
        assertEquals(0, ch0.getAllocatedThisTick());
        for (int i = 0; i < 20; i++) {
            network.tickStats();
        }
        assertEquals(16, ch0.getAllocatedPerSecond());
    }

    private static NBTTagCompound channelTag(int id, String name) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("id", id);
        tag.setString("name", name);
        return tag;
    }
}
