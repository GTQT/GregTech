package gregtech.common.wireless;

import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessEnergySavedDataLifecycleTest {

    @AfterEach
    void tearDown() {
        WirelessEnergySavedData.clearInstance();
        WirelessTeamResolver.clearOverrides();
    }

    @Test
    void constructorsAndLoadOrCreateHandleNullAndInMemoryStorage() {
        assertEquals("custom_name", new WirelessEnergySavedData("custom_name").mapName);
        assertNull(WirelessEnergySavedData.getInstance());

        WirelessEnergySavedData noStorage = WirelessEnergySavedData.loadOrCreate(new HeadlessServerWorld());
        assertSame(noStorage, WirelessEnergySavedData.getInstance());
        WirelessEnergySavedData.clearInstance();
        assertNull(WirelessEnergySavedData.getInstance());

        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WirelessEnergySavedData created = WirelessEnergySavedData.loadOrCreate(world);
        assertSame(created, WirelessEnergySavedData.loadOrCreate(world));
        assertTrue(created.writeToNBT(new NBTTagCompound()).getBoolean("migrated"));
        assertFalse(created.writeToNBT(new NBTTagCompound()).hasKey("rejectedNetworks"));
    }

    @Test
    void loadOrCreateMigratesPositiveLegacyEnergyAndNamedOrBlankNetworks() {
        UUID posId = UUID.randomUUID();
        UUID zeroId = UUID.randomUUID();
        UUID negId = UUID.randomUUID();
        UUID namedId = UUID.randomUUID();
        UUID blankId = UUID.randomUUID();
        WirelessTeamResolver.setOverride(posId, posId);
        WirelessTeamResolver.setOverride(namedId, namedId);
        WirelessTeamResolver.setOverride(blankId, blankId);

        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        world.getMapStorage().setData("GregTech_WirelessEUWorldSavedData",
                legacyEnergy(entry(posId, 500L), entry(zeroId, 0L), entry(negId, -50L)));
        world.getMapStorage().setData("gtqt_network_data",
                legacyDb(dbEntry(posId, "ShouldKeepMigratedName"), dbEntry(namedId, "NamedNet"), dbEntry(blankId, "")));

        WirelessEnergySavedData loaded = WirelessEnergySavedData.loadOrCreate(world);

        assertEquals(3, loaded.getAllNetworks().size());
        assertEquals(BigInteger.valueOf(500L), loaded.getNetwork(posId).getStored());
        assertEquals("Migrated Network", loaded.getNetwork(posId).getNetworkName());
        assertEquals("NamedNet", loaded.getNetwork(namedId).getNetworkName());
        assertEquals("Wireless Network", loaded.getNetwork(blankId).getNetworkName());
        assertNull(loaded.getNetwork(zeroId));
        assertNull(loaded.getNetwork(negId));
    }

    @Test
    void loadOrCreateHandlesEmptyLegacyEnergyAndLegacyConstructors() {
        WirelessEnergySavedData.LegacyGlobalEnergySavedData emptyEnergy =
                new WirelessEnergySavedData.LegacyGlobalEnergySavedData("legacy_e");
        WirelessEnergySavedData.LegacyNetworkDatabaseSavedData namedDb =
                new WirelessEnergySavedData.LegacyNetworkDatabaseSavedData("legacy_db");
        NBTTagCompound probe = new NBTTagCompound();
        probe.setInteger("marker", 1);

        assertSame(probe, emptyEnergy.writeToNBT(probe));
        assertSame(probe, namedDb.writeToNBT(probe));

        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        world.getMapStorage().setData("GregTech_WirelessEUWorldSavedData", emptyEnergy);
        WirelessEnergySavedData loaded = WirelessEnergySavedData.loadOrCreate(world);

        assertTrue(loaded.getAllNetworks().isEmpty());
        assertTrue(loaded.writeToNBT(new NBTTagCompound()).getBoolean("migrated"));

        WirelessEnergySavedData.LegacyGlobalEnergySavedData populatedEnergy = legacyEnergy(entry(UUID.randomUUID(), 10L));
        WirelessEnergySavedData.LegacyNetworkDatabaseSavedData populatedDb = legacyDb(dbEntry(UUID.randomUUID(), "Old"));
        assertEquals(1, populatedEnergy.getEnergyMap().size());
        assertEquals(1, populatedDb.getNetworkNames().size());
        populatedEnergy.readFromNBT(new NBTTagCompound()); populatedDb.readFromNBT(new NBTTagCompound());
        assertTrue(populatedEnergy.getEnergyMap().isEmpty());
        assertTrue(populatedDb.getNetworkNames().isEmpty());
    }

    @Test
    void removeNetworkAndReadFromNbtHandleDuplicatesAndBadOverrideNetwork() {
        UUID dupId = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        NBTTagCompound existingRejected = new NBTTagCompound();
        existingRejected.setString("id", "old-rejected");
        NBTTagCompound first = new WirelessEnergyNetwork(dupId, "First").writeToNBT();
        NBTTagCompound second = new WirelessEnergyNetwork(dupId, "Second").writeToNBT();
        NBTTagCompound badOverride = new NBTTagCompound();
        badOverride.setString("player", player.toString());
        badOverride.setString("network", "bad-uuid");

        NBTTagCompound root = new NBTTagCompound();
        root.setTag("rejectedNetworks", listOf(existingRejected));
        root.setTag("networks", listOf(first, second));
        root.setTag("overrides", listOf(badOverride));

        WirelessEnergySavedData data = new WirelessEnergySavedData();
        data.getOrCreateNetwork(UUID.randomUUID(), "Stale");
        data.readFromNBT(root);

        assertEquals(1, data.getAllNetworks().size());
        assertEquals("First", data.getNetwork(dupId).getNetworkName());
        assertTrue(WirelessTeamResolver.getOverrides().isEmpty());
        assertEquals(2, data.writeToNBT(new NBTTagCompound()).getTagList("rejectedNetworks", 10).tagCount());
        assertNotNull(data.removeNetwork(dupId));
        assertNull(data.removeNetwork(dupId));
    }

    @Test
    void flushDirtyNetworksClearsEveryNetworkAndRespectsCleanAndNullServer() {
        SpySavedData spy = new SpySavedData();
        WirelessEnergyNetwork first = spy.getOrCreateNetwork(UUID.randomUUID(), "A");
        WirelessEnergyNetwork second = spy.getOrCreateNetwork(UUID.randomUUID(), "B");

        spy.flushDirtyNetworks();
        assertEquals(0, spy.dirtyCalls);

        first.setStored(BigInteger.TEN);
        second.setStored(BigInteger.ONE);
        spy.flushDirtyNetworks();
        assertEquals(1, spy.dirtyCalls);
        assertFalse(first.checkAndClearDirty());
        assertFalse(second.checkAndClearDirty());

        WirelessEnergySavedData plain = new WirelessEnergySavedData();
        plain.markDirty();
        assertFalse(plain.isDirty());
    }

    private static WirelessEnergySavedData.LegacyGlobalEnergySavedData legacyEnergy(NBTTagCompound... entries) {
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("GlobalEnergyList", listOf(entries));
        WirelessEnergySavedData.LegacyGlobalEnergySavedData data =
                new WirelessEnergySavedData.LegacyGlobalEnergySavedData();
        data.readFromNBT(root);
        return data;
    }

    private static WirelessEnergySavedData.LegacyNetworkDatabaseSavedData legacyDb(NBTTagCompound... entries) {
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("networks", listOf(entries));
        WirelessEnergySavedData.LegacyNetworkDatabaseSavedData data =
                new WirelessEnergySavedData.LegacyNetworkDatabaseSavedData();
        data.readFromNBT(root);
        return data;
    }

    private static NBTTagCompound entry(UUID id, long amount) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("uuid", id.toString());
        tag.setByteArray("energy", BigInteger.valueOf(amount).toByteArray());
        return tag;
    }

    private static NBTTagCompound dbEntry(UUID owner, String name) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("owner", owner.toString());
        tag.setString("name", name);
        return tag;
    }

    private static NBTTagList listOf(NBTTagCompound... tags) {
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound tag : tags) list.appendTag(tag);
        return list;
    }

    private static final class SpySavedData extends WirelessEnergySavedData {
        int dirtyCalls;

        @Override
        public void markDirty() {
            dirtyCalls++;
        }
    }
}
