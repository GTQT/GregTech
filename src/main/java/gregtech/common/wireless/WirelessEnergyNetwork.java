package gregtech.common.wireless;

import gregtech.api.util.GTLog;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import java.math.BigInteger;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A team's wireless account. Energy is partitioned into named channels, each
 * with an independent unbounded {@link BigInteger} balance and statistics.
 */
public class WirelessEnergyNetwork {

    public static final int DEFAULT_CHANNEL_ID = 0;
    private static final String NBT_CHANNELS = "channels";
    private static final String NBT_REJECTED_CHANNELS = "rejectedChannels";

    private final UUID networkId;
    private String networkName;
    private final Map<Integer, WirelessEnergyChannel> channels = new LinkedHashMap<>();
    private NBTTagList rejectedChannels = new NBTTagList();
    private int nextChannelId = 1;
    private boolean dirty;

    public WirelessEnergyNetwork(UUID networkId, String networkName) {
        this.networkId = networkId;
        this.networkName = networkName;
        channels.put(DEFAULT_CHANNEL_ID, new WirelessEnergyChannel(DEFAULT_CHANNEL_ID, "Main"));
    }

    public WirelessEnergyChannel getDefaultChannel() {
        return channels.get(DEFAULT_CHANNEL_ID);
    }

    public WirelessEnergyChannel getChannel(int channelId) {
        return channels.get(channelId);
    }

    public Collection<WirelessEnergyChannel> getChannels() {
        return channels.values();
    }

    public WirelessEnergyChannel createChannel(String name) {
        if (nextChannelId == Integer.MAX_VALUE) {
            throw new IllegalStateException("Wireless channel IDs exhausted in network " + networkId);
        }
        int id = nextChannelId++;
        WirelessEnergyChannel channel = new WirelessEnergyChannel(id, normalizeChannelName(name, id));
        channels.put(id, channel);
        dirty = true;
        return channel;
    }

    public boolean renameChannel(int channelId, String name) {
        WirelessEnergyChannel channel = channels.get(channelId);
        if (channel == null) return false;
        channel.setName(normalizeChannelName(name, channelId));
        return true;
    }

    /**
     * Deletes a channel when at least one other channel remains and divides its balance evenly
     * across the remaining channels. Any remainder is assigned in stable channel order.
     */
    public boolean deleteChannel(int channelId) {
        WirelessEnergyChannel candidate = channels.get(channelId);
        if (channels.size() <= 1 || candidate == null || candidate.hasPendingReservation()) return false;
        WirelessEnergyChannel deleted = channels.remove(channelId);
        BigInteger[] division = deleted.getStored().divideAndRemainder(BigInteger.valueOf(channels.size()));
        int remainder = division[1].intValue();
        for (WirelessEnergyChannel channel : channels.values()) {
            BigInteger allocation = division[0];
            if (remainder-- > 0) allocation = allocation.add(BigInteger.ONE);
            channel.insert(allocation);
        }
        dirty = true;
        return true;
    }

    public void tickStats() {
        channels.values().forEach(WirelessEnergyChannel::tickStats);
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", networkId.toString());
        tag.setString("name", networkName);
        tag.setInteger("nextChannelId", nextChannelId);

        NBTTagList channelList = new NBTTagList();
        channels.values().forEach(channel -> channelList.appendTag(channel.writeToNBT()));
        tag.setTag(NBT_CHANNELS, channelList);
        if (!rejectedChannels.isEmpty()) tag.setTag(NBT_REJECTED_CHANNELS, rejectedChannels.copy());
        return tag;
    }

