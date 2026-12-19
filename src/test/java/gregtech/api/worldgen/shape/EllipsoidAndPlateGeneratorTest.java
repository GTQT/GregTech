package gregtech.api.worldgen.shape;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EllipsoidAndPlateGeneratorTest {

    @Test
    void ellipsoidGeneratorIsDeterministicAndExposesBounds() {
        EllipsoidGenerator gen = new EllipsoidGenerator(1, 3);
        assertEquals(Integer.MAX_VALUE, gen.getYRadius());
        assertEquals(new Vec3i(6, 3, 6), gen.getMaxSize());

        List<BlockPos> first = new ArrayList<>();
        List<BlockPos> second = new ArrayList<>();
        gen.generate(new Random(12345L), (x, y, z, r) -> first.add(new BlockPos(x, y, z)));
        gen.generate(new Random(12345L), (x, y, z, r) -> second.add(new BlockPos(x, y, z)));
        assertEquals(first, second);
        assertEquals(7 * 7 * 3, first.size());
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1, 2, 3, 4 })
    void ellipsoidGeneratorAppliesTiltFormulaAcrossAllFiveCases(int tiltCase) {
        EllipsoidGenerator gen = new EllipsoidGenerator(1, 3);
        Random fixed = new Random() {
            @Override
            public int nextInt(int bound) {
                return bound == 5 ? tiltCase : 7; // h = (7 + 1) / 4 = 2
            }
        };
        List<BlockPos> points = new ArrayList<>();
        gen.generate(fixed, (x, y, z, r) -> points.add(new BlockPos(x, y, z)));
        assertEquals(7 * 7 * 3, points.size());
        int expectedP = expectedTilt(tiltCase, 3, 3);
        assertTrue(points.contains(new BlockPos(3, expectedP * 2, 3)));
        assertTrue(points.contains(new BlockPos(3, expectedP * 2 - 1, 3)));
        assertTrue(points.contains(new BlockPos(3, expectedP * 2 + 1, 3)));
    }

    @Test
    void layeredGeneratorUsesYRadiusAndDisablesRandomFlag() {
        LayeredGenerator def = new LayeredGenerator(1, 3);
        assertEquals(3, def.getYRadius());
        assertEquals(new Vec3i(6, 3, 6), def.getMaxSize());

        LayeredGenerator custom = new LayeredGenerator(2, 2, 1);
        assertEquals(1, custom.getYRadius());
        assertEquals(new Vec3i(4, 1, 4), custom.getMaxSize());
        List<BlockPos> points = new ArrayList<>();
        custom.generate(new Random(1L), (x, y, z, withRandom) -> {
            assertFalse(withRandom);
            points.add(new BlockPos(x, y, z));
            return true;
        });
        assertEquals(5 * 5 * 3, points.size());
    }

    @Test
    void plateGeneratorEmitsFullBoxWithoutRotationOrSharpness() {
        PlateGenerator defaultPlate = new PlateGenerator(2, 2, 4, 4, 2, 2);
        assertEquals(new Vec3i(8, 8, 8), defaultPlate.getMaxSize());
        PlateGenerator solid = new PlateGenerator(2, 2, 4, 4, 2, 2, 0.0f, 0.0f);
        Random noRotate = new Random() {
            @Override
            public boolean nextBoolean() {
                return false;
            }
        };
        List<BlockPos> points = new ArrayList<>();
        solid.generate(noRotate, (x, y, z, r) -> points.add(new BlockPos(x, y, z)));
        assertEquals(3 * 5 * 3, points.size());
        assertTrue(points.contains(new BlockPos(1, -1, 2)));
        assertTrue(points.contains(new BlockPos(-1, 1, -2)));
    }

    @Test
    void plateGeneratorHandlesRotationRangesAndSharpnessSkipping() {
        PlateGenerator sharp = new PlateGenerator(2, 4, 2, 4, 2, 4, 1.0f, 1.0f);
        Random rotateAndCarve = new Random() {
            @Override
            public int nextInt(int bound) {
                return 0;
            }

            @Override
            public boolean nextBoolean() {
                return true;
            }

            @Override
            public float nextFloat() {
                return 0.5f;
            }
        };
        List<BlockPos> points = new ArrayList<>();
        sharp.generate(rotateAndCarve, (x, y, z, r) -> points.add(new BlockPos(x, y, z)));
        // PlateGenerator keeps skipping while hasRoofSub stays true; with nextBoolean()==true every y is skipped
        assertEquals(0, points.size());
    }

    @Test
    void plateGeneratorSwapsAxesWhenRotatedAndSkipsFloorWhenFloorSharpened() {
        PlateGenerator plate = new PlateGenerator(4, 4, 2, 2, 2, 2, 0.0f, 1.0f);
        Random rotateStopRoof = new Random() {
            private int bools;

            @Override
            public boolean nextBoolean() {
                return bools++ == 0;
            }

            @Override
            public float nextFloat() {
                return 0.5f;
            }
        };
        List<BlockPos> full = new ArrayList<>();
        plate.generate(rotateStopRoof, (x, y, z, r) -> full.add(new BlockPos(x, y, z)));
        // length=2, depth=1 rotated -> |x|<=1, |z|<=2; roof quirk clears hasRoofSub at y=-1 -> all 45 blocks kept
        assertEquals(3 * 5 * 3, full.size());
        assertTrue(full.stream().allMatch(p -> Math.abs(p.getX()) <= 1 && Math.abs(p.getZ()) <= 2));

        PlateGenerator floorSharp = new PlateGenerator(4, 4, 2, 2, 2, 2, 1.0f, 0.0f);
        List<BlockPos> noFloor = new ArrayList<>();
        floorSharp.generate(rotateStopRoof, (x, y, z, r) -> noFloor.add(new BlockPos(x, y, z)));
        assertEquals(3 * 5 * 2, noFloor.size());
        assertTrue(noFloor.stream().noneMatch(p -> p.getY() == -1));
    }

    @Test
    void plateGeneratorRangedDimensionsRespectMaxBound() {
        PlateGenerator ranged = new PlateGenerator(2, 6, 4, 8, 2, 6, 0.0f, 0.0f);
        Random maxRangeNoRotate = new Random() {
            @Override public int nextInt(int bound) { return bound - 1; }
            @Override public boolean nextBoolean() { return false; }
        };
        List<BlockPos> points = new ArrayList<>();
        ranged.generate(maxRangeNoRotate, (x, y, z, r) -> points.add(new BlockPos(x, y, z)));
        // length=(2+3)/2=2, depth=(4+3)/2=3, height=(2+3)/2=2 -> 5*7*5 = 175
        assertEquals(5 * 7 * 5, points.size());
        assertEquals(2, points.stream().mapToInt(p -> Math.abs(p.getX())).max().getAsInt());
        assertEquals(3, points.stream().mapToInt(p -> Math.abs(p.getZ())).max().getAsInt());
        assertEquals(2, points.stream().mapToInt(p -> Math.abs(p.getY())).max().getAsInt());
    }

    @Test
    void plateGeneratorHalfSharpnessBoundaryDoesNotCarve() {
        PlateGenerator halfSharp = new PlateGenerator(2, 2, 2, 2, 2, 2, 0.5f, 0.5f);
        Random exactHalf = new Random() {
            private int bools;
            @Override public boolean nextBoolean() { return bools++ > 0; }
            @Override public float nextFloat() { return 0.5f; }
        };
        List<BlockPos> uncarved = new ArrayList<>();
        halfSharp.generate(exactHalf, (x, y, z, r) -> uncarved.add(new BlockPos(x, y, z)));
        assertEquals(3 * 3 * 3, uncarved.size());
        assertTrue(uncarved.contains(new BlockPos(0, -1, 0)));
        assertTrue(uncarved.contains(new BlockPos(0, 1, 0)));
    }

    private static int expectedTilt(int tiltCase, int x, int z) {
        if (tiltCase == 1) return (x / 3) + (z / 3);
        if (tiltCase == 2) return (x / 3) - (z / 3);
        if (tiltCase == 3) return -(x / 3) + (z / 3);
        if (tiltCase == 4) return -(x / 3) - (z / 3);
        return 0;
    }
}
