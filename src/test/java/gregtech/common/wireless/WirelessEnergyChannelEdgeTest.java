package gregtech.common.wireless;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagString;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessEnergyChannelEdgeTest {

    @Test
    void endpointLegacyNormalizationPreservesEmptyMultiColonAndMismatchedKeys() {
        long pos = 1234L;
        String[][] cases = {
                { "cover:" + pos + ":", "cover:" + pos + ":" },
                { "cover:" + pos + ":a:b", "cover:" + pos + ":a:b" },
                { "cover:" + pos + ":north", "cover:2:" + pos + ":north" },
                { "hatch:" + (pos + 1), "hatch:" + (pos + 1) },
                { "pss:" + (pos + 1), "pss:" + (pos + 1) },
                { "hatch:" + pos, "hatch:2:" + pos },
                { "pss:" + pos, "pss:2:" + pos }
        };
        for (String[] pair : cases) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("key", pair[0]);
            tag.setString("type", "test");
            tag.setInteger("dim", 2);
            tag.setLong("pos", pos);
            assertEquals(pair[1], WirelessEndpointRecord.readFromNBT(tag).getKey());
        }
    }

    @Test
    void endpointRecordRoundTripsLoadedForcedAndSeenFlags() {
        WirelessEndpointRecord record = new WirelessEndpointRecord("hatch:2:1234", "hatch", 2, 1234L);
        record.touch(true, true, 55L);
        NBTTagCompound saved = record.writeToNBT();
        NBTTagCompound reloaded = WirelessEndpointRecord.readFromNBT(saved).writeToNBT();

        assertTrue(saved.getBoolean("loaded"));
        assertTrue(reloaded.getBoolean("loaded"));
        assertTrue(reloaded.getBoolean("forced"));
        assertEquals(55L, reloaded.getLong("seen"));
    }

    @Test
    void endReservationGuardsUnderflowAndSetNameMarksDirty() {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(1, "Init");

        channel.endReservation();
        assertFalse(channel.hasPendingReservation());

        channel.beginReservation();
        assertTrue(channel.hasPendingReservation());
        channel.endReservation();
        assertFalse(channel.hasPendingReservation());
        channel.endReservation();
        assertFalse(channel.hasPendingReservation());

        channel.setName("Renamed");
        assertEquals("Renamed", channel.getName());
        assertTrue(channel.checkAndClearDirty());
        assertFalse(channel.checkAndClearDirty());
    }

    @Test
    void bigIntegerExtractRejectsNegativeAndInsufficientThenExtractsExact() {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(2, "Main");
        channel.insert(BigInteger.valueOf(50L));
        channel.checkAndClearDirty();

        assertEquals(BigInteger.ZERO, channel.extract(BigInteger.valueOf(-10L)));
        assertEquals(BigInteger.ZERO, channel.extract(BigInteger.valueOf(51L)));
        assertFalse(channel.checkAndClearDirty());

        assertEquals(BigInteger.valueOf(50L), channel.extract(BigInteger.valueOf(50L)));
        assertEquals(BigInteger.ZERO, channel.getStored());
        assertTrue(channel.checkAndClearDirty());
    }

    @Test
    void bigIntegerExtractUpToHandlesNegativeZeroPartialAndExact() {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(3, "Main");
        channel.insert(BigInteger.valueOf(75L));
        channel.checkAndClearDirty();

        assertEquals(BigInteger.ZERO, channel.extractUpTo(BigInteger.valueOf(-5L)));
        assertEquals(BigInteger.ZERO, channel.extractUpTo(BigInteger.ZERO));
        assertFalse(channel.checkAndClearDirty());

        assertEquals(BigInteger.valueOf(40L), channel.extractUpTo(BigInteger.valueOf(40L)));
        assertEquals(BigInteger.valueOf(35L), channel.extractUpTo(BigInteger.valueOf(100L)));
        assertEquals(BigInteger.ZERO, channel.getStored());
        assertTrue(channel.checkAndClearDirty());
    }

    @Test
    void readFromNbtHandlesMissingStoredAndRejectsWrongTypeStored() {
        NBTTagCompound missing = new NBTTagCompound();
        missing.setInteger("id", 4);
        missing.setString("name", "Empty");
        assertEquals(BigInteger.ZERO, WirelessEnergyChannel.readFromNBT(missing).getStored());

        NBTTagCompound wrongType = missing.copy();
        wrongType.setTag("stored", new NBTTagString("100"));
        assertThrows(NumberFormatException.class, () -> WirelessEnergyChannel.readFromNBT(wrongType));
    }

    @Test
    void readFromNbtPreservesExistingRejectedStatsAndIgnoresWrongType() {
        NBTTagCompound withCompound = new NBTTagCompound();
        withCompound.setInteger("id", 5);
        NBTTagCompound oldRejected = new NBTTagCompound();
        oldRejected.setString("legacy", "kept");
        withCompound.setTag("rejectedStatistics", oldRejected);

        WirelessEnergyChannel kept = WirelessEnergyChannel.readFromNBT(withCompound);
        assertEquals(oldRejected, kept.writeToNBT().getCompoundTag("rejectedStatistics"));

        NBTTagCompound withString = new NBTTagCompound();
        withString.setInteger("id", 5);
        withString.setTag("rejectedStatistics", new NBTTagString("bad"));
        WirelessEnergyChannel ignored = WirelessEnergyChannel.readFromNBT(withString);
        assertFalse(ignored.writeToNBT().hasKey("rejectedStatistics"));
    }

    @Test
    void readRateAcceptsZeroAndPreservesWrongTypeTagInRejectedStats() {
        NBTTagCompound validZero = new NBTTagCompound();
        validZero.setInteger("id", 6);
        validZero.setByteArray("inputPerSec", BigInteger.ZERO.toByteArray());
        validZero.setByteArray("outputPerSec", BigInteger.ZERO.toByteArray());

        WirelessEnergyChannel zeroChannel = WirelessEnergyChannel.readFromNBT(validZero);
        assertEquals(BigInteger.ZERO, zeroChannel.getInputPerSecond());
        assertEquals(BigInteger.ZERO, zeroChannel.getOutputPerSecond());
        assertFalse(zeroChannel.writeToNBT().hasKey("rejectedStatistics"));

        NBTTagCompound wrongRate = new NBTTagCompound();
        wrongRate.setInteger("id", 6);
        wrongRate.setTag("inputPerSec", new NBTTagString("oops"));
        WirelessEnergyChannel loaded = WirelessEnergyChannel.readFromNBT(wrongRate);
        assertEquals(BigInteger.ZERO, loaded.getInputPerSecond());
        assertEquals(new NBTTagString("oops"),
                loaded.writeToNBT().getCompoundTag("rejectedStatistics").getTag("inputPerSec"));
    }

    @Test
    void tickStatsResetsCleanlyAcrossTwoConsecutiveWindows() {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(7, "Stats");
        channel.insert(50L);
        channel.extract(20L);
        for (int i = 0; i < 20; i++) channel.tickStats();
        assertEquals(BigInteger.valueOf(50L), channel.getInputPerSecond());
        assertEquals(BigInteger.valueOf(20L), channel.getOutputPerSecond());

        channel.insert(7L);
        for (int i = 0; i < 19; i++) channel.tickStats();
        assertEquals(BigInteger.valueOf(50L), channel.getInputPerSecond());
        channel.tickStats();
        assertEquals(BigInteger.valueOf(7L), channel.getInputPerSecond());
        assertEquals(BigInteger.ZERO, channel.getOutputPerSecond());
    }
}
