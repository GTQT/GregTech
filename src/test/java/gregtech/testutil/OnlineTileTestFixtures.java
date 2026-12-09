package gregtech.testutil;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

public final class OnlineTileTestFixtures {

    private OnlineTileTestFixtures() {}

    public static Chunk installChunkWithState(WorldServer world, BlockPos pos, IBlockState state) {
        int x = pos.getX() >> 4;
        int z = pos.getZ() >> 4;
        Chunk chunk = new Chunk(world, x, z) {

            @Override
            public IBlockState getBlockState(BlockPos queried) {
                return pos.equals(queried) ? state : super.getBlockState(queried);
            }
        };
        chunk.markLoaded(true);
        world.getChunkProvider().loadedChunks.put(ChunkPos.asLong(x, z), chunk);
        return chunk;
    }

    public static void tickWith(WorldServer world, BlockPos tickerPos, Runnable action) {
        TileEntity ticker = new TickAction(action);
        ticker.setPos(tickerPos);
        world.addTileEntity(ticker);
        world.updateEntities();
    }

    private static final class TickAction extends TileEntity implements ITickable {

        private final Runnable action;

        private TickAction(Runnable action) {
            this.action = action;
        }

        @Override
        public void update() {
            action.run();
        }
    }
}
