package gregtech.core.network.packets;

import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.api.util.GTLog;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;
import gregtech.core.network.NetworkUtils;

import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

public class PacketPluginSynced implements IPacket, IServerExecutor {

    private static final double SQRT_TWO = Math.sqrt(2.0D);

    private int dimension;
    private BlockPos pos;
    private int id;
    private PacketBuffer updateData;

    @SuppressWarnings("unused")
    public PacketPluginSynced() {}

    public PacketPluginSynced(int dimension, BlockPos pos, int id, PacketBuffer updateData) {
        this.dimension = dimension;
        this.pos = pos;
        this.id = id;
        this.updateData = updateData;
    }

    @Override
    public void encode(PacketBuffer buf) {
        NetworkUtils.writePacketBuffer(buf, updateData);
        buf.writeVarInt(dimension);
        buf.writeBlockPos(pos);
        buf.writeVarInt(id);
    }

    @Override
    public void decode(PacketBuffer buf) {
        this.updateData = NetworkUtils.readPacketBuffer(buf);
        this.dimension = buf.readVarInt();
        this.pos = buf.readBlockPos();
        this.id = buf.readVarInt();
    }

    @Override
    public void executeServer(NetHandlerPlayServer handler) {
        TileEntity te = ServerPacketTarget.loadedTile(handler.player, dimension, pos);
        if (te instanceof IGregTechTileEntity holder &&
                holder.getMetaTileEntity() instanceof MetaTileEntityMonitorScreen screen) {
            double clampedScale = Math.min(Math.max(screen.scale, 1.0F), 8.0F);
            double maxReach = 8.0D + (clampedScale - 1.0D) * SQRT_TWO;
            if (!ServerPacketTarget.inReach(handler.player.dimension, dimension,
                    handler.player.getDistanceSqToCenter(pos), maxReach)) {
                GTLog.logger.error("Rejected monitor plugin action from {} targeting {} at scale {}",
                        handler.player.getName(), pos, screen.scale);
                return;
            }
            MonitorPluginBaseBehavior plugin = screen.plugin;
            if (plugin != null) {
                plugin.readPluginAction(handler.player, id, updateData);
            }
        }
    }
}
