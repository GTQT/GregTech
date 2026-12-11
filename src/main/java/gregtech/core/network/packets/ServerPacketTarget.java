package gregtech.core.network.packets;

import gregtech.api.util.GTLog;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class ServerPacketTarget {

    private static final double DEFAULT_REACH = 8.0D;

    private ServerPacketTarget() {}

    static boolean inReach(int playerDimension, int dimension, double distanceSq) {
        return inReach(playerDimension, dimension, distanceSq, DEFAULT_REACH);
    }

    static boolean inReach(int playerDimension, int dimension, double distanceSq, double maxReach) {
        return playerDimension == dimension && distanceSq <= maxReach * maxReach;
    }

    static boolean canModifyBlock(boolean spectator, boolean modifiable) {
        return !spectator && modifiable;
    }

    static @Nullable TileEntity loadedTile(EntityPlayerMP player, int dimension, BlockPos pos) {
        WorldServer world = player.getServerWorld();
        if (player.dimension != dimension || !world.isBlockLoaded(pos, false)) {
            GTLog.logger.error("Rejected unloaded or cross-dimension target from {} in dimension {} targeting {} in {}",
                    player.getName(), player.dimension, pos, dimension);
            return null;
        }
        return world.getTileEntity(pos);
    }

    static @Nullable TileEntity resolveInteraction(int playerDimension, int targetDimension, double distanceSq,
                                                   String playerName, BlockPos pos,
                                                   BooleanSupplier blockLoaded, Supplier<TileEntity> tileSupplier) {
        if (!inReach(playerDimension, targetDimension, distanceSq) || !blockLoaded.getAsBoolean()) {
            GTLog.logger.error("Rejected interaction from {} in dimension {} targeting {} in dimension {}",
                    playerName, playerDimension, pos, targetDimension);
            return null;
        }
        return tileSupplier.get();
    }

    static @Nullable TileEntity interaction(EntityPlayerMP player, int dimension, BlockPos pos) {
        WorldServer world = player.getServerWorld();
        return resolveInteraction(player.dimension, dimension, player.getDistanceSqToCenter(pos),
                player.getName(), pos, () -> world.isBlockLoaded(pos, false), () -> world.getTileEntity(pos));
    }
}
