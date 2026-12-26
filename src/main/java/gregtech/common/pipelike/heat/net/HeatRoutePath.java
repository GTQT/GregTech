package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.heat.IHeatRegulatorCover;
import gregtech.api.pipenet.IRoutePath;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

public class HeatRoutePath implements IRoutePath<TileEntityHeatConductor> {

    private final TileEntityHeatConductor targetPipe;
    private final EnumFacing destFacing;
    private final int distance;
    private final TileEntityHeatConductor[] segments;
    private final EnumFacing[] connections;
    private final TileEntityHeatConductor[] path;
    private final float efficiency; // 传输效率（沿途按段连乘的热损失）
    private final int minHeatTransfer; // 路径上最差的管子传导率，串联管路的瓶颈

    public HeatRoutePath(EnumFacing destFacing, TileEntityHeatConductor[] path, int distance, float efficiency,
                         int minHeatTransfer) {
        this.targetPipe = path[path.length - 1];
        this.destFacing = destFacing;
        this.path = path;
        this.segments = uniqueSegments(path);
        this.connections = new EnumFacing[segments.length - 1];
        for (int i = 0; i < connections.length; i++) {
            if (segments[i] == null || segments[i + 1] == null) continue;
            connections[i] = connection(segments[i], segments[i + 1]);
        }
        this.distance = distance;
        this.efficiency = efficiency;
        this.minHeatTransfer = minHeatTransfer;
    }

    @Override
    public @NotNull TileEntityHeatConductor getTargetPipe() {
        return targetPipe;
    }

    @Override
    public @NotNull EnumFacing getTargetFacing() {
        return destFacing;
    }

    @Override
    public int getDistance() {
        return distance;
    }

    public float getEfficiency() {
        return efficiency;
    }

    /** 路径上最差的那根管子的传导率（HU/tick）。串联时吞吐由瓶颈决定。 */
    public int getMinHeatTransfer() {
        return minHeatTransfer;
    }

    public TileEntityHeatConductor[] getPath() {
        return path;
    }

    private static TileEntityHeatConductor[] uniqueSegments(TileEntityHeatConductor[] path) {
        TileEntityHeatConductor[] unique = path;
        int size = 0;
        for (TileEntityHeatConductor pipe : path) {
            int index = 0;
            while (index < size && unique[index] != pipe) index++;
            if (index == size) {
                if (unique != path) unique[size] = pipe;
                size++;
            } else if (unique == path) unique = path.clone();
        }
        return unique == path ? path : Arrays.copyOf(unique, size);
    }

    TileEntityHeatConductor[] segments() {
        return segments;
    }

    @Nullable
    static EnumFacing connection(TileEntityHeatConductor first, TileEntityHeatConductor second) {
        BlockPos from = first.getPos();
        BlockPos to = second.getPos();
        if (from == null || to == null) return null;
        for (EnumFacing side : EnumFacing.VALUES) {
            if (from.getX() + side.getXOffset() == to.getX() && from.getY() + side.getYOffset() == to.getY() &&
                    from.getZ() + side.getZOffset() == to.getZ()) return side;
        }
        return null;
    }

    @Nullable
    EnumFacing outgoing(int index) {
        return index == connections.length ? destFacing : connections[index];
    }

    IHeatRegulatorCover regulator(int index, boolean output) {
        EnumFacing side = output ? outgoing(index) : connections[index - 1];
        if (side == null) return null;
        if (!output) side = side.getOpposite();
        return segments[index].getCoverableImplementation().getCoverAtSide(side) instanceof IHeatRegulatorCover cover ?
                cover : null;
    }

    public IHeatable getHandler() {
        return getTargetCapability(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER);
    }
}
