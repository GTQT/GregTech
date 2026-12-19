package gregtech.api.cover;

import gregtech.api.pipenet.block.BlockPipe;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Vector3;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverUtilAndRayTracerTest {

    @Test
    void coverUtilDetectsEdgeIntersectionAndHandlesDefaultCtor() {
        assertNotNull(new CoverUtil());
        Cuboid6 plate = CoverUtil.getCoverPlateBox(EnumFacing.UP, 0.2);
        assertEquals(0.8, plate.min.y, 1e-9);
        assertEquals(1.0, plate.max.y, 1e-9);

        IndexedCuboid6 touching = new IndexedCuboid6("t", new Cuboid6(0.0, 0.0, 0.0, 1.0, 0.9, 1.0));
        IndexedCuboid6 clear = new IndexedCuboid6("c", new Cuboid6(0.0, 0.0, 0.0, 1.0, 0.7, 1.0));
        assertTrue(CoverUtil.doesCoverCollide(EnumFacing.UP, Collections.singletonList(touching), 0.2));
        assertFalse(CoverUtil.doesCoverCollide(EnumFacing.UP, Collections.singletonList(clear), 0.2));
        assertFalse(CoverUtil.doesCoverCollide(EnumFacing.UP, Collections.singletonList(touching), 0.0));
    }

    @Test
    void traceCoverSideUsesCoverSideDataAndPipeConnectionData() {
        BlockPos pos = new BlockPos(2, 3, 4);
        Vector3 hit = new Vector3(2.5, 3.5, 4.0);

        IndexedCuboid6 coverBox = new IndexedCuboid6(new CoverRayTracer.CoverSideData(EnumFacing.WEST), Cuboid6.full);
        CuboidRayTraceResult coverHit = new CuboidRayTraceResult(hit, pos, EnumFacing.NORTH, coverBox, 1.0);
        assertEquals(EnumFacing.WEST, CoverRayTracer.traceCoverSide(coverHit));

        IndexedCuboid6 pipeBox = new IndexedCuboid6(new BlockPipe.PipeConnectionData(EnumFacing.EAST), Cuboid6.full);
        CuboidRayTraceResult pipeHit = new CuboidRayTraceResult(hit, pos, EnumFacing.NORTH, pipeBox, 1.0);
        assertEquals(EnumFacing.EAST, CoverRayTracer.traceCoverSide(pipeHit));
    }

    @Test
    void traceCoverSideRespectsPrimaryBoxDataUsePlacementGrid() {
        BlockPos pos = new BlockPos(1, 2, 3);
        Vector3 cornerHit = new Vector3(1.1, 2.1, 3.0);

        IndexedCuboid6 rawBox = new IndexedCuboid6(new CoverRayTracer.PrimaryBoxData(false), Cuboid6.full);
        CuboidRayTraceResult rawHit = new CuboidRayTraceResult(cornerHit, pos, EnumFacing.NORTH, rawBox, 1.0);
        assertEquals(EnumFacing.NORTH, CoverRayTracer.traceCoverSide(rawHit));

        IndexedCuboid6 gridBox = new IndexedCuboid6(new CoverRayTracer.PrimaryBoxData(true), Cuboid6.full);
        CuboidRayTraceResult gridHit = new CuboidRayTraceResult(cornerHit, pos, EnumFacing.NORTH, gridBox, 1.0);
        assertEquals(EnumFacing.SOUTH, CoverRayTracer.traceCoverSide(gridHit));
    }

    @Test
    void traceCoverSideFallsBackToGridHitForNullUnknownAndPlainRayTrace() {
        BlockPos pos = new BlockPos(0, 0, 0);
        Vector3 leftEdge = new Vector3(0.1, 0.5, 0.0);

        IndexedCuboid6 nullBox = new IndexedCuboid6(null, Cuboid6.full);
        CuboidRayTraceResult nullHit = new CuboidRayTraceResult(leftEdge, pos, EnumFacing.NORTH, nullBox, 1.0);
        assertEquals(EnumFacing.WEST, CoverRayTracer.traceCoverSide(nullHit));

        IndexedCuboid6 unknownBox = new IndexedCuboid6("unknown", Cuboid6.full);
        CuboidRayTraceResult unknownHit = new CuboidRayTraceResult(leftEdge, pos, EnumFacing.NORTH, unknownBox, 1.0);
        assertEquals(EnumFacing.WEST, CoverRayTracer.traceCoverSide(unknownHit));

        RayTraceResult plain = new RayTraceResult(new Vec3d(0.5, 0.5, 1.0), EnumFacing.SOUTH, pos);
        assertEquals(EnumFacing.SOUTH, CoverRayTracer.traceCoverSide(plain));
        assertEquals(EnumFacing.SOUTH, CoverRayTracer.determineGridSideHit(plain));
    }
}
