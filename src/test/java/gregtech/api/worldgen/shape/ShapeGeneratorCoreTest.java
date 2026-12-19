package gregtech.api.worldgen.shape;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShapeGeneratorCoreTest {

    @Test
    void singleBlockGeneratorAdvancesOneBlockPerStepWithoutRepeatingSameDirection() {
        SingleBlockGenerator gen = new SingleBlockGenerator(12, 12);
        assertEquals(new Vec3i(12, 12, 12), gen.getMaxSize());
        List<BlockPos> points = new ArrayList<>();
        gen.generate(new Random(42L), (x, y, z, withRandom) -> {
            assertTrue(withRandom);
            points.add(new BlockPos(x, y, z));
            return true;
        });
        assertEquals(12, points.size());
        BlockPos prev = BlockPos.ORIGIN;
        BlockPos prevDelta = null;
        for (BlockPos cur : points) {
            BlockPos delta = cur.subtract(prev);
            int manhattan = Math.abs(delta.getX()) + Math.abs(delta.getY()) + Math.abs(delta.getZ());
            assertEquals(1, manhattan);
            if (prevDelta != null) {
                assertTrue(!delta.equals(prevDelta), "repeated direction " + delta);
            }
            prevDelta = delta;
            prev = cur;
        }
    }

    @Test
    void singleBlockGeneratorRespectsRandomCountRange() {
        SingleBlockGenerator gen = new SingleBlockGenerator(3, 8);
        List<BlockPos> points = new ArrayList<>();
        gen.generate(maxBoundRandom(), (x, y, z, withRandom) -> points.add(new BlockPos(x, y, z)));
        assertEquals(7, points.size());
    }

    @Test
    void sphereGeneratorFixedRadiusEmitsExactLatticeCount() {
        SphereGenerator gen = new SphereGenerator(2, 2);
        assertEquals(new Vec3i(4, 4, 4), gen.getMaxSize());
        List<BlockPos> points = new ArrayList<>();
        gen.generate(new Random(1L), (x, y, z, withRandom) -> {
            assertTrue(withRandom);
            assertTrue(x * x + y * y + z * z <= 4);
            points.add(new BlockPos(x, y, z));
            return true;
        });
        assertEquals(33, points.size());
    }

    @Test
    void sphereGeneratorMinGreaterThanMaxUsesMinAndRangeDrawsWithinBounds() {
        SphereGenerator inverted = new SphereGenerator(1, 0);
        List<BlockPos> invertedPoints = new ArrayList<>();
        inverted.generate(new Random(1L), (x, y, z, r) -> invertedPoints.add(new BlockPos(x, y, z)));
        assertEquals(7, invertedPoints.size());

        SphereGenerator ranged = new SphereGenerator(1, 4);
        int maxDistSq = 0;
        List<BlockPos> rangedPoints = new ArrayList<>();
        ranged.generate(maxBoundRandom(), (x, y, z, r) -> {
            rangedPoints.add(new BlockPos(x, y, z));
            return true;
        });
        for (BlockPos p : rangedPoints) {
            maxDistSq = Math.max(maxDistSq, p.getX() * p.getX() + p.getY() * p.getY() + p.getZ() * p.getZ());
        }
        assertEquals(9, maxDistSq);
    }

    @Test
    void slabGeneratorValidatesConstructorArgumentsAndDefaults() {
        SlabGenerator defaultSlab = new SlabGenerator(2, 5);
        assertEquals(1, defaultSlab.getYRadius());
        assertEquals(new Vec3i(10, 2, 10), defaultSlab.getMaxSize());
        assertThrows(IllegalArgumentException.class, () -> new SlabGenerator(0, 4, 1));
        assertThrows(IllegalArgumentException.class, () -> new SlabGenerator(5, 4, 1));
        assertThrows(IllegalArgumentException.class, () -> new SlabGenerator(2, 49, 1));
        assertThrows(IllegalArgumentException.class, () -> new SlabGenerator(2, 4, 0));
    }

    @Test
    void slabGeneratorEmitsFullRectangularPrismForFixedAndRangedRadii() {
        SlabGenerator fixed = new SlabGenerator(2, 2, 1);
        List<BlockPos> fixedPoints = new ArrayList<>();
        fixed.generate(new Random(1L), (x, y, z, r) -> fixedPoints.add(new BlockPos(x, y, z)));
        assertEquals(5 * 5 * 3, fixedPoints.size());

        SlabGenerator ranged = new SlabGenerator(1, 4, 2);
        List<BlockPos> rangedPoints = new ArrayList<>();
        ranged.generate(maxBoundRandom(), (x, y, z, r) -> rangedPoints.add(new BlockPos(x, y, z)));
        int maxAbsX = 0;
        int maxAbsY = 0;
        for (BlockPos p : rangedPoints) {
            maxAbsX = Math.max(maxAbsX, Math.abs(p.getX()));
            maxAbsY = Math.max(maxAbsY, Math.abs(p.getY()));
        }
        assertEquals(3, maxAbsX);
        assertEquals(2, maxAbsY);
        assertEquals(7 * 7 * 5, rangedPoints.size());
    }

    @Test
    void blockGeneratorAccessDefaultForwardsWithRandomAndReturnValue() {
        IBlockGeneratorAccess accept = (x, y, z, withRandom) -> {
            assertEquals(1, x);
            assertEquals(2, y);
            assertEquals(3, z);
            assertTrue(withRandom);
            return true;
        };
        IBlockGeneratorAccess reject = (x, y, z, withRandom) -> {
            assertTrue(withRandom);
            return false;
        };
        assertTrue(accept.generateBlock(1, 2, 3));
        assertFalse(reject.generateBlock(4, 5, 6));
    }

    private static Random maxBoundRandom() {
        return new Random() {
            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }
        };
    }
}
