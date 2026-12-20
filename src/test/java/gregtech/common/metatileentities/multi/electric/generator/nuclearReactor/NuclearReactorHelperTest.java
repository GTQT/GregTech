package gregtech.common.metatileentities.multi.electric.generator.nuclearReactor;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NuclearReactorHelperTest {

    @Test
    void widthAndDiameterHelpers_clampAndNormalizeEvenDownToOdd() {
        assertEquals(3, NuclearReactorHelper.clampWidth(0));
        assertEquals(3, NuclearReactorHelper.clampWidth(3));
        assertEquals(6, NuclearReactorHelper.clampWidth(6));
        assertEquals(9, NuclearReactorHelper.clampWidth(99));

        assertEquals(3, NuclearReactorHelper.widthFromSlotCount(-1));
        assertEquals(3, NuclearReactorHelper.widthFromSlotCount(0));
        assertEquals(3, NuclearReactorHelper.widthFromSlotCount(18));
        assertEquals(5, NuclearReactorHelper.widthFromSlotCount(30));
        assertEquals(9, NuclearReactorHelper.widthFromSlotCount(90));

        assertEquals(5, NuclearReactorHelper.normalizeFissionDiameter(4));
        assertEquals(5, NuclearReactorHelper.normalizeFissionDiameter(6));
        assertEquals(7, NuclearReactorHelper.normalizeFissionDiameter(7));
        assertEquals(15, NuclearReactorHelper.normalizeFissionDiameter(15));
        assertEquals(15, NuclearReactorHelper.normalizeFissionDiameter(20));
    }

    @Test
    void explosionAndOutputHelpers_clampNegativesNaNAndOverflow() {
        assertEquals(20.0f, NuclearReactorHelper.computeIcExplosionPower(-100, -5, Float.NaN), 1e-6f);
        assertEquals(20.0f, NuclearReactorHelper.computeIcExplosionPower(0, 0, -2.0f), 1e-6f);
        assertEquals(0.0f, NuclearReactorHelper.computeIcExplosionPower(10000, 5, 2.0f), 1e-6f);
        assertEquals(40.0f, NuclearReactorHelper.computeIcExplosionPower(10000, 10, 0.5f), 1e-6f);
        assertEquals(100.0f, NuclearReactorHelper.computeIcExplosionPower(99999, 99, 0.0f), 1e-6f);

        assertEquals(0L, NuclearReactorHelper.computeOutputPerSecond(-10L, 20));
        assertEquals(0L, NuclearReactorHelper.computeOutputPerSecond(10L, 0));
        assertEquals(800L, NuclearReactorHelper.computeOutputPerSecond(40L, 20));
        assertEquals(Long.MAX_VALUE, NuclearReactorHelper.computeOutputPerSecond(Long.MAX_VALUE / 2L, 4));
    }

    @Test
    void fissionBarFill_guardsZeroNegativeAndNaNForAllIndices() {
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(0, 500, 0, 0, 0, 0, 0), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(0, Double.NaN, 1000, 0, 0, 0, 0), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(0, 100, Double.POSITIVE_INFINITY, 0, 0, 0, 0), 1e-9);
        assertEquals(0.5, NuclearReactorHelper.computeFissionBarFill(0, 500, 1000, 0, 0, 0, 0), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(1, 0, 0, 50, 0, 0, 0), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(1, 0, 0, Double.NaN, 100, 0, 0), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(1, 0, 0, 50, Double.POSITIVE_INFINITY, 0, 0), 1e-9);
        assertEquals(0.25, NuclearReactorHelper.computeFissionBarFill(1, 0, 0, 25, 100, 0, 0), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(2, 0, 0, 0, 0, 0, 100), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(2, 0, 0, 0, 0, 10, 0), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(2, 0, 0, 0, 0, Double.POSITIVE_INFINITY, 100), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(2, 0, 0, 0, 0, 10, Double.POSITIVE_INFINITY), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(2, 0, 0, 0, 0, Double.MIN_VALUE, Double.MAX_VALUE), 1e-9);
        assertEquals(0.0, NuclearReactorHelper.computeFissionBarFill(2, 0, 0, 0, 0, 1e-5, 100), 1e-9);
        assertEquals(1.0, NuclearReactorHelper.computeFissionBarFill(2, 0, 0, 0, 0, 100, 100), 1e-9);
        assertEquals((Math.log(0.5) + 9.0) / 9.0,
                NuclearReactorHelper.computeFissionBarFill(2, 0, 0, 0, 0, 50, 100), 1e-9);
    }

    @Test
    void secondaryExplosionAndPackColumnXZ_preserveBoundsAndSignBits() {
        assertEquals(5.0f, NuclearReactorHelper.computeSecondaryExplosionPower(-5.0), 1e-6f);
        assertEquals(5.0f, NuclearReactorHelper.computeSecondaryExplosionPower(0.0), 1e-6f);
        assertEquals(5.0f, NuclearReactorHelper.computeSecondaryExplosionPower(1.0), 1e-6f);
        assertEquals(5.0f, NuclearReactorHelper.computeSecondaryExplosionPower(Double.NaN), 1e-6f);
        assertEquals(5.0f, NuclearReactorHelper.computeSecondaryExplosionPower(Double.POSITIVE_INFINITY), 1e-6f);
        assertEquals(5.0f + (float) Math.log(Math.E),
                NuclearReactorHelper.computeSecondaryExplosionPower(Math.E), 1e-6f);

        long packed = NuclearReactorHelper.packColumnXZ(-123, -7);
        assertEquals(-123, (int) (packed >> 32));
        assertEquals(-7, (int) packed);
    }

    @Property
    void packColumnXZ_roundTripsEveryCoordinatePair(@ForAll int x, @ForAll int z) {
        long packed = NuclearReactorHelper.packColumnXZ(x, z);
        assertEquals(x, (int) (packed >> 32));
        assertEquals(z, (int) packed);
    }

    @Property
    void normalizeFissionDiameter_alwaysProducesOddValueInRange(@ForAll @IntRange(min = -100, max = 100) int raw) {
        int normalized = NuclearReactorHelper.normalizeFissionDiameter(raw);
        assertTrue(normalized >= NuclearReactorHelper.MIN_REACTOR_DIAMETER);
        assertTrue(normalized <= NuclearReactorHelper.MAX_REACTOR_DIAMETER);
        assertEquals(1, normalized & 1);
    }
}
