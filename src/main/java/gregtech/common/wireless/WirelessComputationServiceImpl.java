package gregtech.common.wireless;

import gregtech.api.capability.IDataAccessHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.recipes.Recipe;
import gregtech.api.util.GTLog;
import gregtech.api.wireless.IWirelessComputationService;
import gregtech.api.wireless.WirelessComputationView;

import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server lifecycle owner and API implementation for the wireless computation
 * network. Uplink cloud computation hatches register into team channels;
 * downlink hatches request CWU/t which is aggregated across the channel's
 * registered nodes (passing the same {@code seen} collection through each
 * node, so provider-level per-tick accounting prevents overselling exactly
 * as in the optical network).
 */
public class WirelessComputationServiceImpl implements IWirelessComputationService {

    /** Heartbeat cadence of uplink hatches is 20 ticks; 200 ticks without a beat means the node is gone. */
    private static final long STALE_THRESHOLD_TICKS = 200;
    /** How often stale-node cleanup runs. */
    private static final long CLEANUP_INTERVAL_TICKS = 100;

    private static WirelessComputationServiceImpl INSTANCE;
    private WirelessComputationSavedData savedData;
    private long serverTick;
    private long cleanupTimer;

    public static WirelessComputationServiceImpl getInstance() { return INSTANCE; }
    public static IWirelessComputationService getService() { return INSTANCE; }

    public long getServerTick() {
        return serverTick;
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        World world = event.getWorld();
        if (world.isRemote || world.provider.getDimension() != 0) return;
        INSTANCE = this;
        serverTick = 0L;
        cleanupTimer = 0L;
        savedData = WirelessComputationSavedData.loadOrCreate(world);
        GTLog.logger.info("WirelessComputationService: Initialized team computation channel service.");
    }

