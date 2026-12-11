package gregtech.core.network;

import net.minecraft.block.state.IBlockState;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;

public class NetworkUtils {

    public static void writePacketBuffer(PacketBuffer writeTo, PacketBuffer writeFrom) {
        writeTo.writeVarInt(writeFrom.readableBytes());
        writeTo.writeBytes(writeFrom, writeFrom.readerIndex(), writeFrom.readableBytes());
    }

    public static PacketBuffer readPacketBuffer(PacketBuffer buf) {
        int length = buf.readVarInt();
        if (length < 0 || length > buf.readableBytes()) {
            throw new DecoderException("Invalid nested packet length " + length + ", available " + buf.readableBytes());
        }
        // Decoding and execution can run on different threads. Do not retain a pooled Netty allocation
        // in a packet or require every widget to participate in the upstream channel's release protocol.
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new InboundPacketBuffer(Unpooled.wrappedBuffer(bytes));
    }

    public static TileEntity getTileEntityServer(int dimension, BlockPos pos) {
        return FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(dimension).getTileEntity(pos);
    }

    public static IBlockState getIBlockStateServer(int dimension, BlockPos pos) {
        return FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(dimension).getBlockState(pos);
    }

    public static NetworkRegistry.TargetPoint blockPoint(World world, BlockPos blockPos) {
        return new NetworkRegistry.TargetPoint(world.provider.getDimension(), blockPos.getX() + 0.5,
                blockPos.getY() + 0.5, blockPos.getZ() + 0.5, 128.0);
    }
}
