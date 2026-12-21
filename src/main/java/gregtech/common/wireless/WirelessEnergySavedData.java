package gregtech.common.wireless;

import gregtech.api.util.GTLog;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.FMLCommonHandler;

import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Unified WorldSavedData for the wireless energy network system.
 * <p>
 * On first load, migrates data from the legacy GT5-style global energy data
 * and old network database.
 */
public class WirelessEnergySavedData extends WorldSavedData {

    public static final String DATA_NAME = "GregTech_WirelessEnergyNetworks";
    private static final String NBT_NETWORKS = "networks";
    private static final String NBT_REJECTED_NETWORKS = "rejectedNetworks";
    private static final String NBT_MIGRATED = "migrated";
    private static final String NBT_OVERRIDES = "overrides";

    private static WirelessEnergySavedData instance;

    private final Map<UUID, WirelessEnergyNetwork> networks = new HashMap<>();
    private NBTTagList rejectedNetworks = new NBTTagList();
    private boolean migrated = false;
    private @Nullable Path diskPath;
    private boolean corruptProtected;

    public WirelessEnergySavedData() {
        super(DATA_NAME);
    }

    public WirelessEnergySavedData(String name) {
        super(name);
    }

    // ==================== Instance Management ====================

    public static WirelessEnergySavedData getInstance() {
        return instance;
    }

    public static WirelessEnergySavedData loadOrCreate(World world) {
        Path resolvedDiskPath = resolveDiskPath(world);
        if (resolvedDiskPath != null) {
            if (instance != null && resolvedDiskPath.equals(instance.diskPath)) {
                return instance;
            }
            WirelessEnergySavedData data = loadFromDisk(resolvedDiskPath, world);
            instance = data;
            return data;
        }

        MapStorage storage = world.getMapStorage();
        if (storage == null) {
            GTLog.logger.error("WirelessEnergySavedData: MapStorage is null, cannot load data.");
            instance = new WirelessEnergySavedData();
            return instance;
        }

        WirelessEnergySavedData data = (WirelessEnergySavedData) storage
                .getOrLoadData(WirelessEnergySavedData.class, DATA_NAME);
        if (data == null) {
            data = new WirelessEnergySavedData();
            storage.setData(DATA_NAME, data);
            data.migrateFromLegacy(world);
        }
        instance = data;
        return data;
    }

    static WirelessEnergySavedData loadFromDisk(Path path, @Nullable World world) {
        WirelessSavedDataStore.LoadOutcome outcome = WirelessSavedDataStore.load(path);
        WirelessEnergySavedData data = new WirelessEnergySavedData();
        data.diskPath = path;
        if (outcome.status == WirelessSavedDataStore.STATUS_ABSENT) {
            if (world != null) {
                data.migrateFromLegacy(world);
            } else {
                data.migrated = true;
                data.markDirty();
            }
            return data;
        }
        if (outcome.status == WirelessSavedDataStore.STATUS_LOADED_PRIMARY) {
            data.readFromNBT(outcome.data);
            return data;
        }
        if (outcome.status == WirelessSavedDataStore.STATUS_RECOVERED_BACKUP) {
            GTLog.logger.error(
                    "WirelessEnergySavedData: Primary '{}' was unreadable ({}); recovered from backup '{}'.",
                    path, outcome.primaryError, WirelessSavedDataStore.backupPath(path));
            data.readFromNBT(outcome.data);
            data.markDirty();
            return data;
        }
        data.corruptProtected = true;
        GTLog.logger.error(
                "WirelessEnergySavedData: Refusing to overwrite corrupt data for '{}' (primary: {}; backup: {}). " +
                        "Wireless energy persistence is disabled until the file is repaired or removed.",
                path, outcome.primaryError, outcome.backupError);
        return data;
    }

    private static @Nullable Path resolveDiskPath(World world) {
        if (world.isRemote || world.getSaveHandler() == null) {
            return null;
        }
        File file = world.getSaveHandler().getMapFileFromName(DATA_NAME);
        return file != null ? file.toPath() : null;
    }

    public boolean isCorruptProtected() {
        return corruptProtected;
    }

    public static void clearInstance() {
        instance = null;
    }

    // ==================== Network Access ====================

    public WirelessEnergyNetwork getNetwork(UUID networkId) {
        return networks.get(networkId);
    }

    public WirelessEnergyNetwork getOrCreateNetwork(UUID networkId, String defaultName) {
        return networks.computeIfAbsent(networkId, id -> new WirelessEnergyNetwork(id, defaultName));
    }

    public Map<UUID, WirelessEnergyNetwork> getAllNetworks() {
        return Collections.unmodifiableMap(networks);
    }

    public WirelessEnergyNetwork removeNetwork(UUID networkId) {
        return networks.remove(networkId);
    }

