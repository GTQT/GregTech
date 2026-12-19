package gregtech.api.worldgen.generator;

import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraftforge.fml.common.Loader;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GridGenerationMathTest {

    private static Object prevNamedMods;

    @BeforeAll
    static void initLoaderMods() throws Exception {
        Field field = Loader.class.getDeclaredField("namedMods");
        field.setAccessible(true);
        prevNamedMods = field.get(Loader.instance());
        if (prevNamedMods == null) {
            field.set(Loader.instance(), Collections.emptyMap());
        }
    }

    @AfterAll
    static void restoreLoaderMods() throws Exception {
        Field field = Loader.class.getDeclaredField("namedMods");
        field.setAccessible(true);
        field.set(Loader.instance(), prevNamedMods);
    }

    @Test
    void packChunkKeyDistinguishesNegativeAndExtremeCoordinates() {
        long k1 = GridGenerationMath.packChunkKey(-1, -1);
        long k2 = GridGenerationMath.packChunkKey(-1, 0);
        long k3 = GridGenerationMath.packChunkKey(0, -1);
        assertNotEquals(k1, k2);
        assertNotEquals(k1, k3);
        assertNotEquals(k2, k3);
        assertEquals(0xFFFFFFFFFFFFFFFFL, k1);
        assertEquals(GridGenerationMath.packChunkKey(Integer.MIN_VALUE, Integer.MAX_VALUE),
                GridGenerationMath.packChunkKey(Integer.MIN_VALUE, Integer.MAX_VALUE));
    }

    @Test
    void findOptimalCornerIndexSelectsAllFourCornersClosestToGridCenter() {
        // grid (0,0) of 3x3 chunks has center at (23, 23)
        assertEquals(3, GridGenerationMath.findOptimalCornerIndex(0, 0, 0, 0, 3, 3));
        assertEquals(2, GridGenerationMath.findOptimalCornerIndex(0, 0, 2, 0, 3, 3));
        assertEquals(1, GridGenerationMath.findOptimalCornerIndex(0, 0, 0, 2, 3, 3));
        assertEquals(0, GridGenerationMath.findOptimalCornerIndex(0, 0, 2, 2, 3, 3));

        // grid (2,-1) of 3x3 chunks has center at (119, -25)
        assertEquals(3, GridGenerationMath.findOptimalCornerIndex(2, -1, 6, -3, 3, 3));
        assertEquals(2, GridGenerationMath.findOptimalCornerIndex(2, -1, 8, -3, 3, 3));
        assertEquals(1, GridGenerationMath.findOptimalCornerIndex(2, -1, 6, -1, 3, 3));
        assertEquals(0, GridGenerationMath.findOptimalCornerIndex(2, -1, 8, -1, 3, 3));
    }

    @Test
    void packAndUnpackBlockIndexPreservesNegativeYAndNegativeIndex() {
        long packed = GridGenerationMath.packBlockIndex(15, -60, 3, -64, -7);
        assertEquals(15, GridGenerationMath.unpackLocalX(packed));
        assertEquals(3, GridGenerationMath.unpackLocalZ(packed));
        assertEquals(-60, GridGenerationMath.unpackWorldY(packed, -64));
        assertEquals(-7, GridGenerationMath.unpackBlockIndex(packed));

        long vanilla = GridGenerationMath.packBlockIndex(0, 255, 15, 0, 42);
        assertEquals(0, GridGenerationMath.unpackLocalX(vanilla));
        assertEquals(15, GridGenerationMath.unpackLocalZ(vanilla));
        assertEquals(255, GridGenerationMath.unpackWorldY(vanilla, 0));
        assertEquals(42, GridGenerationMath.unpackBlockIndex(vanilla));
    }

    @Test
    void computeMaxCyclesAndVeinCenterRespectFlagsAndBounds() {
        Random zeroRng = new Random() {
            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
        assertEquals(2, GridGenerationMath.computeMaxCycles(2, 0, zeroRng));
        assertEquals(5, GridGenerationMath.computeMaxCycles(2, 3, new Random() {
            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }
        }));
        assertEquals(24, GridGenerationMath.computeVeinCenterCoord(0, 48, true, true, zeroRng));
        assertEquals(-48, GridGenerationMath.computeVeinCenterCoord(-1, 48, true, false, zeroRng));
        assertEquals(-48, GridGenerationMath.computeVeinCenterCoord(-1, 48, false, true, zeroRng));
    }

    @Test
    void computeVeinHeightRangeClampsBoundsAndReturnsNullWhenInverted() {
        assertArrayEquals(new int[] { -61, 40 },
                GridGenerationMath.computeVeinHeightRange(-100, 48, 8, 60, -64));
        assertArrayEquals(new int[] { 20, 50 },
                GridGenerationMath.computeVeinHeightRange(20, 100, 10, 50, 0));
        assertNull(GridGenerationMath.computeVeinHeightRange(50, 58, 8, 100, 0));
        assertNull(GridGenerationMath.computeVeinHeightRange(0, 100, 10, 3, 0));
    }

    @Test
    void leanShellProximityAndProbabilityHandleZeroExtentsAndAllAxes() {
        assertTrue(GridGenerationMath.isChunkNearLeanShell(26, 26, 0, 0, 10, 10));
        assertTrue(GridGenerationMath.isChunkNearLeanShell(100, -60, 96, -64, 10, 10));
        assertTrue(GridGenerationMath.isChunkNearLeanShell(122, -38, 96, -64, 10, 10));
        assertFalse(GridGenerationMath.isChunkNearLeanShell(123, -60, 96, -64, 10, 10));
        assertFalse(GridGenerationMath.isChunkNearLeanShell(100, -37, 96, -64, 10, 10));

        assertEquals(-1.0, GridGenerationMath.computeLeanOreProbability(1, 1, 1, 0, 10, 10));
        assertEquals(-1.0, GridGenerationMath.computeLeanOreProbability(1, 1, 1, 10, 0, 10));
        assertEquals(-1.0, GridGenerationMath.computeLeanOreProbability(1, 1, 1, 10, 10, 0));
        assertEquals(-1.0, GridGenerationMath.computeLeanOreProbability(5, 6, 7, 10, 12, 14));
        assertEquals(-1.0, GridGenerationMath.computeLeanOreProbability(0, 6, 0, 10, 12, 14));
        assertEquals(-1.0, GridGenerationMath.computeLeanOreProbability(0, 0, 7, 10, 12, 14));
        double delta = GridGenerationMath.LEAN_ORE_PROB_FAR - GridGenerationMath.LEAN_ORE_PROB_NEAR;
        double expectedY = GridGenerationMath.LEAN_ORE_PROB_NEAR + delta * (2.0 * (7.0 / 12.0) - 1.0);
        double expectedZ = GridGenerationMath.LEAN_ORE_PROB_NEAR + delta * (2.0 * (8.0 / 14.0) - 1.0);
        assertEquals(expectedY, GridGenerationMath.computeLeanOreProbability(0, 7, 0, 10, 12, 14), 1e-12);
        assertEquals(expectedZ, GridGenerationMath.computeLeanOreProbability(0, 0, 8, 10, 12, 14), 1e-12);
        assertEquals(GridGenerationMath.LEAN_ORE_PROB_FAR,
                GridGenerationMath.computeLeanOreProbability(10, 0, 0, 10, 12, 14), 1e-12);
        assertEquals(GridGenerationMath.LEAN_ORE_PROB_FAR,
                GridGenerationMath.computeLeanOreProbability(0, 12, 0, 10, 12, 14), 1e-12);
        assertEquals(GridGenerationMath.LEAN_ORE_PROB_FAR,
                GridGenerationMath.computeLeanOreProbability(0, 0, 14, 10, 12, 14), 1e-12);
    }

    @Test
    void priorityComparatorAvoidsOverflowAndDirectWriteChecksAllFourFlags() {
        assertTrue(GridGenerationMath.compareDepositPriorityDesc(Integer.MAX_VALUE, "b", Integer.MIN_VALUE, "a") < 0);
        assertTrue(GridGenerationMath.compareDepositPriorityDesc(Integer.MIN_VALUE, "a", Integer.MAX_VALUE, "b") > 0);
        assertTrue(GridGenerationMath.compareDepositPriorityDesc(5, "alpha", 5, "beta") < 0);
        assertEquals(0, GridGenerationMath.compareDepositPriorityDesc(5, "same", 5, "same"));

        assertTrue(GridGenerationMath.isDirectWriteSafe(255, 255, 0, 0, false, false));
        assertFalse(GridGenerationMath.isDirectWriteSafe(255, 0, 0, 0, false, false));
        assertFalse(GridGenerationMath.isDirectWriteSafe(0, 0, 0, 15, false, false));
        assertFalse(GridGenerationMath.isDirectWriteSafe(0, 0, 0, 0, true, false));
        assertFalse(GridGenerationMath.isDirectWriteSafe(0, 0, 0, 0, false, true));
    }

    @Test
    void worldHeightCompatReturnsVanillaAndNoOpScopeWithoutFfd() throws Exception {
        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        assertFalse(WorldHeightCompat.isExtended(remote));
        LongDistanceTestWorld nether = new LongDistanceTestWorld(false);
        nether.provider.setDimension(-1);
        assertFalse(WorldHeightCompat.isExtended(nether));
        LongDistanceTestWorld surface = new LongDistanceTestWorld(false);
        assertFalse(WorldHeightCompat.isExtended(surface));
        assertEquals(0, WorldHeightCompat.minY(surface));
        assertEquals(256, WorldHeightCompat.maxYExclusive(surface));
        AutoCloseable scope = WorldHeightCompat.enterExtendedWorldgen(surface);
        assertNotNull(scope);
        scope.close();
    }
}