    public static WirelessEnergyNetwork readFromNBT(NBTTagCompound tag) {
        UUID id = UUID.fromString(tag.getString("id"));
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(id, tag.getString("name"));
        network.channels.clear();
        network.rejectedChannels = tag.getTagList(NBT_REJECTED_CHANNELS, Constants.NBT.TAG_COMPOUND).copy();

        if (tag.hasKey(NBT_CHANNELS)) {
            NBTBase rawChannels = tag.getTag(NBT_CHANNELS);
            if (rawChannels instanceof NBTTagList channelList &&
                    (channelList.isEmpty() || channelList.getTagType() == Constants.NBT.TAG_COMPOUND)) {
                for (NBTBase entry : channelList) {
                    network.loadChannel((NBTTagCompound) entry);
                }
            } else {
                GTLog.logger.error("Invalid wireless energy channel list in network {}", id);
                NBTTagCompound rejected = new NBTTagCompound();
                rejected.setTag(NBT_CHANNELS, rawChannels.copy());
                network.rejectedChannels.appendTag(rejected);
            }
            network.nextChannelId = Math.max(network.nextChannelId, tag.getInteger("nextChannelId"));
        } else {
            // Version 1 stored its account directly on the team network.
            WirelessEnergyChannel legacy = new WirelessEnergyChannel(DEFAULT_CHANNEL_ID, "Main");
            if (tag.hasKey("stored")) {
                BigInteger balance = new BigInteger(tag.getByteArray("stored"));
                if (balance.signum() < 0) throw new IllegalArgumentException("Negative legacy wireless balance");
                legacy.insert(balance);
            }
            network.channels.put(DEFAULT_CHANNEL_ID, legacy);
        }

        if (network.channels.isEmpty()) {
            network.channels.put(DEFAULT_CHANNEL_ID, new WirelessEnergyChannel(DEFAULT_CHANNEL_ID, "Main"));
        }
        return network;
    }

    private void loadChannel(NBTTagCompound tag) {
        int channelId = tag.getInteger("id");
        try {
            if (!tag.hasKey("id", Constants.NBT.TAG_INT) || channelId < DEFAULT_CHANNEL_ID) {
                throw new IllegalArgumentException("Invalid channel id");
            }
            int nextAvailableId = channelId == Integer.MAX_VALUE ? channelId : channelId + 1;
            nextChannelId = Math.max(nextChannelId, nextAvailableId);
            WirelessEnergyChannel channel = WirelessEnergyChannel.readFromNBT(tag);
            if (channels.putIfAbsent(channelId, channel) != null) {
                throw new IllegalArgumentException("Duplicate channel id");
            }
        } catch (IllegalArgumentException e) {
            rejectedChannels.appendTag(tag.copy());
            GTLog.logger.error("Preserved unreadable wireless energy channel {} in network {}", channelId, networkId, e);
        }
    }

    private static String normalizeChannelName(String name, int id) {
        String normalized = name == null ? "" : name.trim();
        if (normalized.isEmpty()) return "Channel " + id;
        return normalized.length() > 32 ? normalized.substring(0, 32) : normalized;
    }

    public boolean isEmptyForCleanup() {
        if (!rejectedChannels.isEmpty()) return false;
        for (WirelessEnergyChannel channel : channels.values()) {
            if (channel.getStored().signum() != 0 || channel.hasPendingReservation()) return false;
        }
        return true;
    }

    public boolean checkAndClearDirty() {
        boolean wasDirty = dirty;
        dirty = false;
        for (WirelessEnergyChannel channel : channels.values()) {
            wasDirty |= channel.checkAndClearDirty();
        }
        return wasDirty;
    }

    public UUID getNetworkId() { return networkId; }
    public String getNetworkName() { return networkName; }
    public void setNetworkName(String networkName) { this.networkName = networkName; dirty = true; }
    public BigInteger getStored() {
        WirelessEnergyChannel channel = getDefaultChannel();
        return channel == null ? BigInteger.ZERO : channel.getStored();
    }

    public BigInteger getInputPerSecond() {
        WirelessEnergyChannel channel = getDefaultChannel();
        return channel == null ? BigInteger.ZERO : channel.getInputPerSecond();
    }

    public BigInteger getOutputPerSecond() {
        WirelessEnergyChannel channel = getDefaultChannel();
        return channel == null ? BigInteger.ZERO : channel.getOutputPerSecond();
    }

    public void setStored(BigInteger stored) {
        WirelessEnergyChannel channel = channels.computeIfAbsent(DEFAULT_CHANNEL_ID,
                id -> new WirelessEnergyChannel(id, "Main"));
        BigInteger current = channel.getStored();
        if (stored.compareTo(current) >= 0) channel.insert(stored.subtract(current));
        else channel.extractUpTo(current.subtract(stored));
    }
}
