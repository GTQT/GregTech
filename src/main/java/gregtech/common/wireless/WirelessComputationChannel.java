package gregtech.common.wireless;

import gregtech.api.GTValues;
import gregtech.api.capability.IDataAccessHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.recipes.Recipe;

import net.minecraft.nbt.NBTTagCompound;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A named computation channel inside a team's wireless computation network.
 * Holds the runtime pool of registered uplink nodes, wireless optical data
 * source nodes, and rolling allocation statistics. Capacity is simply the sum
 * of the registered computation nodes' CWT[tier].
 */
public final class WirelessComputationChannel {

    private static final int STATS_WINDOW_TICKS = 20;

    private final int channelId;
    private String name;
    private final Map<String, ComputationNode> nodes = new LinkedHashMap<>();
    private final Map<String, OpticalDataNode> dataNodes = new LinkedHashMap<>();
    private int capacity;
    private int allocatedThisTick;
    private int allocatedThisWindow;
    private int allocatedPerSecond;
    private int windowTickCounter;
    private boolean dirty;
    private boolean traversingRequest;

    public WirelessComputationChannel(int channelId, String name) {
        this.channelId = channelId;
        this.name = name;
    }

    // ==================== Node Registration ====================

    public boolean registerNode(String key, int tier, int dimension, long position,
                                IOpticalComputationProvider provider, long gameTime) {
        ComputationNode previous = nodes.get(key);
        if (previous == null) {
            capacity += capacityOfTier(tier);
            nodes.put(key, new ComputationNode(key, tier, dimension, position, provider, gameTime));
            return true;
        }
        if (previous.getProvider() == provider && previous.getTier() == tier &&
                previous.getDimension() == dimension && previous.getPosition() == position) {
            previous.touch(gameTime);
            return false;
        }
        if (previous.getTier() != tier) {
            capacity = Math.max(0, capacity - capacityOfTier(previous.getTier()) + capacityOfTier(tier));
        }
        nodes.put(key, new ComputationNode(key, tier, dimension, position, provider, gameTime));
        return false;
    }

    public boolean unregisterNode(String key) {
        ComputationNode removed = nodes.remove(key);
        if (removed != null) {
            capacity = Math.max(0, capacity - capacityOfTier(removed.getTier()));
        }
        return removed != null;
    }

    public boolean unregisterNode(String key, IOpticalComputationProvider expectedProvider) {
        ComputationNode existing = nodes.get(key);
        if (existing == null || existing.getProvider() != expectedProvider) return false;
        nodes.remove(key);
        capacity = Math.max(0, capacity - capacityOfTier(existing.getTier()));
        return true;
    }

    public boolean touchNode(String key, long gameTime) {
        ComputationNode node = nodes.get(key);
        if (node == null) return false;
        node.touch(gameTime);
        return true;
    }

    /** Removes nodes whose last heartbeat is older than the given game time (stale cleanup). */
    public int removeStaleNodes(long staleBefore) {
        int removed = 0;
        var iterator = nodes.values().iterator();
        while (iterator.hasNext()) {
            ComputationNode node = iterator.next();
            if (node.getLastSeen() < staleBefore) {
                iterator.remove();
                capacity = Math.max(0, capacity - capacityOfTier(node.getTier()));
                removed++;
            }
        }
        return removed;
    }

    // ==================== Optical Data Nodes ====================

    public boolean registerDataNode(String key, int dimension, long position,
                                    IDataAccessHatch provider, long gameTime) {
        OpticalDataNode previous = dataNodes.get(key);
        if (previous == null) {
            dataNodes.put(key, new OpticalDataNode(key, dimension, position, provider, gameTime));
            return true;
        }
        if (previous.getProvider() == provider && previous.getDimension() == dimension &&
                previous.getPosition() == position) {
            previous.touch(gameTime);
            return false;
        }
        dataNodes.put(key, new OpticalDataNode(key, dimension, position, provider, gameTime));
        return false;
    }

    public boolean unregisterDataNode(String key) {
        return dataNodes.remove(key) != null;
    }

    public boolean unregisterDataNode(String key, IDataAccessHatch expectedProvider) {
        OpticalDataNode existing = dataNodes.get(key);
        if (existing == null || existing.getProvider() != expectedProvider) return false;
        dataNodes.remove(key);
        return true;
    }

    public int removeStaleDataNodes(long staleBefore) {
        int removed = 0;
        var iterator = dataNodes.values().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getLastSeen() < staleBefore) {
                iterator.remove();
                removed++;
            }
        }
        return removed;
    }

    public boolean isRecipeAvailable(Recipe recipe, Collection<IDataAccessHatch> seen) {
        for (OpticalDataNode node : dataNodes.values()) {
            IDataAccessHatch provider = node.getProvider();
            if (provider == null || seen.contains(provider)) continue;
            if (provider.isRecipeAvailable(recipe, seen)) return true;
        }
        return false;
    }

    private static int capacityOfTier(int tier) {
        if (tier < 0 || tier >= GTValues.CWT.length) return 0;
        return GTValues.CWT[tier];
    }

    // ==================== Allocation ====================

    /**
     * Aggregates a CWU/t request across the registered nodes in registration
     * order, passing the same {@code seen} collection through each node so the
     * underlying provider chain stays cycle-free and its per-tick accounting
     * prevents overselling (same guarantee as the optical network).
     */
    public int requestCWUt(int cwut, boolean simulate, Collection<IOpticalComputationProvider> seen) {
        if (cwut <= 0 || nodes.isEmpty() || traversingRequest) return 0;
        traversingRequest = true;
        try {
            int remaining = cwut;
            for (ComputationNode node : nodes.values()) {
                if (remaining <= 0) break;
                IOpticalComputationProvider provider = node.getProvider();
                if (provider == null) continue;
                int supplied = provider.requestCWUt(remaining, simulate, seen);
                if (supplied > 0) remaining = Math.max(0, remaining - supplied);
            }
            int allocated = cwut - remaining;
            if (allocated > 0 && !simulate) {
                allocatedThisTick += allocated;
                allocatedThisWindow += allocated;
            }
            return allocated;
        } finally {
            traversingRequest = false;
        }
    }

    /** Total capacity offered by this channel: sum of registered CWT[tier]. */
    public int getMaxCWUt() {
        return capacity;
    }

    public int getNodeCount() {
        return nodes.size();
    }

    public int getDataNodeCount() {
        return dataNodes.size();
    }

    public void tickStats() {
        if (++windowTickCounter < STATS_WINDOW_TICKS) return;
        allocatedPerSecond = allocatedThisWindow;
        allocatedThisWindow = 0;
        windowTickCounter = 0;
    }

    public void resetTickAccounting() {
        allocatedThisTick = 0;
    }

    // ==================== Persistence ====================

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("id", channelId);
        tag.setString("name", name);
        return tag;
    }

    public static WirelessComputationChannel readFromNBT(NBTTagCompound tag) {
        return new WirelessComputationChannel(tag.getInteger("id"), tag.getString("name"));
    }

    // ==================== Accessors ====================

    public int getChannelId() { return channelId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; dirty = true; }
    public int getAllocatedThisTick() { return allocatedThisTick; }
    public int getAllocatedPerSecond() { return allocatedPerSecond; }
    public Collection<ComputationNode> getNodes() { return nodes.values(); }
    public boolean checkAndClearDirty() { boolean wasDirty = dirty; dirty = false; return wasDirty; }
}
