package gregtech.api.pipenet.longdist;

import gregtech.api.util.world.ChunkUnloadChecks;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Blocks or {@link ILDEndpoint}'s that can be part of a ld network should implement this interface.
 */
public interface ILDNetworkPart {

    /**
     * @return the long distance pipe type of this part (f.e. item or fluid)
     */
    @NotNull
    LongDistancePipeType getPipeType();

    @Nullable
    static ILDNetworkPart tryGet(World world, BlockPos pos) {
        return ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos) ?
                tryGet(world, pos, world.getBlockState(pos)) : null;
    }

    @Nullable
    static ILDNetworkPart tryGet(World world, BlockPos pos, IBlockState blockState) {
        if (blockState == null) {
            return null;
        }
        return blockState.getBlock() instanceof ILDNetworkPart part ? part : ILDEndpoint.tryGet(world, pos);
    }
}
