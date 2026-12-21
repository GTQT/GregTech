package gregtech.common.command.wireless;

import gregtech.common.wireless.WirelessComputationChannel;
import gregtech.common.wireless.WirelessComputationNetwork;
import gregtech.common.wireless.WirelessComputationSavedData;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CommandWirelessComputeCleanup extends CommandBase {

    @NotNull
    @Override
    public String getName() {
        return "cleanup";
    }

    @NotNull
    @Override
    public String getUsage(@NotNull ICommandSender sender) {
        return "/gt wireless compute cleanup";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(@NotNull MinecraftServer server, @NotNull ICommandSender sender,
                        @NotNull String[] args) throws CommandException {
        WirelessComputationSavedData savedData = WirelessComputationSavedData.getInstance();
        if (savedData == null) {
            throw new CommandException("Wireless computation service is not available.");
        }
        if (savedData.isCorruptProtected()) {
            throw new CommandException("Wireless computation data is corrupt-protected; refusing to modify networks.");
        }

        List<UUID> candidates = new ArrayList<>();
        for (Map.Entry<UUID, WirelessComputationNetwork> entry : savedData.getAllNetworks().entrySet()) {
            if (isEmptyForCleanup(entry.getValue())) {
                candidates.add(entry.getKey());
            }
        }

        int removed = 0;
        for (UUID id : candidates) {
            WirelessComputationNetwork network = savedData.getNetwork(id);
            if (network != null && isEmptyForCleanup(network) && savedData.removeNetwork(id) != null) {
                removed++;
            }
        }
        if (removed > 0) savedData.markDirty();

        sender.sendMessage(new TextComponentString(
                TextFormatting.GREEN + "Removed " + removed + " empty wireless computation network(s)."));
    }

    private static boolean isEmptyForCleanup(WirelessComputationNetwork network) {
        if (network.getChannels().size() != 1) return false;
        WirelessComputationChannel channel = network.getChannel(WirelessComputationNetwork.DEFAULT_CHANNEL_ID);
        return channel != null && channel.getNodeCount() == 0;
    }
}