    @SubscribeEvent
    public void onWorldSave(WorldEvent.Save event) {
        World world = event.getWorld();
        if (world.isRemote || world.provider.getDimension() != 0 || savedData == null) return;
        savedData.flushAndSaveToDisk();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world.isRemote || world.provider.getDimension() != 0) return;
        if (savedData != null) savedData.flushAndSaveToDisk();
        savedData = null;
        serverTick = 0L;
        cleanupTimer = 0L;
        WirelessComputationSavedData.clearInstance();
        INSTANCE = null;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || savedData == null || savedData.isCorruptProtected()) return;
        serverTick++;
        boolean anyDirty = false;
        for (Map.Entry<UUID, WirelessComputationNetwork> entry : savedData.getAllNetworks().entrySet()) {
            WirelessComputationNetwork network = entry.getValue();
            network.tickStats();
            network.resetTickAccounting();
            anyDirty |= network.checkAndClearDirty();
        }
        if (anyDirty) savedData.markDirty();

        if (++cleanupTimer >= CLEANUP_INTERVAL_TICKS) {
            cleanupTimer = 0;
            long staleBefore = serverTick - STALE_THRESHOLD_TICKS;
            for (WirelessComputationNetwork network : savedData.getAllNetworks().values()) {
                for (WirelessComputationChannel channel : network.getChannels()) {
                    channel.removeStaleNodes(staleBefore);
                    channel.removeStaleDataNodes(staleBefore);
                }
            }
        }
    }

    @Override
    public WirelessComputationView getView(UUID actor, int channelId) {
        WirelessComputationNetwork network = getNetwork(actor, false);
        if (network == null) return WirelessComputationView.EMPTY;
        WirelessComputationChannel channel = network.getChannel(channelId);
        return channel == null ? WirelessComputationView.EMPTY : toView(network, channel);
    }

    @Override
    public List<WirelessComputationView> getChannels(UUID actor) {
        WirelessComputationNetwork network = getNetwork(actor, false);
        if (network == null) return new ArrayList<>();
        List<WirelessComputationView> views = new ArrayList<>();
        for (WirelessComputationChannel channel : network.getChannels()) {
            views.add(toView(network, channel));
        }
        return views;
    }

    @Override
    public int createChannel(UUID actor, String name) {
        WirelessComputationNetwork network = getNetwork(actor, true, false);
        if (network == null) return -1;
        WirelessComputationChannel channel = network.createChannel(name);
        network.checkAndClearDirty();
        markSavedDataDirty();
        return channel.getChannelId();
    }

    @Override
    public boolean renameChannel(UUID actor, int channelId, String name) {
        WirelessComputationNetwork network = getNetwork(actor, false);
        if (network == null || !network.renameChannel(channelId, name)) return false;
        WirelessComputationChannel channel = network.getChannel(channelId);
        if (channel != null) channel.checkAndClearDirty();
        markSavedDataDirty();
        return true;
    }

    @Override
    public boolean deleteChannel(UUID actor, int channelId) {
        WirelessComputationNetwork network = getNetwork(actor, false);
        if (network == null || !network.deleteChannel(channelId)) return false;
        network.checkAndClearDirty();
        markSavedDataDirty();
        return true;
    }

    @Override
    public void registerProvider(UUID actor, int channelId, String key, int tier, int dimension, long position,
                                 IOpticalComputationProvider provider) {
        WirelessComputationNetwork network = getNetwork(actor, channelId == WirelessComputationNetwork.DEFAULT_CHANNEL_ID);
        if (network == null) return;
        WirelessComputationChannel channel = network.getChannel(channelId);
        if (channel == null) return;
        channel.registerNode(key, tier, dimension, position, provider, serverTick);
    }

    @Override
    public void unregisterProvider(UUID actor, int channelId, String key) {
        WirelessComputationNetwork network = getNetwork(actor, false);
        if (network == null) return;
        WirelessComputationChannel channel = network.getChannel(channelId);
        if (channel != null) {
            channel.unregisterNode(key);
        }
    }

    public boolean unregisterProvider(UUID actor, int channelId, String key,
                                      IOpticalComputationProvider expectedProvider) {
        return unregisterProviderFromNetwork(WirelessTeamResolver.resolveNetworkId(actor),
                channelId, key, expectedProvider);
    }

    public boolean unregisterProviderFromNetwork(UUID networkId, int channelId, String key,
                                                 IOpticalComputationProvider expectedProvider) {
        if (savedData == null || savedData.isCorruptProtected() || networkId == null) return false;
        WirelessComputationNetwork network = savedData.getNetwork(networkId);
        if (network == null) return false;
        WirelessComputationChannel channel = network.getChannel(channelId);
        return channel != null && channel.unregisterNode(key, expectedProvider);
    }

    @Override
    public int requestCWUt(UUID actor, int channelId, int cwut, boolean simulate,
                           Collection<IOpticalComputationProvider> seen) {
        if (cwut <= 0) return 0;
        WirelessComputationNetwork network = getNetwork(actor, false);
        if (network == null) return 0;
        WirelessComputationChannel channel = network.getChannel(channelId);
        if (channel == null) return 0;
        return channel.requestCWUt(cwut, simulate, seen);
    }

    @Override
    public void registerDataProvider(UUID actor, int channelId, String key, int dimension, long position,
                                     IDataAccessHatch provider) {
        WirelessComputationNetwork network = getNetwork(actor,
                channelId == WirelessComputationNetwork.DEFAULT_CHANNEL_ID);
        if (network == null) return;
        WirelessComputationChannel channel = network.getChannel(channelId);
        if (channel == null) return;
        channel.registerDataNode(key, dimension, position, provider, serverTick);
    }

    @Override
    public void unregisterDataProvider(UUID actor, int channelId, String key) {
        WirelessComputationNetwork network = getNetwork(actor, false);
        if (network == null) return;
        WirelessComputationChannel channel = network.getChannel(channelId);
        if (channel != null) {
            channel.unregisterDataNode(key);
        }
    }

    public boolean unregisterDataProvider(UUID actor, int channelId, String key,
                                          IDataAccessHatch expectedProvider) {
        return unregisterDataProviderFromNetwork(WirelessTeamResolver.resolveNetworkId(actor),
                channelId, key, expectedProvider);
    }

    public boolean unregisterDataProviderFromNetwork(UUID networkId, int channelId, String key,
                                                     IDataAccessHatch expectedProvider) {
        if (savedData == null || savedData.isCorruptProtected() || networkId == null) return false;
        WirelessComputationNetwork network = savedData.getNetwork(networkId);
        if (network == null) return false;
        WirelessComputationChannel channel = network.getChannel(channelId);
        return channel != null && channel.unregisterDataNode(key, expectedProvider);
    }

    @Override
    public boolean isRecipeAvailable(UUID actor, int channelId, Recipe recipe, Collection<IDataAccessHatch> seen) {
        WirelessComputationNetwork network = getNetwork(actor, false);
        if (network == null) return false;
        WirelessComputationChannel channel = network.getChannel(channelId);
        return channel != null && channel.isRecipeAvailable(recipe, seen);
    }

    @Override
    public int getDataNodeCount(UUID actor, int channelId) {
        WirelessComputationNetwork network = getNetwork(actor, false);
        if (network == null) return 0;
        WirelessComputationChannel channel = network.getChannel(channelId);
        return channel == null ? 0 : channel.getDataNodeCount();
    }

    private WirelessComputationNetwork getNetwork(UUID actor, boolean create) {
        return getNetwork(actor, create, create);
    }

    private WirelessComputationNetwork getNetwork(UUID actor, boolean create, boolean markDirtyOnCreate) {
        if (savedData == null || savedData.isCorruptProtected()) return null;
        UUID networkId = WirelessTeamResolver.resolveNetworkId(actor);
        if (networkId == null) return null;
        WirelessComputationNetwork existing = savedData.getNetwork(networkId);
        if (existing != null || !create) return existing;
        WirelessComputationNetwork created = savedData.getOrCreateNetwork(networkId, "Wireless Network");
        if (markDirtyOnCreate) {
            markSavedDataDirty();
        }
        return created;
    }

    private void markSavedDataDirty() {
        if (!savedData.isDirty()) savedData.markDirty();
    }

    private static WirelessComputationView toView(WirelessComputationNetwork network,
                                                  WirelessComputationChannel channel) {
        return new WirelessComputationView(network.getNetworkId(), channel.getChannelId(), channel.getName(),
                channel.getMaxCWUt(), channel.getAllocatedThisTick(), channel.getAllocatedPerSecond(),
                channel.getNodeCount(), channel.getDataNodeCount());
    }
}