    // ==================== Persistence ====================

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        networks.clear();
        migrated = nbt.getBoolean(NBT_MIGRATED);
        rejectedNetworks = nbt.getTagList(NBT_REJECTED_NETWORKS, 10).copy();

        NBTTagList list = nbt.getTagList(NBT_NETWORKS, 10);
        for (NBTBase tag : list) {
            NBTTagCompound networkTag = (NBTTagCompound) tag;
            try {
                WirelessEnergyNetwork network = WirelessEnergyNetwork.readFromNBT(networkTag);
                if (networks.putIfAbsent(network.getNetworkId(), network) != null) {
                    throw new IllegalArgumentException("Duplicate wireless network id " + network.getNetworkId());
                }
            } catch (IllegalArgumentException e) {
                rejectedNetworks.appendTag(networkTag.copy());
                GTLog.logger.error("WirelessEnergySavedData: Preserved unreadable network {}",
                        networkTag.getString("id"), e);
            }
        }

        // Load team resolver overrides
        Map<UUID, UUID> overrides = new HashMap<>();
        NBTTagList overrideList = nbt.getTagList(NBT_OVERRIDES, 10);
        for (int i = 0; i < overrideList.tagCount(); i++) {
            NBTTagCompound entry = overrideList.getCompoundTagAt(i);
            try {
                UUID player = UUID.fromString(entry.getString("player"));
                UUID network = UUID.fromString(entry.getString("network"));
                overrides.put(player, network);
            } catch (IllegalArgumentException e) {
                GTLog.logger.error("WirelessEnergySavedData: Malformed team override entry NBT: {}", entry, e);
            }
        }
        WirelessTeamResolver.loadOverrides(overrides);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean(NBT_MIGRATED, migrated);

        NBTTagList list = new NBTTagList();
        for (WirelessEnergyNetwork network : networks.values()) {
            list.appendTag(network.writeToNBT());
        }
        nbt.setTag(NBT_NETWORKS, list);
        if (!rejectedNetworks.isEmpty()) nbt.setTag(NBT_REJECTED_NETWORKS, rejectedNetworks.copy());

        // Save team resolver overrides
        NBTTagList overrideList = new NBTTagList();
        for (Map.Entry<UUID, UUID> entry : WirelessTeamResolver.getOverrides().entrySet()) {
            NBTTagCompound overrideTag = new NBTTagCompound();
            overrideTag.setString("player", entry.getKey().toString());
            overrideTag.setString("network", entry.getValue().toString());
            overrideList.appendTag(overrideTag);
        }
        nbt.setTag(NBT_OVERRIDES, overrideList);

