package gregtech.common.wireless;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessEnergyNetworkEdgeTest {

    @Test
    void createChannelNormalizesNullBlankTrimmedAndLengthBounds() {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Net");
        String exact32 = "12345678901234567890123456789012";
        String over33 = exact32 + "X";

        assertEquals("Channel 1", network.createChannel(null).getName());
        assertEquals("Channel 2", network.createChannel("   ").getName());
        assertEquals("Ops", network.createChannel("  Ops  ").getName());
        assertEquals(exact32, network.createChannel(exact32).getName());
        assertEquals(exact32, network.createChannel(over33).getName());
    }

    @Test
    void createChannelThrowsWhenNextChannelIdExhausted() {
        NBTTagCompound tag = new WirelessEnergyNetwork(UUID.randomUUID(), "Full").writeToNBT();
        tag.setInteger("nextChannelId", Integer.MAX_VALUE);
        WirelessEnergyNetwork loaded = WirelessEnergyNetwork.readFromNBT(tag);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> loaded.createChannel("Overflow"));
        assertTrue(ex.getMessage().contains("exhausted"));
        assertEquals(1, loaded.getChannels().size());
    }

    @Test
    void renameAndDeleteChannelCoverMissingLastAndReservedGuards() {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Net");

        assertFalse(network.renameChannel(99, "Ghost"));
        assertTrue(network.renameChannel(0, "  Core  "));
        assertEquals("Core", network.getDefaultChannel().getName());
        assertFalse(network.deleteChannel(0));
        assertFalse(network.deleteChannel(99));

        WirelessEnergyChannel aux = network.createChannel("Aux");
        aux.beginReservation();
        assertFalse(network.deleteChannel(aux.getChannelId()));
        aux.endReservation();
        assertTrue(network.deleteChannel(aux.getChannelId()));
    }

    @Test
    void deletingDefaultChannelReturnsZeroStatsAndSetStoredRecreatesIt() {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Net");
        WirelessEnergyChannel aux = network.createChannel("Aux");
        network.getDefaultChannel().insert(80L);
        assertTrue(network.deleteChannel(0));

        assertNull(network.getDefaultChannel());
        assertEquals(BigInteger.ZERO, network.getStored());
        assertEquals(BigInteger.ZERO, network.getInputPerSecond());
        assertEquals(BigInteger.ZERO, network.getOutputPerSecond());
        assertEquals(BigInteger.valueOf(80L), aux.getStored());

        network.setStored(BigInteger.valueOf(50L));
        assertNotNull(network.getDefaultChannel());
        assertEquals(BigInteger.valueOf(50L), network.getStored());
        network.setStored(BigInteger.valueOf(50L));
        network.setStored(BigInteger.valueOf(20L));
        assertEquals(BigInteger.valueOf(20L), network.getStored());
    }

    @Test
    void readFromNbtPreservesInvalidChannelsTagTypesAndRestoresMain() {
        NBTTagCompound nonList = new NBTTagCompound();
        nonList.setString("id", UUID.randomUUID().toString());
        nonList.setTag("channels", new NBTTagString("corrupt"));
        WirelessEnergyNetwork fromString = WirelessEnergyNetwork.readFromNBT(nonList);
        assertEquals(1, fromString.getChannels().size());
        assertEquals(new NBTTagString("corrupt"),
                fromString.writeToNBT().getTagList("rejectedChannels", 10).getCompoundTagAt(0).getTag("channels"));

        NBTTagCompound wrongElem = new NBTTagCompound();
        wrongElem.setString("id", UUID.randomUUID().toString());
        NBTTagList badList = new NBTTagList();
        badList.appendTag(new NBTTagString("entry"));
        wrongElem.setTag("channels", badList);
        WirelessEnergyNetwork fromBadList = WirelessEnergyNetwork.readFromNBT(wrongElem);
        assertEquals(badList,
                fromBadList.writeToNBT().getTagList("rejectedChannels", 10).getCompoundTagAt(0).getTag("channels"));
    }

    @Test
    void readFromNbtHandlesEmptyChannelsBadIdsAndMaxValueIdClamp() {
        NBTTagCompound root = new NBTTagCompound();
        root.setString("id", UUID.randomUUID().toString());
        NBTTagList list = new NBTTagList();
        NBTTagCompound missingId = new NBTTagCompound();
        NBTTagCompound stringId = new NBTTagCompound();
        stringId.setTag("id", new NBTTagString("1"));
        NBTTagCompound negativeId = new NBTTagCompound();
        negativeId.setInteger("id", -1);
        NBTTagCompound maxId = new NBTTagCompound();
        maxId.setInteger("id", Integer.MAX_VALUE);
        list.appendTag(missingId);
        list.appendTag(stringId);
        list.appendTag(negativeId);
        list.appendTag(maxId);
        root.setTag("channels", list);

        WirelessEnergyNetwork loaded = WirelessEnergyNetwork.readFromNBT(root);
        assertNotNull(loaded.getChannel(Integer.MAX_VALUE));
        assertEquals(3, loaded.writeToNBT().getTagList("rejectedChannels", 10).tagCount());
        assertThrows(IllegalStateException.class, () -> loaded.createChannel("Overflow"));

        NBTTagCompound empty = new NBTTagCompound();
        empty.setString("id", UUID.randomUUID().toString());
        empty.setTag("channels", new NBTTagList());
        assertEquals("Main", WirelessEnergyNetwork.readFromNBT(empty).getDefaultChannel().getName());
    }

    @Test
    void readFromNbtHandlesLegacyV1MissingValidAndNegativeStored() {
        NBTTagCompound missingStored = new NBTTagCompound();
        missingStored.setString("id", UUID.randomUUID().toString());
        assertEquals(BigInteger.ZERO, WirelessEnergyNetwork.readFromNBT(missingStored).getStored());

        NBTTagCompound zeroStored = missingStored.copy();
        zeroStored.setByteArray("stored", BigInteger.ZERO.toByteArray());
        assertEquals(BigInteger.ZERO, WirelessEnergyNetwork.readFromNBT(zeroStored).getStored());

        NBTTagCompound validStored = missingStored.copy();
        validStored.setByteArray("stored", BigInteger.valueOf(123L).toByteArray());
        assertEquals(BigInteger.valueOf(123L), WirelessEnergyNetwork.readFromNBT(validStored).getStored());

        NBTTagCompound negativeStored = missingStored.copy();
        negativeStored.setByteArray("stored", BigInteger.valueOf(-1L).toByteArray());
        assertThrows(IllegalArgumentException.class, () -> WirelessEnergyNetwork.readFromNBT(negativeStored));
    }

    @Test
    void nextChannelIdSurvivesDeletionAndLegacyChannelLoad() {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Net");
        network.createChannel("One");
        WirelessEnergyChannel ch2 = network.createChannel("Two");
        assertTrue(network.deleteChannel(ch2.getChannelId()));
        WirelessEnergyNetwork reloaded = WirelessEnergyNetwork.readFromNBT(network.writeToNBT());
        assertEquals(ch2.getChannelId() + 1, reloaded.createChannel("Next").getChannelId());

        NBTTagCompound root = new NBTTagCompound();
        root.setString("id", UUID.randomUUID().toString());
        NBTTagCompound ch4 = new WirelessEnergyChannel(4, "Four").writeToNBT();
        NBTTagList list = new NBTTagList();
        list.appendTag(ch4);
        root.setTag("channels", list);
        assertEquals(5, WirelessEnergyNetwork.readFromNBT(root).createChannel("After").getChannelId());
    }

    @Test
    void cleanupDirtyAndStatsWorkAcrossAllChannelsWithoutShortCircuit() {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Old");
        network.setNetworkName("New");
        assertEquals("New", network.getNetworkName());
        assertTrue(network.isEmptyForCleanup());

        WirelessEnergyChannel aux = network.createChannel("Aux");
        aux.insert(10L);
        assertFalse(network.isEmptyForCleanup());
        network.getDefaultChannel().setName("MainRenamed");
        assertTrue(network.checkAndClearDirty());
        assertFalse(network.getDefaultChannel().checkAndClearDirty());
        assertFalse(aux.checkAndClearDirty());

        for (int i = 0; i < 20; i++) network.tickStats();
        assertEquals(BigInteger.valueOf(10L), aux.getInputPerSecond());
        NBTTagCompound rejectedRoot = new NBTTagCompound();
        rejectedRoot.setString("id", UUID.randomUUID().toString());
        rejectedRoot.setTag("channels", new NBTTagString("bad"));
        assertFalse(WirelessEnergyNetwork.readFromNBT(rejectedRoot).isEmptyForCleanup());
    }
}
