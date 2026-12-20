package gregtech.api.util;

import gregtech.api.GTValues;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.awt.geom.Rectangle2D;
import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTUtilityMathPropertyTest {

    @Property
    void multiplySaturatedMatchesClampedBigInteger(@ForAll long a, @ForAll long b) {
        BigInteger exact = BigInteger.valueOf(a).multiply(BigInteger.valueOf(b));
        BigInteger max = BigInteger.valueOf(Long.MAX_VALUE);
        BigInteger min = BigInteger.valueOf(Long.MIN_VALUE);
        long expected = exact.compareTo(max) > 0 ? Long.MAX_VALUE
                : exact.compareTo(min) < 0 ? Long.MIN_VALUE : exact.longValue();
        assertEquals(expected, GTUtilityMath.multiplySaturated(a, b));
    }

    @Property
    void multiplySaturatedIntsMatchesClampedLong(@ForAll int a, @ForAll int b) {
        long product = (long) a * b;
        int expected = product > Integer.MAX_VALUE ? Integer.MAX_VALUE
                : product < Integer.MIN_VALUE ? Integer.MIN_VALUE : (int) product;
        assertEquals(expected, GTUtilityMath.multiplySaturated(a, b));
    }

    @Property
    void voltageTiersAreMonotonic(@ForAll @LongRange(min = 0, max = Long.MAX_VALUE - 1) long low,
                                  @ForAll @LongRange(min = 0, max = 1_000_000) long delta) {
        long high = low > Long.MAX_VALUE - delta ? Long.MAX_VALUE : low + delta;
        assertTrue(GTUtilityMath.getTierByVoltage(low) <= GTUtilityMath.getTierByVoltage(high));
        assertTrue(GTUtilityMath.getOCTierByVoltage(low) <= GTUtilityMath.getOCTierByVoltage(high));
        assertTrue(GTUtilityMath.getFloorTierByVoltage(low) <= GTUtilityMath.getFloorTierByVoltage(high));
        assertEquals(GTUtilityMath.getTierByVoltage(low) + 1, GTUtilityMath.getExplosionPower(low));
    }

    @Property
    void clColorPackingRoundTrips24BitRgb(@ForAll @IntRange(min = 0, max = 0xFFFFFF) int rgb,
                                          @ForAll @IntRange(min = 0, max = 255) int alpha) {
        int packed = GTUtilityMath.convertRGBtoRGBA_CL(rgb, alpha);
        assertEquals(rgb, GTUtilityMath.convertOpaqueRGBA_CLtoRGB(packed));
        assertEquals(alpha, packed & 0xFF);
        int argb = GTUtilityMath.convertRGBtoARGB(rgb, alpha);
        assertEquals((alpha << 24) | rgb, argb);
    }

    @Property
    void rectanglesCollideIsSymmetric(@ForAll @IntRange(min = -100, max = 100) int x1,
                                      @ForAll @IntRange(min = -100, max = 100) int y1,
                                      @ForAll @IntRange(min = 0, max = 50) int w1,
                                      @ForAll @IntRange(min = 0, max = 50) int h1,
                                      @ForAll @IntRange(min = -100, max = 100) int x2,
                                      @ForAll @IntRange(min = -100, max = 100) int y2,
                                      @ForAll @IntRange(min = 0, max = 50) int w2,
                                      @ForAll @IntRange(min = 0, max = 50) int h2) {
        Rectangle2D a = new Rectangle2D.Double(x1, y1, w1, h1);
        Rectangle2D b = new Rectangle2D.Double(x2, y2, w2, h2);
        assertEquals(GTUtilityMath.rectanglesCollide(a, b), GTUtilityMath.rectanglesCollide(b, a));
        assertTrue(GTUtilityMath.rectanglesCollide(a, a));
    }

    @Property
    void generatorTankSizesNeverGoNegative(@ForAll @IntRange(min = -5, max = 30) int tier) {
        assertTrue(GTUtilityMath.defaultTankSize(tier) >= 8000);
        assertTrue(GTUtilityMath.hvCappedTankSize(tier) >= 8000);
        assertTrue(GTUtilityMath.largeTankSize(tier) >= 32000);
        assertTrue(GTUtilityMath.steamGeneratorTankSize(tier) >= 16000);
        assertTrue(GTUtilityMath.genericGeneratorTankSize(tier) >= 4000);
        assertEquals(GTUtilityMath.getFloorTierByVoltage(GTValues.V[GTValues.LV]), GTValues.LV);
    }
}
