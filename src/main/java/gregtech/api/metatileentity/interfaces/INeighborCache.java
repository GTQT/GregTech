package gregtech.api.metatileentity.interfaces;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * An interface defining access to cached neighboring tile entities to a block or tile entity
 */
public interface INeighborCache extends IHasWorldObjectAndCoords {

    /**
     * @param facing the side at which the neighbor is located
     * @return the neighboring tile entity at the side
     */
    default @Nullable TileEntity getNeighbor(@NotNull EnumFacing facing) {
        World world = world();
        if (world == null) return null;
        BlockPos neighborPos = pos().offset(facing);
        return world.isBlockLoaded(neighborPos, false) ? world.getTileEntity(neighborPos) : null;
    }

    /**
     * Called when an adjacent neighboring block has changed at a side in some way
     *
     * @param facing the side at which the neighbor has changed
     */
    void onNeighborChanged(@NotNull EnumFacing facing);
}
