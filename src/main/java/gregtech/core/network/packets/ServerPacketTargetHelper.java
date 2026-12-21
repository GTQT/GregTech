package gregtech.core.network.packets;

import gregtech.api.util.GTLog;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Pure Java 8 reach, modification permission, and tile-target resolution helper for {@link ServerPacketTarget}.
 */
public final class ServerPacketTargetHelper {

    public static final double DEFAULT_REACH = 8.0D;
    public static final double SQRT_TWO = 1.4142135623730951D;

    private ServerPacketTargetHelper() {}

    public static double monitorReach(float scale) {
        if (Float.isNaN(scale)) {
            return DEFAULT_REACH;
        }
        double clampedScale = Math.min(Math.max(scale, 1.0F), 8.0F);
        return DEFAULT_REACH + (clampedScale - 1.0D) * SQRT_TWO;
    }

    public static boolean inReach(int playerDimension, int dimension, double distanceSq, double maxReach) {
        return playerDimension == dimension && maxReach >= 0.0D && distanceSq >= 0.0D
                && distanceSq <= maxReach * maxReach;
    }

    public static boolean canModifyBlock(boolean spectator, boolean modifiable) {
        return !spectator && modifiable;
    }

    public static @Nullable TileEntity resolveLoadedTile(int playerDimension, int targetDimension,
                                                         String playerName, BlockPos pos,
                                                         BooleanSupplier blockLoaded,
                                                         Supplier<TileEntity> tileSupplier) {
        if (playerDimension != targetDimension || !blockLoaded.getAsBoolean()) {
            GTLog.logger.error("Rejected unloaded or cross-dimension target from {} in dimension {} targeting {} in {}",
                    playerName, playerDimension, pos, targetDimension);
            return null;
        }
        return tileSupplier.get();
    }

    public static @Nullable TileEntity resolveInteraction(int playerDimension, int targetDimension, double distanceSq,
                                                          String playerName, BlockPos pos,
                                                          BooleanSupplier blockLoaded,
                                                          Supplier<TileEntity> tileSupplier) {
        if (!inReach(playerDimension, targetDimension, distanceSq, DEFAULT_REACH) || !blockLoaded.getAsBoolean()) {
            GTLog.logger.error("Rejected interaction from {} in dimension {} targeting {} in dimension {}",
                    playerName, playerDimension, pos, targetDimension);
            return null;
        }
        return tileSupplier.get();
    }
}
