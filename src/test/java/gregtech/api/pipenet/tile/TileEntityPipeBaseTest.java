package gregtech.api.pipenet.tile;

import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.pipenet.block.IPipeType;
import gregtech.api.util.world.DummySaveHandler;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TileEntityPipeBaseTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
        TileEntity.register("gregtech:test_pipe_base", TestPipeTile.class);
    }

    @Test
    void defaultsBitmasksDirtyRenderBoundsAndRefreshBehaveCorrectly() {
        TrackingWorld world = new TrackingWorld(true);
        TestPipeTile tile = new TestPipeTile();
        tile.markDirty();
        assertEquals(0, world.chunkDirtyCount);
        tile.setWorld(world);
        tile.setPos(new BlockPos(5, 10, 15));
        tile.markAsDirty();
        assertEquals(1, world.chunkDirtyCount);
        tile.scheduleChunkForRenderUpdate();
        assertArrayEquals(new int[] { 4, 9, 14, 6, 11, 16 }, world.lastRenderBounds);

        assertFalse(TileEntityPipeBase.isConnected(0, EnumFacing.EAST) || tile.isConnected(EnumFacing.EAST));
        assertTrue(TileEntityPipeBase.isConnected(1 << EnumFacing.EAST.getIndex(), EnumFacing.EAST));
        assertFalse(tile.isPainted() || tile.isFaceBlocked(EnumFacing.EAST));
        assertEquals(0xFFFFFF, tile.getPaintingColor());
        assertTrue(tile.canPlaceCoverOnSide(EnumFacing.UP) && tile.isFaceBlocked(null));
        assertTrue(tile.shouldRefresh(world, BlockPos.ORIGIN, Blocks.STONE.getDefaultState(), Blocks.AIR.getDefaultState()));
        assertFalse(tile.shouldRefresh(world, BlockPos.ORIGIN, Blocks.STONE.getDefaultState(), Blocks.STONE.getDefaultState()));
        tile.invalidate();
        assertFalse(tile.isValidTile());

        TickingTestPipeTile ticking = new TickingTestPipeTile();
        assertTrue(ticking.supportsTicking());
        assertSame(ticking, ticking.setSupportsTicking());
    }

    @Test
    void transferDistinguishesAnUnpaintedPipeFromExplicitDefaultPaint() {
        TestPipeTile source = new TestPipeTile();
        TestPipeTile copy = new TestPipeTile();
        copy.transferDataFrom(source);
        assertFalse(copy.isPainted());
        assertFalse(copy.writeToNBT(new NBTTagCompound()).hasKey("InsulationColor"));

        source.setWorld(new TrackingWorld(true));
        source.setPaintingColor(source.getDefaultPaintingColor());
        copy.transferDataFrom(source);
        assertTrue(copy.isPainted());
        NBTTagCompound saved = copy.writeToNBT(new NBTTagCompound());
        assertEquals(source.getDefaultPaintingColor(), saved.getInteger("InsulationColor"));
    }

    @Test
    void nbtReadWriteHandlesLegacyConnectionsPositionAndBlockedFaces() {
        TestPipeTile tile = new TestPipeTile();
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setInteger("x", 7); legacy.setInteger("y", 8); legacy.setInteger("z", 9);
        legacy.setInteger("PipeType", TestPipeType.THIN.ordinal());
        NBTTagCompound oldMap = new NBTTagCompound();
        oldMap.setInteger("a", 1 << EnumFacing.NORTH.getIndex());
        oldMap.setInteger("b", 1 << EnumFacing.EAST.getIndex());
        legacy.setTag("BlockedConnectionsMap", oldMap);
        legacy.setInteger("BlockedConnections", 1 << EnumFacing.EAST.getIndex());
        legacy.setInteger("InsulationColor", 0x336699);

        tile.readFromNBT(legacy);
        assertEquals(new BlockPos(7, 8, 9), tile.getPos());
        assertEquals(TestPipeType.THIN, tile.getPipeType());
        assertEquals(2, tile.getNumConnections());
        assertTrue(tile.isConnected(EnumFacing.NORTH) && !tile.isConnected(EnumFacing.SOUTH));
        tile.allowBlockedFaces = false;
        assertEquals(0, tile.getBlockedConnections());
        tile.allowBlockedFaces = true;

        NBTTagCompound saved = tile.writeToNBT(new NBTTagCompound());
        assertTrue(saved.hasKey("FrameMaterial") && saved.hasKey("Covers"));
        TestPipeTile reloaded = new TestPipeTile();
        reloaded.readFromNBT(saved);
        assertEquals(tile.getConnections(), reloaded.getConnections());
        assertEquals(tile.getBlockedConnections(), reloaded.getBlockedConnections());
        assertEquals(tile.getPaintingColor(), reloaded.getPaintingColor());
    }

    static final class TrackingWorld extends World {
        int chunkDirtyCount, renderCount;
        int[] lastRenderBounds;

        TrackingWorld(boolean remote) {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()),
                    new WorldProviderSurface(), new Profiler(), remote);
        }

        @Override protected @NotNull IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity unusedTile) { chunkDirtyCount++; }
        @Override public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
            renderCount++;
            lastRenderBounds = new int[] { x1, y1, z1, x2, y2, z2 };
        }
    }

    enum TestPipeType implements IPipeType<String> {
        THICK(0.75F), THIN(0.25F);
        private final float t;
        TestPipeType(float t) { this.t = t; }
        @Override public String getName() { return name().toLowerCase(); }
        @Override public float getThickness() { return t; }
        @Override public String modifyProperties(String base) { return base; }
        @Override public boolean isPaintable() { return true; }
    }

    static class TestPipeTile extends TileEntityPipeBase<TestPipeType, String> {
        boolean allowBlockedFaces = true;
        @Override public Class<TestPipeType> getPipeTypeClass() { return TestPipeType.class; }
        @Override public boolean canHaveBlockedFaces() { return allowBlockedFaces; }
        @Override public BlockPipe<TestPipeType, String, ?> getPipeBlock() { return null; }
        @Override public void notifyBlockUpdate() {}
    }

    static final class TickingTestPipeTile extends TestPipeTile implements ITickable {
        @Override public void update() {}
    }
}
