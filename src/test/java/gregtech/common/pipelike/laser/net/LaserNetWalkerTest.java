package gregtech.common.pipelike.laser.net;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.ILaserContainer;
import gregtech.common.pipelike.laser.tile.TileEntityLaserPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(HeadlessMteTestExtension.class)
class LaserNetWalkerTest {

    private static Capability<ILaserContainer> previousLaserCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        previousLaserCap = GregtechTileCapabilities.CAPABILITY_LASER;
        if (GregtechTileCapabilities.CAPABILITY_LASER == null) {
            Capability<ILaserContainer> cap = Mockito.mock(Capability.class);
            Mockito.when(cap.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
            GregtechTileCapabilities.CAPABILITY_LASER = cap;
        }
    }

    @AfterAll
    static void tearDownCap() {
        GregtechTileCapabilities.CAPABILITY_LASER = previousLaserCap;
    }

    @Test
    void walksAllThreeAxesStraightAndIgnoresPerpendicularBendsAndSourceFace() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        ILaserContainer laser = Mockito.mock(ILaserContainer.class);
        for (EnumFacing dir : new EnumFacing[] { EnumFacing.EAST, EnumFacing.UP, EnumFacing.SOUTH }) {
            BlockPos start = new BlockPos(dir.ordinal() * 8, 64, 4);
            BlockPos mid = start.offset(dir);
            EnumFacing bend = dir == EnumFacing.UP ? EnumFacing.EAST : EnumFacing.UP;
            placePipe(world, start, dir.getOpposite(), dir);
            placePipe(world, mid, dir.getOpposite(), dir, bend);
            world.putTile(start.offset(dir.getOpposite()),
                    new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, laser), true);
            world.putTile(mid.offset(bend),
                    new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, laser), true);
            world.putTile(mid.offset(dir),
                    new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, laser), true);

            LaserRoutePath route = LaserNetWalker.createNetData(world, start, dir.getOpposite());
            assertNotNull(route);
            assertEquals(dir, route.getTargetFacing());
            assertEquals(mid, route.getTargetPipePos());
            assertEquals(2, route.getDistance());
        }
    }

    @Test
    void splitsIntoSubWalkersAndStopsBeforeForbiddenChunk() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        ILaserContainer laser = Mockito.mock(ILaserContainer.class);
        BlockPos mid = new BlockPos(4, 64, 4);
        placePipe(world, mid, EnumFacing.WEST, EnumFacing.EAST);
        placePipe(world, mid.west(), EnumFacing.EAST, EnumFacing.WEST);
        placePipe(world, mid.east(), EnumFacing.WEST, EnumFacing.EAST);
        world.putTile(mid.west(2), new TileEntity() {}, true);
        world.putTile(mid.east(2),
                new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, laser), true);
        LaserRoutePath found = LaserNetWalker.createNetData(world, mid, EnumFacing.EAST);
        assertNotNull(found);
        assertEquals(2, found.getDistance());
        assertEquals(EnumFacing.EAST, found.getTargetFacing());

        BlockPos p0 = new BlockPos(14, 64, 4);
        placePipe(world, p0, EnumFacing.WEST, EnumFacing.EAST);
        placePipe(world, p0.east(), EnumFacing.WEST, EnumFacing.EAST);
        world.putTile(p0.west(),
                new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, laser), true);
        world.chunkAt(new BlockPos(16, 64, 4), true);
        world.forbidGetTileEntityInChunk(new BlockPos(16, 64, 4));
        LaserRoutePath stopped = LaserNetWalker.createNetData(world, p0, EnumFacing.EAST);
        assertNotNull(stopped);
        assertEquals(EnumFacing.WEST, stopped.getTargetFacing());
    }

    @Test
    void returnsNullForDeadEndAndFailedMarkerForUnloadedOrMissingSource() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos deadEnd = new BlockPos(4, 70, 4);
        placePipe(world, deadEnd, EnumFacing.NORTH, EnumFacing.SOUTH);
        BlockPos chunkEdge = new BlockPos(15, 64, 4);
        placePipe(world, chunkEdge, EnumFacing.WEST, EnumFacing.EAST);

        assertNull(LaserNetWalker.createNetData(world, deadEnd, EnumFacing.NORTH));
        assertSame(LaserNetWalker.FAILED_MARKER, LaserNetWalker.createNetData(world, chunkEdge, EnumFacing.WEST));
        assertSame(LaserNetWalker.FAILED_MARKER,
                LaserNetWalker.createNetData(world, new BlockPos(0, 64, 32), EnumFacing.NORTH));
    }

    @Property(tries = 60)
    void straightRunLengthDeterminesDistanceAndBendNeverReachesTarget(
            @ForAll @IntRange(min = 1, max = 10) int length,
            @ForAll EnumFacing.Axis axis) {
        Capability<ILaserContainer> prevCap = GregtechTileCapabilities.CAPABILITY_LASER;
        try {
            setUpCap();
            LongDistanceTestWorld world = new LongDistanceTestWorld(false);
            EnumFacing dir = axis == EnumFacing.Axis.X ? EnumFacing.EAST
                    : (axis == EnumFacing.Axis.Y ? EnumFacing.UP : EnumFacing.SOUTH);
            EnumFacing bend = axis == EnumFacing.Axis.Y ? EnumFacing.NORTH : EnumFacing.UP;
            BlockPos start = new BlockPos(2, 10, 2);
            ILaserContainer laser = Mockito.mock(ILaserContainer.class);
            WalkLaserPipe last = null;
            for (int i = 0; i < length; i++) last = placePipe(world, start.offset(dir, i), dir.getOpposite(), dir, bend);
            world.putTile(start.offset(dir, length - 1).offset(bend),
                    new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, laser), true);
            assertNull(LaserNetWalker.createNetData(world, start, dir.getOpposite()));
            world.putTile(start.offset(dir, length),
                    new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, laser), true);
            last.setPos(last.getPos());
            LaserRoutePath route = LaserNetWalker.createNetData(world, start, dir.getOpposite());
            assertNotNull(route);
            assertEquals(length, route.getDistance());
            assertEquals(dir, route.getTargetFacing());
        } finally {
            GregtechTileCapabilities.CAPABILITY_LASER = prevCap;
        }
    }

    private static WalkLaserPipe placePipe(LongDistanceTestWorld world, BlockPos pos, EnumFacing... sides) {
        int mask = 0;
        for (EnumFacing side : sides) mask |= 1 << side.getIndex();
        WalkLaserPipe pipe = new WalkLaserPipe(mask);
        world.putTile(pos, pipe, true);
        return pipe;
    }

    private static final class WalkLaserPipe extends TileEntityLaserPipe {

        private final int mask;

        WalkLaserPipe(int mask) { this.mask = mask; }

        @Override public boolean isConnected(EnumFacing side) { return (mask & (1 << side.getIndex())) != 0; }
    }
}
