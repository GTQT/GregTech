package gregtech.common.wireless;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessEnergyChannelTest {

    @Test
    void keepsBalanceWhenOnlyStatisticsAreCorrupted() {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(4, "Factory");
        BigInteger stored = BigInteger.ONE.shiftLeft(100);
        channel.insert(stored);
        NBTTagCompound tag = channel.writeToNBT();
        tag.setByteArray("inputPerSec", new byte[0]);
        tag.setByteArray("outputPerSec", BigInteger.valueOf(-1).toByteArray());

        WirelessEnergyChannel loaded = WirelessEnergyChannel.readFromNBT(tag);

        assertEquals(stored, loaded.getStored());
        assertEquals(BigInteger.ZERO, loaded.getInputPerSecond());
        assertEquals(BigInteger.ZERO, loaded.getOutputPerSecond());
        NBTTagCompound preserved = loaded.writeToNBT().getCompoundTag("rejectedStatistics");
        assertEquals(tag.getTag("inputPerSec"), preserved.getTag("inputPerSec"));
        assertEquals(tag.getTag("outputPerSec"), preserved.getTag("outputPerSec"));
    }

    @Test
    void restoresMainForOlderSavesWithoutMovingOtherBalances() {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Factory");
        WirelessEnergyChannel storage = network.createChannel("Storage");
        storage.insert(44);
        NBTTagCompound saved = network.writeToNBT();
        saved.getTagList("channels", 10).removeTag(0);

        WirelessEnergyNetwork loaded = WirelessEnergyNetwork.readFromNBT(saved);

        assertFalse(loaded.deleteChannel(WirelessEnergyNetwork.DEFAULT_CHANNEL_ID));
        assertEquals(BigInteger.ZERO, loaded.getStored());
        assertEquals(BigInteger.valueOf(44), loaded.getChannel(storage.getChannelId()).getStored());
    }

    @Test
    void aCorruptChannelDoesNotDiscardUnrelatedAccounts() {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Factory");
        WirelessEnergyChannel damaged = network.createChannel("Damaged");
        network.setStored(BigInteger.valueOf(73));
        NBTTagCompound saved = network.writeToNBT();
        saved.getTagList("channels", 10).getCompoundTagAt(1).setByteArray("stored", new byte[0]);

        WirelessEnergyNetwork restored = WirelessEnergyNetwork.readFromNBT(saved);

        assertEquals(BigInteger.valueOf(73), restored.getStored());
        assertFalse(restored.deleteChannel(damaged.getChannelId()));
        assertEquals(saved.getTagList("channels", 10).getCompoundTagAt(1),
                restored.writeToNBT().getTagList("rejectedChannels", 10).getCompoundTagAt(0));
    }

    @Test
    void duplicateChannelIdKeepsBothOriginalBalancesSeparateAcrossSaves() {
        WirelessEnergyNetwork system = new WirelessEnergyNetwork(UUID.randomUUID(), "Factory");
        system.setStored(BigInteger.valueOf(73));
        NBTTagCompound initialSave = system.writeToNBT();
        NBTTagCompound duplicate = new WirelessEnergyChannel(0, "Conflicting channel").writeToNBT();
        duplicate.setByteArray("stored", BigInteger.valueOf(239).toByteArray());
        initialSave.getTagList("channels", 10).appendTag(duplicate);

        WirelessEnergyNetwork firstLoad = WirelessEnergyNetwork.readFromNBT(initialSave);
        WirelessEnergyNetwork secondLoad = WirelessEnergyNetwork.readFromNBT(firstLoad.writeToNBT());
        NBTTagList rejected = secondLoad.writeToNBT().getTagList("rejectedChannels", 10);

        assertEquals(BigInteger.valueOf(73), secondLoad.getStored());
        assertEquals(1, secondLoad.getChannels().size());
        assertEquals(1, rejected.tagCount());
        assertEquals(duplicate, rejected.getCompoundTagAt(0));
    }

    @Test
    void longTransfersReturnTheActualAmountAndDirtyOnlyOnChanges() {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(5, "Main");
        assertFalse(channel.checkAndClearDirty());
        assertEquals(0, channel.insert(-1));
        assertEquals(0, channel.insert(0));
        assertEquals(0, channel.extract(1));
        assertEquals(0, channel.extractUpTo(-1));
        assertFalse(channel.checkAndClearDirty());

        assertEquals(24, channel.insert(24));
        assertTrue(channel.checkAndClearDirty());
        assertFalse(channel.checkAndClearDirty());
        assertEquals(0, channel.extract(-1));
        assertEquals(0, channel.extract(25));
        assertEquals(24, channel.extract(24));
        assertTrue(channel.checkAndClearDirty());
        assertEquals(3, channel.insert(3));
        assertEquals(3, channel.extractUpTo(10));
        assertEquals(BigInteger.ZERO, channel.getStored());
    }

    @Test
    void bigIntegerTransferBoundariesReturnZeroOrTheEntireRequestedAmount() {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(5, "Main");
        BigInteger positive = BigInteger.ONE.shiftLeft(106);
        BigInteger zero = BigInteger.ZERO;
        assertEquals(zero, channel.insert(positive.negate()));
        assertEquals(zero, channel.insert(zero));
        assertEquals(zero, channel.extract(zero));
        assertEquals(zero, channel.extractUpTo(zero));
        assertEquals(zero, channel.extractUpTo(positive));
        assertFalse(channel.checkAndClearDirty());

        assertEquals(positive, channel.insert(positive));
        assertEquals(positive, channel.extract(positive));
        assertEquals(BigInteger.ZERO, channel.getStored());
    }

    @Test
    void statisticsRollAtTwentyTicksAndPersistWithChargingAndEndpointState() {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(5, "Factory");
        channel.setWirelessChargingEnabled(true);
        channel.setWirelessChargingSlots(2);
        channel.touchEndpoint("pump", "fluid", -1, 8L, true, false, 42L);
        channel.touchEndpoint("pump", "fluid", -1, 8L, false, true, 73L);
        channel.insert(40);
        channel.extract(11);
        for (int tick = 0; tick < 19; tick++) channel.tickStats();
        assertEquals(BigInteger.ZERO, channel.getInputPerSecond());
        channel.tickStats();

        NBTTagCompound saved = channel.writeToNBT();
        WirelessEnergyChannel loaded = WirelessEnergyChannel.readFromNBT(saved);
        assertEquals("Factory", loaded.getName());
        assertTrue(loaded.isWirelessChargingEnabled());
        assertEquals(2, loaded.getWirelessChargingSlots());
        assertEquals(BigInteger.valueOf(40), loaded.getInputPerSecond());
        assertEquals(BigInteger.valueOf(11), loaded.getOutputPerSecond());
        NBTTagList endpoints = loaded.writeToNBT().getTagList("endpoints", 10);
        assertEquals(1, endpoints.tagCount());
        NBTTagCompound endpoint = endpoints.getCompoundTagAt(0);
        assertEquals("pump", endpoint.getString("key"));
        assertEquals(73L, endpoint.getLong("seen"));
        assertTrue(endpoint.getBoolean("forced"));
        assertFalse(endpoint.getBoolean("loaded"));
    }

    @Test
    void oldStatisticsDefaultToZeroAndNegativeBalancesAreRejected() {
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setInteger("id", 5);
        legacy.setByteArray("stored", BigInteger.ZERO.toByteArray());

        WirelessEnergyChannel loaded = WirelessEnergyChannel.readFromNBT(legacy);
        assertEquals(BigInteger.ZERO, loaded.getStored());
        assertEquals(BigInteger.ZERO, loaded.getInputPerSecond());
        assertEquals(BigInteger.ZERO, loaded.getOutputPerSecond());
        assertFalse(loaded.isWirelessChargingEnabled());
        assertFalse(loaded.writeToNBT().hasKey("rejectedStatistics"));
        legacy.setByteArray("stored", BigInteger.valueOf(-7).toByteArray());
        assertThrows(IllegalArgumentException.class, () -> WirelessEnergyChannel.readFromNBT(legacy));
    }

    @Property
    void channelDeletionConservesEnergyAcrossRemainingChannels(@ForAll long seed) {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Factory");
        WirelessEnergyChannel removed = network.createChannel("Temporary");
        WirelessEnergyChannel receiver = network.createChannel("Receiver");
        BigInteger balance = BigInteger.ONE.shiftLeft(86).add(BigInteger.valueOf(seed).abs());
        removed.insert(balance);

        assertTrue(network.deleteChannel(removed.getChannelId()));
        assertEquals(balance, network.getStored().add(receiver.getStored()));
        assertEquals(balance.add(BigInteger.ONE).divide(BigInteger.valueOf(2)), network.getStored());
    }

    @Property
    void exactAndPartialWithdrawalConserveBigIntegerEnergy(@ForAll long seed, @ForAll long requestSeed) {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(0, "Main");
        BigInteger deposited = BigInteger.valueOf(seed).abs().shiftLeft(50);
        BigInteger requested = BigInteger.valueOf(requestSeed).abs().shiftLeft(51);
        channel.insert(deposited);
        BigInteger exact = channel.extract(requested);
        BigInteger partial = channel.extractUpTo(requested);
        BigInteger expectedExact = requested.compareTo(deposited) <= 0 ? requested : BigInteger.ZERO;

        assertEquals(expectedExact, exact);
        assertEquals(requested.min(deposited.subtract(expectedExact)), partial);
        assertEquals(deposited, channel.getStored().add(exact).add(partial));
    }
}
