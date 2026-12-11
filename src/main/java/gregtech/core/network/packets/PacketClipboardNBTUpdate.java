package gregtech.core.network.packets;

import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.api.util.GTLog;
import gregtech.common.metatileentities.MetaTileEntityClipboard;
import gregtech.core.network.NetworkUtils;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;

public class PacketClipboardNBTUpdate implements IPacket, IServerExecutor {

    private int dimension;
    private BlockPos pos;
    private int id;
    private PacketBuffer updateData;

    @SuppressWarnings("unused")
    public PacketClipboardNBTUpdate() {}

    public PacketClipboardNBTUpdate(int dimension, BlockPos pos, int id, PacketBuffer updateData) {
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
        if (id != 1) {
            GTLog.logger.error("Unknown clipboard action {} from {}", id, handler.player.getName());
            return;
        }
        TileEntity te = ServerPacketTarget.interaction(handler.player, dimension, pos);
        if (te instanceof IGregTechTileEntity holder &&
                holder.getMetaTileEntity() instanceof MetaTileEntityClipboard clipboard) {
            if (!ServerPacketTarget.canModifyBlock(handler.player.isSpectator(),
                    handler.player.getServerWorld().isBlockModifiable(handler.player, pos))) {
                GTLog.logger.error("Rejected protected clipboard NBT update from {} at {} in dimension {}",
                        handler.player.getName(), pos, dimension);
                return;
            }
            NBTTagCompound data;
            try {
                // The 1.12 NBT reader throws plain RuntimeException on its depth and byte limits.
                data = updateData.readCompoundTag();
            } catch (IOException | RuntimeException ex) {
                GTLog.logger.error("Invalid clipboard NBT from {} at {} in dimension {}",
                        handler.player.getName(), pos, dimension, ex);
                return;
            }
            if (updateData.isReadable()) {
                GTLog.logger.error("Unexpected trailing clipboard data from {} at {}", handler.player.getName(), pos);
                return;
            }
            clipboard.setClipboardNBT(data);
        }
    }
}
