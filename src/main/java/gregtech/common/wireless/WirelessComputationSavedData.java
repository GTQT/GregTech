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
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * WorldSavedData for the wireless computation network system.
 * Persists channel definitions only — uplink nodes are runtime registrations
 * re-established by the hatches after every world reload.
 */
public class WirelessComputationSavedData extends WorldSavedData {

    public static final String DATA_NAME = "GregTech_WirelessComputationNetworks";
    private static final String NBT_NETWORKS = "networks";

    private static WirelessComputationSavedData instance;

    private final Map<UUID, WirelessComputationNetwork> networks = new HashMap<>();
    private @Nullable Path diskPath;
    private boolean corruptProtected;

    public WirelessComputationSavedData() {
        super(DATA_NAME);
    }

    public WirelessComputationSavedData(String name) {
        super(name);
    }

    // ==================== Instance Management ====================

    public static WirelessComputationSavedData getInstance() {
        return instance;
    }

    public static WirelessComputationSavedData loadOrCreate(World world) {
        Path resolvedDiskPath = resolveDiskPath(world);
        if (resolvedDiskPath != null) {
            if (instance != null && resolvedDiskPath.equals(instance.diskPath)) {
                return instance;
            }
            WirelessComputationSavedData data = loadFromDisk(resolvedDiskPath);
            instance = data;
            return data;
        }

        MapStorage storage = world.getMapStorage();
        if (storage == null) {
            GTLog.logger.error("WirelessComputationSavedData: MapStorage is null, cannot load data.");
            instance = new WirelessComputationSavedData();
            return instance;
        }

        WirelessComputationSavedData data = (WirelessComputationSavedData) storage
                .getOrLoadData(WirelessComputationSavedData.class, DATA_NAME);
        if (data == null) {
            data = new WirelessComputationSavedData();
            storage.setData(DATA_NAME, data);
        }
        instance = data;
        return data;
    }

    static WirelessComputationSavedData loadFromDisk(Path path) {
        WirelessSavedDataStore.LoadOutcome outcome = WirelessSavedDataStore.load(path);
        WirelessComputationSavedData data = new WirelessComputationSavedData();
        data.diskPath = path;
        if (outcome.status == WirelessSavedDataStore.STATUS_ABSENT) {
            return data;
        }
        if (outcome.status == WirelessSavedDataStore.STATUS_LOADED_PRIMARY) {
            data.readFromNBT(outcome.data);
            return data;
        }
        if (outcome.status == WirelessSavedDataStore.STATUS_RECOVERED_BACKUP) {
            GTLog.logger.error(
                    "WirelessComputationSavedData: Primary '{}' was unreadable ({}); recovered from backup '{}'.",
                    path, outcome.primaryError, WirelessSavedDataStore.backupPath(path));
            data.readFromNBT(outcome.data);
            data.markDirty();
            return data;
        }
        data.corruptProtected = true;
        GTLog.logger.error(
                "WirelessComputationSavedData: Refusing to overwrite corrupt data for '{}' (primary: {}; backup: {}). " +
                        "Wireless computation persistence is disabled until the file is repaired or removed.",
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

    public WirelessComputationNetwork getNetwork(UUID networkId) {
        return networks.get(networkId);
    }

    public WirelessComputationNetwork getOrCreateNetwork(UUID networkId, String defaultName) {
        return networks.computeIfAbsent(networkId, id -> new WirelessComputationNetwork(id, defaultName));
    }

    public WirelessComputationNetwork removeNetwork(UUID networkId) {
        return networks.remove(networkId);
    }

    public Map<UUID, WirelessComputationNetwork> getAllNetworks() {
        return Collections.unmodifiableMap(networks);
    }

    // ==================== Persistence ====================

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        networks.clear();

        NBTTagList list = nbt.getTagList(NBT_NETWORKS, 10);
        for (NBTBase tag : list) {
            NBTTagCompound networkTag = (NBTTagCompound) tag;
            try {
                WirelessComputationNetwork network = WirelessComputationNetwork.readFromNBT(networkTag);
                networks.put(network.getNetworkId(), network);
            } catch (IllegalArgumentException e) {
                GTLog.logger.error("WirelessComputationSavedData: Malformed network entry NBT: {}", networkTag, e);
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (WirelessComputationNetwork network : networks.values()) {
            list.appendTag(network.writeToNBT());
        }
        nbt.setTag(NBT_NETWORKS, list);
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
        for (WirelessComputationNetwork network : networks.values()) {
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
            GTLog.logger.error("WirelessComputationSavedData: Failed to atomically save '{}' (leaving dirty for retry).",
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
}
