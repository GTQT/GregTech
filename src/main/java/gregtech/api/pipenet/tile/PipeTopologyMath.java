package gregtech.api.pipenet.tile;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;

import org.jetbrains.annotations.Nullable;

public final class PipeTopologyMath {

    public static final int UNPAINTED_COLOR = -1;
    public static final int DEFAULT_PAINTING_COLOR = 0xFFFFFF;
    public static final int ALL_CONNECTIONS_MASK = 0x3F;
    public static final double MAX_COVER_PLATE_THICKNESS = 1.0 / 8.0;

    private PipeTopologyMath() {}

    public static int countConnections(int connections) {
        int count = 0;
        int remaining = connections;
        while (remaining > 0) {
            count++;
            remaining = remaining & (remaining - 1);
        }
        return count;
    }

    public static boolean isSideConnected(int connections, EnumFacing side) {
        return (connections & (1 << side.getIndex())) > 0;
    }

    public static int withSideBit(int mask, EnumFacing side, boolean enabled) {
        int bit = 1 << side.getIndex();
        return enabled ? (mask | bit) : (mask & ~bit);
    }

    public static boolean isFaceBlocked(int blockedConnections, @Nullable EnumFacing side) {
        if (side == null) {
            return true;
        }
        return (blockedConnections & (1 << side.getIndex())) > 0;
    }

    public static int effectiveBlockedConnections(int blockedConnections, boolean canHaveBlockedFaces) {
        return canHaveBlockedFaces ? blockedConnections : 0;
    }

    public static boolean isPainted(int paintingColor) {
        return paintingColor != UNPAINTED_COLOR;
    }

    public static int resolvePaintingColor(int paintingColor, int defaultColor) {
        return isPainted(paintingColor) ? paintingColor : defaultColor;
    }

    public static int computeCableMark(int paintingColor) {
        return isPainted(paintingColor) ? paintingColor : 0;
    }

    public static boolean canConnectPipeTypes(boolean connecting, Class<?> selfPipeTypeClass,
                                              @Nullable Class<?> neighborPipeTypeClass) {
        return !connecting || neighborPipeTypeClass == null || neighborPipeTypeClass == selfPipeTypeClass;
    }

    public static boolean shouldSyncNeighborConnection(boolean selfConnected, boolean neighborConnected,
                                                       boolean neighborHasCover) {
        if (selfConnected == neighborConnected) {
            return false;
        }
        return !neighborConnected || !neighborHasCover;
    }

    public static boolean isThinnerConnectedNeighbor(boolean neighborConnected, float neighborThickness,
                                                     float selfThickness) {
        return neighborConnected && neighborThickness < selfThickness;
    }

    public static int computeVisualConnections(int connections, int thinnerNeighborMask, int coverMask) {
        int result = connections;
        for (EnumFacing facing : EnumFacing.VALUES) {
            if (isSideConnected(connections, facing)) {
                if (isSideConnected(thinnerNeighborMask, facing)) {
                    result |= 1 << (facing.getIndex() + 6);
                }
                if (isSideConnected(coverMask, facing)) {
                    result |= 1 << (facing.getIndex() + 12);
                }
            }
        }
        return result;
    }

    @Nullable
    public static <T> T resolvePipeCapability(@Nullable EnumFacing facing, boolean connected, boolean hasCover,
                                              @Nullable T pipeCapability, @Nullable T coverCapability) {
        if (!hasCover) {
            return (facing == null || connected) ? pipeCapability : null;
        }
        if (coverCapability == pipeCapability) {
            return connected ? pipeCapability : null;
        }
        return coverCapability;
    }

    public static int readConnectionsFromNBT(NBTTagCompound compound, int fallbackConnections) {
        if (compound.hasKey("Connections")) {
            return compound.getInteger("Connections");
        }
        if (compound.hasKey("BlockedConnectionsMap")) {
            int connections = 0;
            NBTTagCompound blockedConnectionsTag = compound.getCompoundTag("BlockedConnectionsMap");
            for (String attachmentTypeKey : blockedConnectionsTag.getKeySet()) {
                connections |= blockedConnectionsTag.getInteger(attachmentTypeKey);
            }
            return connections;
        }
        return fallbackConnections;
    }

    public static boolean hasValidFrameMaterialIds(int registryId, int materialId) {
        return registryId >= 0 && materialId >= 0;
    }

    public static double computeCoverPlateThickness(float pipeThickness) {
        if (pipeThickness >= 1.0F) {
            return 0.0;
        }
        return Math.min(MAX_COVER_PLATE_THICKNESS, (1.0 - pipeThickness) / 2.0);
    }

    public static int resolveInputRedstoneSignal(int rawSignal, boolean hasCover, boolean ignoreCover) {
        if (!ignoreCover && hasCover) {
            return 0;
        }
        return rawSignal;
    }
}
