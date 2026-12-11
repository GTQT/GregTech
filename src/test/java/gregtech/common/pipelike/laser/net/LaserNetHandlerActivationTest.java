package gregtech.common.pipelike.laser.net;

import gregtech.api.capability.ILaserContainer;
import gregtech.api.pipenet.Node;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.pipelike.laser.LaserPipeProperties;
import gregtech.common.pipelike.laser.tile.TileEntityLaserPipe;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class LaserNetHandlerActivationTest {

    private LaserTestWorld world;
    private TrackingLaserPipe pipe;

    @AfterEach
    void cleanupScheduler() {
        if (world != null) {
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Test
    void insertEnergyReturningZeroDoesNotActivatePipes() {
        ILaserContainer target = mock(ILaserContainer.class);
        when(target.insertEnergy(100L)).thenReturn(0L);
        LaserNetHandler handler = createHandler(target);

        assertEquals(0L, handler.insertEnergy(100L));
        assertInactive();
    }

    @Test
    void extractEnergyReturningZeroDoesNotActivatePipes() {
        ILaserContainer target = mock(ILaserContainer.class);
        when(target.extractEnergy(100L)).thenReturn(0L);
        LaserNetHandler handler = createHandler(target);

        assertEquals(0L, handler.extractEnergy(100L));
        assertInactive();
    }

    @Test
    void insertEnergyReturningPositiveActivatesPipesAfterZeroDeltaInSameTick() {
        ILaserContainer target = mock(ILaserContainer.class);
        when(target.insertEnergy(100L)).thenReturn(0L, 64L);
        LaserNetHandler handler = createHandler(target);

        assertEquals(0L, handler.insertEnergy(100L));
        assertInactive();
        assertEquals(64L, handler.insertEnergy(100L));
        assertActivated();
    }

    @Test
    void extractEnergyReturningPositiveActivatesPipesAfterZeroDeltaInSameTick() {
        ILaserContainer target = mock(ILaserContainer.class);
        when(target.extractEnergy(100L)).thenReturn(0L, 32L);
        LaserNetHandler handler = createHandler(target);

        assertEquals(0L, handler.extractEnergy(100L));
        assertInactive();
        assertEquals(32L, handler.extractEnergy(100L));
        assertActivated();
    }

    private void assertInactive() {
        assertFalse(pipe.isActive());
        assertEquals(0, pipe.notifyCount);
        assertEquals(0, world.dirtyCount);
        assertEquals(0, world.syncNotifyCount);
        assertNull(pipe.getUpdatePacket());
        assertNull(TaskScheduler.get(world));
    }

    private void assertActivated() {
        assertTrue(pipe.isActive());
        assertEquals(1, pipe.notifyCount);
        assertEquals(1, world.dirtyCount);
        assertEquals(1, world.syncNotifyCount);
        assertNotNull(pipe.getUpdatePacket());
        assertNotNull(TaskScheduler.get(world));
    }

    private LaserNetHandler createHandler(ILaserContainer target) {
        pipe = new TrackingLaserPipe();
        world = new LaserTestWorld(pipe);
        pipe.setWorld(world);
        pipe.setPos(BlockPos.ORIGIN);
        Map<BlockPos, Node<LaserPipeProperties>> nodes = Collections.singletonMap(
                BlockPos.ORIGIN, new Node<>(LaserPipeProperties.INSTANCE, 0, Node.DEFAULT_MARK, false));
        LaserRoutePath route = new LaserRoutePath(pipe, EnumFacing.NORTH, 1) {

            @Override
            public ILaserContainer getHandler() {
                return target;
            }
        };
        LaserPipeNet net = new LaserPipeNet(null) {

            @Override
            public Map<BlockPos, Node<LaserPipeProperties>> getAllNodes() {
                return nodes;
            }

            @Override
            public LaserRoutePath getNetData(BlockPos pipePos, EnumFacing facing) {
                return route;
            }
        };
        return new LaserNetHandler(net, pipe, EnumFacing.SOUTH);
    }

    private static final class TrackingLaserPipe extends TileEntityLaserPipe {

        private int notifyCount;

        @Override
        public void notifyBlockUpdate() {
            notifyCount++;
        }
    }

    private static final class LaserTestWorld extends World {

        private final TileEntity tile;
        private int dirtyCount;
        private int syncNotifyCount;

        private LaserTestWorld(TileEntity tile) {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), false);
            this.tile = tile;
        }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            return BlockPos.ORIGIN.equals(pos) ? tile : null;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return Blocks.STONE.getDefaultState();
        }

        @Override
        public void markChunkDirty(BlockPos pos, TileEntity unusedTileEntity) {
            dirtyCount++;
        }

        @Override
        public void notifyBlockUpdate(BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
            syncNotifyCount++;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return true;
        }
    }
}
