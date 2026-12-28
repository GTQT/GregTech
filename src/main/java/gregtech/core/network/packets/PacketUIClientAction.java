package gregtech.core.network.packets;

import gregtech.api.gui.ModularUI;
import gregtech.api.gui.Widget;
import gregtech.api.gui.impl.ModularUIContainer;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.api.util.GTLog;
import gregtech.core.network.NetworkUtils;

import net.minecraft.inventory.Container;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;

@Deprecated
public class PacketUIClientAction implements IPacket, IServerExecutor {

    private int windowId;
    private int widgetId;
    private PacketBuffer updateData;

    @SuppressWarnings("unused")
    public PacketUIClientAction() {}

    public PacketUIClientAction(int windowId, int widgetId, PacketBuffer updateData) {
        this.windowId = windowId;
        this.widgetId = widgetId;
        this.updateData = updateData;
    }

    @Override
    public void encode(PacketBuffer buf) {
        NetworkUtils.writePacketBuffer(buf, updateData);
        buf.writeVarInt(windowId);
        buf.writeVarInt(widgetId);
    }

    @Override
    public void decode(PacketBuffer buf) {
        this.updateData = NetworkUtils.readPacketBuffer(buf);
        this.windowId = buf.readVarInt();
        this.widgetId = buf.readVarInt();
    }

    @Override
    public void executeServer(NetHandlerPlayServer handler) {
        Container openContainer = handler.player.openContainer;
        if (openContainer instanceof ModularUIContainer && openContainer.windowId == windowId) {
            ModularUI modularUI = ((ModularUIContainer) openContainer).getModularUI();
            Widget widget = modularUI.guiWidgets.get(widgetId);
            if (widget == null || !updateData.isReadable()) {
                GTLog.logger.error("Rejected action from {} for widget {} in window {}",
                        handler.player.getName(), widgetId, windowId);
                return;
            }
            widget.handleClientAction(updateData.readVarInt(), updateData);
        }
    }
}
