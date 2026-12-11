package gregtech.core.network.packets;

import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.api.util.GTLog;
import gregtech.common.metatileentities.MetaTileEntityClipboard;
import gregtech.core.network.NetworkUtils;

import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

public class PacketClipboardUIWidgetUpdate implements IPacket, IServerExecutor {

    private int dimension;
    private BlockPos pos;
    private int id;
    private PacketBuffer updateData;

    @SuppressWarnings("unused")
    public PacketClipboardUIWidgetUpdate() {}

    public PacketClipboardUIWidgetUpdate(int dimension, BlockPos pos, int id, PacketBuffer updateData) {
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
        TileEntity te = ServerPacketTarget.interaction(handler.player, dimension, pos);
        if (te instanceof IGregTechTileEntity holder &&
                holder.getMetaTileEntity() instanceof MetaTileEntityClipboard clipboard) {
            if (!ServerPacketTarget.canModifyBlock(handler.player.isSpectator(),
                    handler.player.getServerWorld().isBlockModifiable(handler.player, pos))) {
                GTLog.logger.error("Rejected protected clipboard UI action {} from {} at {} in dimension {}",
                        id, handler.player.getName(), pos, dimension);
                return;
            }
            clipboard.readUIAction(handler.player, id, updateData);
        }
    }
}
