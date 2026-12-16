package gregtech.common.pipelike;

import gregtech.api.GregTechAPI;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;
import gregtech.common.pipelike.laser.tile.TileEntityLaserPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class PipeCollectorWalkerTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initOrePrefix() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
    }

    @AfterAll
    static void restoreOrePrefix() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void collectsConnectedBranchedPipesAndIgnoresOtherTypesAndNonPipes() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos p0 = BlockPos.ORIGIN;
        BlockPos p1 = p0.east();
        BlockPos p2 = p1.north();
        BlockPos p3 = p1.south();
        BlockPos p4 = p1.east();

        StubPipe pipe0 = place(world, p0, EnumFacing.EAST, EnumFacing.WEST);
        place(world, p1, EnumFacing.WEST, EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.EAST);
        place(world, p2, EnumFacing.SOUTH);
        place(world, p3, EnumFacing.NORTH);
        world.putTile(p0.west(), new TileEntity() {}, true);
        world.putTile(p4, new TileEntityLaserPipe(), true);

        List<BlockPos> visited = new ArrayList<>();
        PipeCollectorWalker.collectPipeNet(world, p0, pipe0, pipe -> {
            visited.add(pipe.getPipePos());
            return true;
        });

        assertEquals(4, visited.size());
        assertTrue(visited.contains(p0) && visited.contains(p1) && visited.contains(p2) && visited.contains(p3));
        assertFalse(visited.contains(p4));
    }

    @Test
    void stopsTraversalImmediatelyWhenPipeFunctionReturnsFalse() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos p0 = BlockPos.ORIGIN;
        BlockPos p1 = p0.east();
        BlockPos p2 = p1.east();
        BlockPos p3 = p2.east();

        StubPipe pipe0 = place(world, p0, EnumFacing.EAST);
        place(world, p1, EnumFacing.WEST, EnumFacing.EAST);
        place(world, p2, EnumFacing.WEST, EnumFacing.EAST);
        place(world, p3, EnumFacing.WEST);

        List<BlockPos> visited = new ArrayList<>();
        PipeCollectorWalker.collectPipeNet(world, p0, pipe0, pipe -> {
            visited.add(pipe.getPipePos());
            return !p1.equals(pipe.getPipePos());
        });

        assertEquals(2, visited.size());
        assertEquals(p0, visited.get(0));
        assertEquals(p1, visited.get(1));
    }

    @Test
    void handlesNullPipeFunctionAcrossBranchedNetworkWithoutError() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos p0 = BlockPos.ORIGIN;
        BlockPos p1 = p0.east();
        BlockPos p2 = p1.north();
        BlockPos p3 = p1.south();

        StubPipe pipe0 = place(world, p0, EnumFacing.EAST);
        place(world, p1, EnumFacing.WEST, EnumFacing.NORTH, EnumFacing.SOUTH);
        place(world, p2, EnumFacing.SOUTH);
        place(world, p3, EnumFacing.NORTH);

        PipeCollectorWalker.collectPipeNet(world, p0, pipe0, null);

        List<IPipeTile<?, ?>> collected = new ArrayList<>();
        PipeCollectorWalker.collectPipeNet(world, p0, pipe0, tile -> {
            collected.add(tile);
            return true;
        });
        assertEquals(4, collected.size());
    }

    private static StubPipe place(LongDistanceTestWorld world, BlockPos pos, EnumFacing... sides) {
        int mask = 0;
        for (EnumFacing side : sides) {
            mask |= 1 << side.getIndex();
        }
        StubPipe pipe = new StubPipe(mask);
        world.putTile(pos, pipe, true);
        return pipe;
    }

    private static final class StubPipe extends TileEntityItemPipe {

        private final int connections;

        StubPipe(int connections) {
            this.connections = connections;
        }

        @Override public boolean isConnected(EnumFacing side) { return (connections & (1 << side.getIndex())) != 0; }
        @Override public boolean isFaceBlocked(EnumFacing side) { return false; }
    }
}
