package gregtech.common.wireless;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class WirelessSavedDataNbtTest {

    @Test
    void energySavedData_roundTripsNetworksAndOverrides() {
        UUID netId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        WirelessTeamResolver.clearOverrides();
        try {
            WirelessEnergySavedData writer = new WirelessEnergySavedData();
            writer.getOrCreateNetwork(netId, "Alpha").setStored(BigInteger.valueOf(123_456_789L));
            WirelessTeamResolver.setOverride(playerId, netId);

            NBTTagCompound saved = writer.writeToNBT(new NBTTagCompound());
            WirelessTeamResolver.clearOverrides();

            WirelessEnergySavedData reader = new WirelessEnergySavedData();
            reader.readFromNBT(saved);

            WirelessEnergyNetwork loaded = reader.getNetwork(netId);
            assertNotNull(loaded);
            assertEquals("Alpha", loaded.getNetworkName());
            assertEquals(BigInteger.valueOf(123_456_789L), loaded.getStored());
            assertEquals(netId, WirelessTeamResolver.getOverrides().get(playerId));
        } finally {
            WirelessTeamResolver.clearOverrides();
        }
    }

    @Test
    void energySavedData_skipsMalformedNetworksWithoutDroppingValidEntries() {
        UUID validNetId = UUID.randomUUID();
        NBTTagList networks = new NBTTagList();

        NBTTagCompound badUuidNet = new NBTTagCompound();
        badUuidNet.setString("id", "not-a-uuid");
        networks.appendTag(badUuidNet);

        NBTTagCompound badBigIntNet = new NBTTagCompound();
        badBigIntNet.setString("id", UUID.randomUUID().toString());
        badBigIntNet.setByteArray("stored", new byte[0]);
        networks.appendTag(badBigIntNet);

        WirelessEnergyNetwork validNet = new WirelessEnergyNetwork(validNetId, "Valid");
        validNet.setStored(BigInteger.valueOf(999L));
        networks.appendTag(validNet.writeToNBT());

        NBTTagCompound root = new NBTTagCompound();
        root.setTag("networks", networks);
        WirelessEnergySavedData data = new WirelessEnergySavedData();
        data.readFromNBT(root);

        assertEquals(1, data.getAllNetworks().size());
        assertEquals(BigInteger.valueOf(999L), data.getNetwork(validNetId).getStored());
        NBTTagList preserved = data.writeToNBT(new NBTTagCompound()).getTagList("rejectedNetworks", 10);
        assertEquals(2, preserved.tagCount());
        assertEquals(badUuidNet, preserved.getCompoundTagAt(0));
        assertEquals(badBigIntNet, preserved.getCompoundTagAt(1));
    }

    @Test
    void energySavedData_skipsMalformedOverridesWithoutDroppingValidEntries() {
        UUID validNetId = UUID.randomUUID();
        UUID validPlayer = UUID.randomUUID();
        NBTTagList overrides = new NBTTagList();

        NBTTagCompound badOverride = new NBTTagCompound();
        badOverride.setString("player", "bad");
        badOverride.setString("network", validNetId.toString());
        overrides.appendTag(badOverride);

        NBTTagCompound goodOverride = new NBTTagCompound();
        goodOverride.setString("player", validPlayer.toString());
        goodOverride.setString("network", validNetId.toString());
        overrides.appendTag(goodOverride);

        NBTTagCompound root = new NBTTagCompound();
        root.setTag("overrides", overrides);
        WirelessTeamResolver.clearOverrides();
        try {
            new WirelessEnergySavedData().readFromNBT(root);
            assertEquals(1, WirelessTeamResolver.getOverrides().size());
            assertEquals(validNetId, WirelessTeamResolver.getOverrides().get(validPlayer));
        } finally {
            WirelessTeamResolver.clearOverrides();
        }
    }

    @Test
    void legacyGlobalEnergy_skipsCorruptEntriesAndLoadsValidOnes() {
        UUID validId = UUID.randomUUID();
        NBTTagList energyList = new NBTTagList();

        NBTTagCompound badEnergy = new NBTTagCompound();
        badEnergy.setString("uuid", validId.toString());
        badEnergy.setByteArray("energy", new byte[0]);
        energyList.appendTag(badEnergy);

        NBTTagCompound goodEnergy = new NBTTagCompound();
        goodEnergy.setString("uuid", validId.toString());
        goodEnergy.setByteArray("energy", BigInteger.valueOf(42_000L).toByteArray());
        energyList.appendTag(goodEnergy);

        NBTTagCompound root = new NBTTagCompound();
        root.setTag("GlobalEnergyList", energyList);
        WirelessEnergySavedData.LegacyGlobalEnergySavedData legacy =
                new WirelessEnergySavedData.LegacyGlobalEnergySavedData();
        legacy.readFromNBT(root);

        assertEquals(1, legacy.getEnergyMap().size());
        assertEquals(BigInteger.valueOf(42_000L), legacy.getEnergyMap().get(validId));
    }

    @Test
    void legacyNetworkDatabase_skipsCorruptEntriesAndLoadsValidOnes() {
        UUID validId = UUID.randomUUID();
        NBTTagList dbList = new NBTTagList();

        NBTTagCompound badOwner = new NBTTagCompound();
        badOwner.setString("owner", "invalid");
        dbList.appendTag(badOwner);

        NBTTagCompound goodOwner = new NBTTagCompound();
        goodOwner.setString("owner", validId.toString());
        goodOwner.setString("name", "LegacyNet");
        dbList.appendTag(goodOwner);

        NBTTagCompound root = new NBTTagCompound();
        root.setTag("networks", dbList);
        WirelessEnergySavedData.LegacyNetworkDatabaseSavedData legacyDb =
                new WirelessEnergySavedData.LegacyNetworkDatabaseSavedData();
        legacyDb.readFromNBT(root);

        assertEquals(1, legacyDb.getNetworkNames().size());
        assertEquals("LegacyNet", legacyDb.getNetworkNames().get(validId));
    }

    @Test
    void computationSavedData_roundTripsAndSkipsMalformedUuid() {
        UUID validId = UUID.randomUUID();
        WirelessComputationSavedData writer = new WirelessComputationSavedData();
        writer.getOrCreateNetwork(validId, "Compute").createChannel("Aux");
        NBTTagCompound saved = writer.writeToNBT(new NBTTagCompound());

        NBTTagCompound badEntry = new NBTTagCompound();
        badEntry.setString("id", "corrupt-uuid");
        saved.getTagList("networks", 10).appendTag(badEntry);

        WirelessComputationSavedData reader = new WirelessComputationSavedData();
        reader.readFromNBT(saved);

        assertEquals(1, reader.getAllNetworks().size());
        WirelessComputationNetwork loaded = reader.getNetwork(validId);
        assertNotNull(loaded);
        assertEquals("Compute", loaded.getNetworkName());
        assertEquals(2, loaded.getChannels().size());
        assertNull(reader.getNetwork(UUID.randomUUID()));
    }
}
