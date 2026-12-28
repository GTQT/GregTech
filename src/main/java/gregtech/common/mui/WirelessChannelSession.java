package gregtech.common.mui;

import gregtech.api.wireless.ChannelInfo;
import gregtech.api.wireless.TransferContext;
import gregtech.common.wireless.WirelessChannelUi;
import gregtech.common.wireless.WirelessComputationChannelUi;
import gregtech.common.wireless.WirelessComputationServiceImpl;
import gregtech.common.wireless.WirelessEnergyServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;

import java.math.BigInteger;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

final class WirelessChannelSession {

    private static final BigInteger TRANSFER = BigInteger.valueOf(1_000_000L);

    private final UUID actor;
    private final UUID network;
    private final boolean computation;
    private final IntSupplier channel;
    private final IntConsumer setChannel;

    WirelessChannelSession(UUID actor, boolean computation, IntSupplier channel, IntConsumer setChannel) {
        this.actor = actor;
        this.network = WirelessTeamResolver.resolveNetworkId(actor);
        this.computation = computation;
        this.channel = channel;
        this.setChannel = setChannel;
    }

    private boolean currentNetwork() {
        return network != null && network.equals(WirelessTeamResolver.resolveNetworkId(actor));
    }

    List<? extends ChannelInfo> channels() {
        if (!currentNetwork()) return Collections.emptyList();
        return computation ? WirelessComputationChannelUi.getChannels(actor) : WirelessChannelUi.getChannels(actor);
    }

    int selected() {
        return channel.getAsInt();
    }

    boolean select(int id) {
        for (ChannelInfo entry : channels()) {
            if (entry.getChannelId() == id) {
                setChannel.accept(id);
                return selected() == id;
            }
        }
        return false;
    }

    static boolean validName(String name) {
        return name != null && name.length() <= 32 &&
                name.chars().anyMatch(c -> c > ' ' && !Character.isWhitespace(c) && !Character.isSpaceChar(c));
    }

    boolean create(String name) {
        if (!validName(name) || !currentNetwork()) return false;
        int created;
        if (computation) {
            var service = WirelessComputationServiceImpl.getService();
            if (service == null) return false;
            created = service.createChannel(actor, name.trim());
        } else {
            var service = WirelessEnergyServiceImpl.getService();
            if (service == null) return false;
            created = service.createChannel(actor, name.trim());
        }
        if (created < 0) return false;
        setChannel.accept(created);
        return selected() == created;
    }

    boolean rename(int expected, String name) {
        if (expected != selected() || !validName(name) || !currentNetwork()) return false;
        if (computation) {
            var service = WirelessComputationServiceImpl.getService();
            return service != null && service.renameChannel(actor, expected, name.trim());
        }
        var service = WirelessEnergyServiceImpl.getService();
        return service != null && service.renameChannel(actor, expected, name.trim());
    }

    boolean delete(int expected) {
        if (expected != selected() || !currentNetwork()) return false;
        if (computation) {
            var service = WirelessComputationServiceImpl.getService();
            if (service == null || !service.deleteChannel(actor, expected)) return false;
            setChannel.accept(WirelessComputationChannelUi.channelIdAt(actor, 0));
        } else {
            var service = WirelessEnergyServiceImpl.getService();
            if (service == null || !service.deleteChannel(actor, expected)) return false;
            setChannel.accept(WirelessChannelUi.channelIdAt(actor, 0));
        }
        return true;
    }

    boolean transfer(int expected) {
        if (computation || expected != selected() || !currentNetwork()) return false;
        var service = WirelessEnergyServiceImpl.getService();
        if (service == null) return false;
        int target = WirelessChannelUi.nextChannelId(actor, expected);
        return target != expected && service.transfer(actor, expected, target, TRANSFER, TransferContext.ADMIN)
                .isSuccess();
    }

    boolean charge(int expected, boolean enabled, int range) {
        if (computation || range < 0 || range > 2 || expected != selected() || !currentNetwork()) return false;
        var service = WirelessEnergyServiceImpl.getService();
        return service != null && service.setWirelessCharging(actor, expected, enabled, range);
    }
}