        return nbt;
    }

    @Override
    public void markDirty() {
        if (corruptProtected) {
            return;
        }
        if (diskPath != null || (FMLCommonHandler.instance().getEffectiveSide().isServer() &&
                FMLCommonHandler.instance().getMinecraftServerInstance() != null)) {
            super.markDirty();
        }
    }

    @Override
    public void setDirty(boolean isDirty) {
        if (corruptProtected) {
            return;
        }
        super.setDirty(isDirty);
    }

    @Override
    public boolean isDirty() {
        return !corruptProtected && super.isDirty();
    }

    public void flushDirtyNetworks() {
        if (corruptProtected) {
            return;
        }
        boolean anyDirty = false;
        for (WirelessEnergyNetwork network : networks.values()) {
            if (network.checkAndClearDirty()) {
                anyDirty = true;
            }
        }
        if (anyDirty) {
            markDirty();
        }
    }

    public boolean saveToDiskIfDirty() {
        if (corruptProtected || diskPath == null || !isDirty()) {
            return false;
        }
        try {
            WirelessSavedDataStore.saveAtomic(diskPath, writeToNBT(new NBTTagCompound()));
            super.setDirty(false);
            return true;
        } catch (IOException e) {
            GTLog.logger.error("WirelessEnergySavedData: Failed to atomically save '{}' (leaving dirty for retry).",
                    diskPath, e);
            return false;
        }
    }

    public boolean flushAndSaveToDisk() {
        if (corruptProtected) {
            return false;
        }
        flushDirtyNetworks();
        return saveToDiskIfDirty();
    }

    // ==================== Legacy Migration ====================

    private static final String LEGACY_GLOBAL_ENERGY_DATA_NAME = "GregTech_WirelessEUWorldSavedData";
    private static final String LEGACY_GLOBAL_ENERGY_NBT_LIST = "GlobalEnergyList";
    private static final String LEGACY_GLOBAL_ENERGY_NBT_UUID = "uuid";
    private static final String LEGACY_GLOBAL_ENERGY_NBT_ENERGY = "energy";
    private static final String LEGACY_NETWORK_DB_DATA_NAME = "gtqt_network_data";

    private void migrateFromLegacy(World world) {
        GTLog.logger.info("WirelessEnergySavedData: Performing first-time migration from legacy data sources.");
        migrateFromGlobalEnergy(world);
        migrateFromNetworkDatabase(world);
        migrated = true;
        markDirty();
        GTLog.logger.info("WirelessEnergySavedData: Migration complete. {} networks created.", networks.size());
    }

    private void migrateFromGlobalEnergy(World world) {
        MapStorage storage = world.getMapStorage();
        if (storage == null) return;

        WorldSavedData legacyData = storage.getOrLoadData(LegacyGlobalEnergySavedData.class,
                LEGACY_GLOBAL_ENERGY_DATA_NAME);
        if (legacyData == null) return;

        LegacyGlobalEnergySavedData legacy = (LegacyGlobalEnergySavedData) legacyData;
        Map<UUID, BigInteger> globalEnergy = legacy.getEnergyMap();

        if (globalEnergy.isEmpty()) return;

        GTLog.logger.info("WirelessEnergySavedData: Migrating {} entries from legacy global energy data.",
                globalEnergy.size());

        for (Map.Entry<UUID, BigInteger> entry : globalEnergy.entrySet()) {
            UUID networkId = entry.getKey();
            BigInteger energy = entry.getValue();
            if (energy.signum() <= 0) continue;

            WirelessEnergyNetwork network = getOrCreateNetwork(networkId, "Migrated Network");
            network.setStored(network.getStored().add(energy));
        }
    }

    private void migrateFromNetworkDatabase(World world) {
        MapStorage storage = world.getMapStorage();
        if (storage == null) return;

        WorldSavedData legacyData = storage.getOrLoadData(
                LegacyNetworkDatabaseSavedData.class, LEGACY_NETWORK_DB_DATA_NAME);
        if (legacyData == null) return;

        LegacyNetworkDatabaseSavedData legacy = (LegacyNetworkDatabaseSavedData) legacyData;
        Map<UUID, String> legacyNetworks = legacy.getNetworkNames();

        for (Map.Entry<UUID, String> entry : legacyNetworks.entrySet()) {
            UUID ownerId = entry.getKey();
            String networkName = entry.getValue();
            UUID networkId = WirelessTeamResolver.resolveNetworkId(ownerId);
            getOrCreateNetwork(networkId,
                    networkName != null && !networkName.isEmpty() ? networkName : "Wireless Network");
        }
    }

    // ==================== Legacy Data Readers ====================

    public static class LegacyGlobalEnergySavedData extends WorldSavedData {
        private final Map<UUID, BigInteger> energyMap = new HashMap<>();

        public LegacyGlobalEnergySavedData() {
            super(LEGACY_GLOBAL_ENERGY_DATA_NAME);
        }

        public LegacyGlobalEnergySavedData(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            energyMap.clear();
            NBTTagList energyList = nbt.getTagList(LEGACY_GLOBAL_ENERGY_NBT_LIST, 10);
            for (int i = 0; i < energyList.tagCount(); i++) {
                NBTTagCompound entry = energyList.getCompoundTagAt(i);
                try {
                    UUID uuid = UUID.fromString(entry.getString(LEGACY_GLOBAL_ENERGY_NBT_UUID));
                    byte[] energyBytes = entry.getByteArray(LEGACY_GLOBAL_ENERGY_NBT_ENERGY);
                    energyMap.put(uuid, new BigInteger(energyBytes));
                } catch (IllegalArgumentException e) {
                    GTLog.logger.error("LegacyGlobalEnergySavedData: Malformed legacy energy entry NBT: {}", entry, e);
                }
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            return nbt;
        }

        public Map<UUID, BigInteger> getEnergyMap() {
            return Collections.unmodifiableMap(energyMap);
        }
    }

    public static class LegacyNetworkDatabaseSavedData extends WorldSavedData {
        private final Map<UUID, String> networkNames = new HashMap<>();

        public LegacyNetworkDatabaseSavedData() {
            super(LEGACY_NETWORK_DB_DATA_NAME);
        }

        public LegacyNetworkDatabaseSavedData(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            networkNames.clear();
            NBTTagList list = nbt.getTagList("networks", 10);
            for (NBTBase tag : list) {
                NBTTagCompound nodeTag = (NBTTagCompound) tag;
                try {
                    UUID owner = UUID.fromString(nodeTag.getString("owner"));
                    String networkName = nodeTag.getString("name");
                    networkNames.put(owner, networkName);
                } catch (IllegalArgumentException e) {
                    GTLog.logger.error("LegacyNetworkDatabaseSavedData: Malformed legacy network entry NBT: {}",
                            nodeTag, e);
                }
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            return nbt;
        }

        public Map<UUID, String> getNetworkNames() {
            return Collections.unmodifiableMap(networkNames);
        }
    }
}
