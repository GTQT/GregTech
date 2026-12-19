package gregtech.api.wireless;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessHudChartAndColorTest {

    @Test
    void argbOpaqueForcesFullAlphaAndChannelAccessorsMaskBytes() {
        int color = 0x12345678;
        assertEquals(0x12, WirelessHudMath.alpha(color));
        assertEquals(0x34, WirelessHudMath.red(color));
        assertEquals(0x56, WirelessHudMath.green(color));
        assertEquals(0x78, WirelessHudMath.blue(color));

        int packed = WirelessHudMath.argbOpaque(0x11, 0x22, 0x33);
        assertEquals(0xFF112233, packed);
        assertEquals(0xFF, WirelessHudMath.alpha(packed));
        assertEquals(0xFF050A0F, WirelessHudMath.argbOpaque(0x105, 0x20A, 0x30F));
    }

    @Test
    void gradientChannelInterpolatesAndClampsToByteRange() {
        assertEquals(100, WirelessHudMath.gradientChannel(0.0, 100, 80, 0.5));
        assertEquals(100, WirelessHudMath.gradientChannel(3.0, 100, 80, 0.0));
        assertEquals(140, WirelessHudMath.gradientChannel(1.0, 100, 80, 0.5));
        assertEquals(180, WirelessHudMath.gradientChannel(4.0, 100, 80, 0.5));
        assertEquals(255, WirelessHudMath.gradientChannel(2.0, 200, 100, 1.0));
        assertEquals(0, WirelessHudMath.gradientChannel(2.0, 50, -100, 1.0));
    }

    @Test
    void computeGradientReturnsOpaqueEndpointsWithThreeQuarterRightRatio() {
        int leftTarget = WirelessHudMath.argbOpaque(200, 20, 0);
        int rightBase = WirelessHudMath.argbOpaque(100, 100, 200);

        int[] zero = WirelessHudMath.computeGradient(0.0, 2.0, leftTarget, rightBase);
        assertEquals(rightBase, zero[0]);
        assertEquals(rightBase, zero[1]);

        int[] half = WirelessHudMath.computeGradient(1.0, 1.0, leftTarget, rightBase);
        assertEquals(leftTarget, half[0]);
        assertEquals(WirelessHudMath.argbOpaque(175, 40, 50), half[1]);
        assertEquals(0xFF, WirelessHudMath.alpha(half[0]));
        assertEquals(0xFF, WirelessHudMath.alpha(half[1]));
    }

    @Test
    void trendAndThroughputColorsSelectExpectedPaletteEntries() {
        int good = 0xFF55FF55;
        int bad = 0xFFFF5555;
        int ok = 0xFFAAAAAA;

        assertEquals(bad, WirelessHudMath.trendColor(-1, good, bad, ok));
        assertEquals(ok, WirelessHudMath.trendColor(0, good, bad, ok));
        assertEquals(good, WirelessHudMath.trendColor(1, good, bad, ok));

        assertEquals(good, WirelessHudMath.throughputColor("+1 KEU/s", good, bad, ok));
        assertEquals(bad, WirelessHudMath.throughputColor("-1 KEU/s", good, bad, ok));
        assertEquals(ok, WirelessHudMath.throughputColor("0 EU/s", good, bad, ok));
        assertEquals(ok, WirelessHudMath.throughputColor("", good, bad, ok));
    }

    @Test
    void utilizationColorChecksMaxAndHalfAndEightyPercentThresholds() {
        int good = 1;
        int warn = 2;
        int bad = 3;
        int ok = 4;

        assertEquals(ok, WirelessHudMath.utilizationColor(10, 0, good, warn, bad, ok));
        assertEquals(ok, WirelessHudMath.utilizationColor(10, -5, good, warn, bad, ok));
        assertEquals(good, WirelessHudMath.utilizationColor(50, 100, good, warn, bad, ok));
        assertEquals(warn, WirelessHudMath.utilizationColor(51, 100, good, warn, bad, ok));
        assertEquals(warn, WirelessHudMath.utilizationColor(80, 100, good, warn, bad, ok));
        assertEquals(bad, WirelessHudMath.utilizationColor(81, 100, good, warn, bad, ok));
    }

    @Test
    void adjustChartBoundsFloorsPositiveEnergyMinOnlyWhenStoredOnly() {
        BigInteger[] floored = WirelessHudMath.adjustEnergyChartBounds(
                BigInteger.valueOf(250), BigInteger.valueOf(900), true);
        assertEquals(BigInteger.valueOf(100), floored[0]);
        assertEquals(BigInteger.valueOf(900), floored[1]);

        BigInteger[] exactPow = WirelessHudMath.adjustEnergyChartBounds(
                BigInteger.valueOf(1000), BigInteger.valueOf(2000), true);
        assertEquals(BigInteger.valueOf(1000), exactPow[0]);

        BigInteger[] keptZero = WirelessHudMath.adjustEnergyChartBounds(BigInteger.ZERO, BigInteger.TEN, true);
        assertEquals(BigInteger.ZERO, keptZero[0]);
        BigInteger[] multiLine = WirelessHudMath.adjustEnergyChartBounds(
                BigInteger.valueOf(250), BigInteger.valueOf(900), false);
        assertEquals(BigInteger.valueOf(250), multiLine[0]);

        assertEquals(0, WirelessHudMath.adjustComputationChartBounds(40, 40)[0]);
        assertEquals(40, WirelessHudMath.adjustComputationChartBounds(40, 40)[1]);
        assertEquals(10, WirelessHudMath.adjustComputationChartBounds(10, 40)[0]);
    }

    @Test
    void pointYBigIntegerHandlesFlatInvertedClampedAndProportionalValues() {
        BigInteger min = BigInteger.valueOf(100);
        BigInteger max = BigInteger.valueOf(300);

        assertEquals(60.0, WirelessHudMath.pointY(20, 100, max, max, max), 1e-9);
        assertEquals(60.0, WirelessHudMath.pointY(20, 100, max, min, min), 1e-9);
        assertEquals(100.0, WirelessHudMath.pointY(20, 100, min, max, BigInteger.ZERO), 1e-9);
        assertEquals(100.0, WirelessHudMath.pointY(20, 100, min, max, min), 1e-9);
        assertEquals(60.0, WirelessHudMath.pointY(20, 100, min, max, BigInteger.valueOf(200)), 1e-9);
        assertEquals(20.0, WirelessHudMath.pointY(20, 100, min, max, max), 1e-9);
        assertEquals(20.0, WirelessHudMath.pointY(20, 100, min, max, BigInteger.valueOf(999)), 1e-9);
    }

    @Test
    void pointYIntHandlesFlatInvertedClampedAndExtremeRangeWithoutOverflow() {
        assertEquals(60.0, WirelessHudMath.pointY(20, 100, 50, 50, 50), 1e-9);
        assertEquals(60.0, WirelessHudMath.pointY(20, 100, 80, 50, 60), 1e-9);
        assertEquals(100.0, WirelessHudMath.pointY(20, 100, 10, 50, -5), 1e-9);
        assertEquals(20.0, WirelessHudMath.pointY(20, 100, 10, 50, 99), 1e-9);
        assertEquals(60.0, WirelessHudMath.pointY(20, 100, 10, 50, 30), 1e-9);

        double midpoint = WirelessHudMath.pointY(0, 100, Integer.MIN_VALUE, Integer.MAX_VALUE, 0);
        assertTrue(Double.isFinite(midpoint));
        assertEquals(50.0, midpoint, 1e-6);
    }

    @Test
    void energyHudContentHeightMatchesEveryOptionalSectionToggle() {
        assertEquals(31, WirelessHudMath.energyHudContentHeight(false, false, false, false, 40));
        assertEquals(41, WirelessHudMath.energyHudContentHeight(false, true, false, false, 40));
        assertEquals(43, WirelessHudMath.energyHudContentHeight(true, false, false, false, 40));
        assertEquals(45, WirelessHudMath.energyHudContentHeight(false, false, true, false, 40));
        assertEquals(73, WirelessHudMath.energyHudContentHeight(false, false, false, true, 40));
        assertEquals(109, WirelessHudMath.energyHudContentHeight(true, true, true, true, 40));
    }
}
