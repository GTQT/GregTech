package gregtech.common.mui;

import gregtech.api.metatileentity.multiblock.ui.UISyncer;
import gregtech.api.wireless.ChannelInfo;
import gregtech.api.wireless.WirelessComputationView;
import gregtech.api.wireless.WirelessNetworkView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

final class WirelessChannelSnapshot {

    static final int ROWS = 10;
    private static final Comparator<ChannelInfo> BY_NAME = Comparator.comparing(ChannelInfo::getNetworkName,
            String.CASE_INSENSITIVE_ORDER);

    private final List<ChannelInfo> sorted = new ArrayList<>();
    final int[] ids = new int[ROWS];
    final String[] names = new String[ROWS];
    int total;
    int selected = -1;
    String name = "Main";
    long transferLimit;
    String stored = "0";
    String input = "0";
    String output = "0";
    boolean charging;
    int range;
    int capacity;
    int allocated;
    int perSecond;
    int nodes;
    int dataNodes;

    WirelessChannelSnapshot() {
        Arrays.fill(names, "");
    }

    void capture(int channel, List<? extends ChannelInfo> channels, long limit) {
        selected = channel;
        transferLimit = limit;
        total = channels.size();
        WirelessNetworkView energy = WirelessNetworkView.EMPTY;
        WirelessComputationView computation = WirelessComputationView.EMPTY;
        name = "Main";
        sorted.clear();
        for (ChannelInfo entry : channels) {
            sorted.add(entry);
            if (entry.getChannelId() != selected) continue;
            name = entry.getNetworkName();
            if (entry instanceof WirelessNetworkView view) energy = view;
            if (entry instanceof WirelessComputationView view) computation = view;
        }
        sorted.sort(BY_NAME);
        for (int i = 0; i < Math.min(ROWS, total); i++) {
            ids[i] = sorted.get(i).getChannelId();
            names[i] = sorted.get(i).getNetworkName();
        }
        stored = energy.getStored().toString();
        input = energy.getInputPerSecond().toString();
        output = energy.getOutputPerSecond().toString();
        charging = energy.isWirelessChargingEnabled();
        range = Math.max(0, Math.min(2, energy.getWirelessChargingSlots()));
        capacity = computation.getMaxCWUt();
        allocated = computation.getAllocatedCWUt();
        perSecond = computation.getAllocatedPerSecond();
        nodes = computation.getNodeCount();
        dataNodes = computation.getDataNodeCount();
    }

    void sync(UISyncer wire, boolean computation) {
        selected = wire.syncInt(selected);
        name = wire.syncString(name);
        total = wire.syncInt(total);
        for (int i = 0; i < Math.min(ROWS, total); i++) {
            ids[i] = wire.syncInt(ids[i]);
            names[i] = wire.syncString(names[i]);
        }
        if (computation) {
            capacity = wire.syncInt(capacity);
            allocated = wire.syncInt(allocated);
            perSecond = wire.syncInt(perSecond);
            nodes = wire.syncInt(nodes);
            dataNodes = wire.syncInt(dataNodes);
        } else {
            transferLimit = wire.syncLong(transferLimit);
            stored = wire.syncString(stored);
            input = wire.syncString(input);
            output = wire.syncString(output);
            charging = wire.syncBoolean(charging);
            range = wire.syncInt(range);
        }
    }
}
