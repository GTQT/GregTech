package gregtech.integration.xaero;

import gregtech.integration.xaero.ColorUtility.WhitePoint;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.awt.Color;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColorUtilityTest {

    @Test
    void blackAndWhiteMapToExpectedLabAnchorsUnderD65() {
        double[] blackLab = ColorUtility.getLab(Color.BLACK, WhitePoint.D65);
        double[] whiteLab = ColorUtility.getLab(Color.WHITE, WhitePoint.D65);

        assertArrayEquals(new double[] { 0.0, 0.0, 0.0 }, blackLab, 1e-6);
        assertEquals(100.0, whiteLab[0], 0.05);
        assertEquals(0.0, whiteLab[1], 0.05);
        assertEquals(0.0, whiteLab[2], 0.05);
    }

    @Test
    void defaultGetLabUsesIlluminantCAndCoversAllWhitePoints() {
        Color sample = new Color(120, 60, 200);
        double[] defaultLab = ColorUtility.getLab(sample);
        double[] cLab = ColorUtility.getLab(sample, WhitePoint.C);

        assertArrayEquals(cLab, defaultLab, 1e-12);
        for (WhitePoint wp : WhitePoint.values()) {
            double[] lab = ColorUtility.getLab(sample, wp);
            assertEquals(3, lab.length);
            assertTrue(Double.isFinite(lab[0]) && Double.isFinite(lab[1]) && Double.isFinite(lab[2]));
        }
    }

    @Test
    void rgbToXyzExercisesLinearAndGammaBranchesAroundThreshold() {
        double[] linearXyz = ColorUtility.RGBtoXYZ(new double[] { 0.04045, 0.02, 0.01 });
        double[] gammaXyz = ColorUtility.RGBtoXYZ(new double[] { 0.5, 0.25, 0.75 });
        double rLin = (0.04045 / 12.92) * 100.0;
        double gLin = (0.02 / 12.92) * 100.0;
        double bLin = (0.01 / 12.92) * 100.0;

        assertEquals(rLin * 0.4124 + gLin * 0.3576 + bLin * 0.1805, linearXyz[0], 1e-9);
        assertEquals(rLin * 0.2126 + gLin * 0.7152 + bLin * 0.0722, linearXyz[1], 1e-9);
        assertEquals(rLin * 0.0193 + gLin * 0.1192 + bLin * 0.9505, linearXyz[2], 1e-9);
        assertTrue(gammaXyz[0] > linearXyz[0] && gammaXyz[1] > linearXyz[1] && gammaXyz[2] > linearXyz[2]);
    }

    @Test
    void xyzToLabExercisesBothLinearAndCubeRootBranches() {
        double[] lowLab = ColorUtility.XYZtoLAB(new double[] { 0.5, 0.5, 0.5 }, WhitePoint.D65);
        double[] highLab = ColorUtility.XYZtoLAB(new double[] { 50.0, 50.0, 50.0 }, WhitePoint.D65);
        double expectedY = 7.787 * (0.5 / 100.0) + (16.0 / 116.0);

        assertEquals(116.0 * expectedY - 16.0, lowLab[0], 1e-9);
        assertEquals(116.0 * Math.cbrt(0.5) - 16.0, highLab[0], 1e-6);
        assertTrue(highLab[0] > lowLab[0]);
    }

    @Test
    void primaryColorsProduceDistinctSignedChromaticityCoordinates() {
        double[] red = ColorUtility.getLab(Color.RED, WhitePoint.D65);
        double[] green = ColorUtility.getLab(Color.GREEN, WhitePoint.D65);
        double[] blue = ColorUtility.getLab(Color.BLUE, WhitePoint.D65);

        assertTrue(red[1] > 50.0 && red[2] > 50.0);
        assertTrue(green[1] < -50.0 && green[2] > 50.0);
        assertTrue(blue[1] > 50.0 && blue[2] < -80.0);
    }

    @Property
    void arbitraryRgbAlwaysProducesFiniteLightnessInValidRange(@ForAll @IntRange(min = 0, max = 255) int r,
                                                               @ForAll @IntRange(min = 0, max = 255) int g,
                                                               @ForAll @IntRange(min = 0, max = 255) int b) {
        double[] lab = ColorUtility.getLab(new Color(r, g, b), WhitePoint.D65);

        assertEquals(3, lab.length);
        assertTrue(lab[0] >= -1e-6 && lab[0] <= 100.1);
        assertTrue(Double.isFinite(lab[1]) && Double.isFinite(lab[2]));
    }
}
