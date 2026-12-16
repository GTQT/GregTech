package gregtech.api.pipenet;

import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class NodeAndRoutePathTest {

    @Test
    void nodeTracksFieldsAndBlockedBitmaskPerFacing() {
        for (EnumFacing openFace : EnumFacing.VALUES) {
            int singleBit = 1 << openFace.getIndex();
            Node<String> singleOpen = new Node<>("iron", singleBit, Node.DEFAULT_MARK, true);
            assertEquals("iron", singleOpen.data);
            assertEquals(singleBit, singleOpen.openConnections);
            assertEquals(0, singleOpen.mark);
            assertTrue(singleOpen.isActive);
            for (EnumFacing check : EnumFacing.VALUES) {
                assertEquals(check != openFace, singleOpen.isBlocked(check));
            }

            int allExceptOne = 0x3F & ~singleBit;
            Node<String> singleClosed = new Node<>("gold", allExceptOne, 7, false);
            assertEquals(7, singleClosed.mark);
            assertFalse(singleClosed.isActive);
            for (EnumFacing check : EnumFacing.VALUES) {
                assertEquals(check == openFace, singleClosed.isBlocked(check));
            }
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void routePathDefaultsDelegatePosNeighborAndOppositeFaceCapability() {
        IPipeTile<?, ?> pipe = Mockito.mock(IPipeTile.class);
        BlockPos pos = new BlockPos(4, 65, -3);
        Capability<String> cap = Mockito.mock(Capability.class);
        TileEntity neighbor = new TileEntity() {
            @Override
            public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
                if (capability == cap && facing == EnumFacing.WEST) {
                    return (T) "payload";
                }
                return null;
            }
        };
        when(pipe.getPipePos()).thenReturn(pos);
        when(pipe.getNeighbor(EnumFacing.EAST)).thenReturn(neighbor);

        IRoutePath<IPipeTile<?, ?>> path = routePath(pipe, EnumFacing.EAST, 3);
        assertSame(pipe, path.getTargetPipe());
        assertEquals(pos, path.getTargetPipePos());
        assertSame(neighbor, path.getTargetTileEntity());
        assertEquals(3, path.getDistance());
        assertEquals("payload", path.getTargetCapability(cap));
        assertNull(path.getTargetCapability(Mockito.mock(Capability.class)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void routePathReturnsNullCapabilityWhenNeighborIsAbsentOrWrongFace() {
        IPipeTile<?, ?> pipe = Mockito.mock(IPipeTile.class);
        Capability<String> cap = Mockito.mock(Capability.class);
        TileEntity wrongFaceTile = new TileEntity() {
            @Override
            public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
                return facing == EnumFacing.NORTH ? (T) "wrong" : null;
            }
        };
        when(pipe.getNeighbor(EnumFacing.NORTH)).thenReturn(null);
        when(pipe.getNeighbor(EnumFacing.SOUTH)).thenReturn(wrongFaceTile);

        IRoutePath<IPipeTile<?, ?>> emptyPath = routePath(pipe, EnumFacing.NORTH, 1);
        assertNull(emptyPath.getTargetTileEntity());
        assertNull(emptyPath.getTargetCapability(cap));

        IRoutePath<IPipeTile<?, ?>> oppositePath = routePath(pipe, EnumFacing.SOUTH, 2);
        assertEquals("wrong", oppositePath.getTargetCapability(cap));
    }

    @Test
    void pipeTileDefaultMethodsDelegateWorldPosTickTimerAndBlockedFlag() {
        World world = new HeadlessServerWorld();
        world.setTotalWorldTime(42L);
        BlockPos pos = new BlockPos(1, 2, 3);
        IPipeTile<?, ?> tile = Mockito.mock(IPipeTile.class, Mockito.CALLS_REAL_METHODS);
        when(tile.getPipeWorld()).thenReturn(world);
        when(tile.getPipePos()).thenReturn(pos);

        assertSame(world, tile.world());
        assertEquals(pos, tile.pos());
        assertEquals(42L, tile.getTickTimer());
        assertTrue(tile.canHaveBlockedFaces());
    }

    private static IRoutePath<IPipeTile<?, ?>> routePath(IPipeTile<?, ?> pipe, EnumFacing facing, int distance) {
        return new IRoutePath<IPipeTile<?, ?>>() {
            @Override public @NotNull IPipeTile<?, ?> getTargetPipe() { return pipe; }
            @Override public @NotNull EnumFacing getTargetFacing() { return facing; }
            @Override public int getDistance() { return distance; }
        };
    }
}
