package gregtech.core.network.packets;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class ServerPacketTarget {

    private ServerPacketTarget() {}

    static double monitorReach(float scale) {
        return ServerPacketTargetHelper.monitorReach(scale);
    }

    static boolean inReach(int playerDimension, int dimension, double distanceSq) {
        return ServerPacketTargetHelper.inReach(playerDimension, dimension, distanceSq,
                ServerPacketTargetHelper.DEFAULT_REACH);
    }

    static boolean inReach(int playerDimension, int dimension, double distanceSq, double maxReach) {
        return ServerPacketTargetHelper.inReach(playerDimension, dimension, distanceSq, maxReach);
    }

    static boolean canModifyBlock(boolean spectator, boolean modifiable) {
        return ServerPacketTargetHelper.canModifyBlock(spectator, modifiable);
    }

    static @Nullable TileEntity loadedTile(EntityPlayerMP player, int dimension, BlockPos pos) {
        WorldServer world = player.getServerWorld();
        return ServerPacketTargetHelper.resolveLoadedTile(player.dimension, dimension, player.getName(), pos,
                () -> world.isBlockLoaded(pos, false), () -> world.getTileEntity(pos));
    }

    static @Nullable TileEntity resolveInteraction(int playerDimension, int targetDimension, double distanceSq,
                                                   String playerName, BlockPos pos,
                                                   BooleanSupplier blockLoaded, Supplier<TileEntity> tileSupplier) {
        return ServerPacketTargetHelper.resolveInteraction(playerDimension, targetDimension, distanceSq,
                playerName, pos, blockLoaded, tileSupplier);
    }

    static @Nullable TileEntity interaction(EntityPlayerMP player, int dimension, BlockPos pos) {
        WorldServer world = player.getServerWorld();
        return resolveInteraction(player.dimension, dimension, player.getDistanceSqToCenter(pos),
                player.getName(), pos, () -> world.isBlockLoaded(pos, false), () -> world.getTileEntity(pos));
    }
}
