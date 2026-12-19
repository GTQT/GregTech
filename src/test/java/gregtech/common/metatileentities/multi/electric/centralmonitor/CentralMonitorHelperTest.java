package gregtech.common.metatileentities.multi.electric.centralmonitor;

import net.minecraft.util.EnumFacing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CentralMonitorHelperTest {

    @Test
    void computeScreenXCoversAllFacingsAndSpins() {
        EnumFacing[] spins = EnumFacing.VALUES;
        for (EnumFacing front : EnumFacing.VALUES) {
            for (EnumFacing spin : spins) {
                int actual = CentralMonitorHelper.computeScreenX(front, spin, 10, 20, 30, 13, 22, 34);
                int expected;
                if (front.getAxis() == EnumFacing.Axis.Y) {
                    expected = spin.getAxis() == EnumFacing.Axis.X ? 3 : 2;
                } else if (front.getAxis() == EnumFacing.Axis.X) {
                    expected = spin.getAxis() == EnumFacing.Axis.Z ? 3 : 1;
                } else {
                    expected = spin.getAxis() == EnumFacing.Axis.Z ? 2 : 1;
                }
                assertEquals(expected, actual, front + "/" + spin);
            }
        }
    }

    @Test
    void computeScreenYCoversVerticalFacingsAndSpins() {
        EnumFacing[] verticalFronts = { EnumFacing.UP, EnumFacing.DOWN };
        EnumFacing[] spins = {
                EnumFacing.EAST, EnumFacing.WEST, EnumFacing.SOUTH,
                EnumFacing.NORTH, EnumFacing.UP, EnumFacing.DOWN
        };
        int[] expected = { 1, 3, 0, 2, 1, 1 };
        for (EnumFacing front : verticalFronts) {
            for (int i = 0; i < spins.length; i++) {
                int actual = CentralMonitorHelper.computeScreenY(front, spins[i], 6, 10, 20, 30, 13, 22, 34);
                assertEquals(expected[i], actual, front + "/" + spins[i]);
            }
        }
    }

    @Test
    void computeScreenYCoversXAxisFacingsAndSpins() {
        EnumFacing[] spins = {
                EnumFacing.SOUTH, EnumFacing.NORTH, EnumFacing.EAST,
                EnumFacing.WEST, EnumFacing.UP, EnumFacing.DOWN
        };
        int[] eastExpected = { 4, 2, 2, 0, 1, 1 };
        int[] westExpected = { 4, 2, 0, 2, 1, 1 };
        for (int i = 0; i < spins.length; i++) {
            assertEquals(eastExpected[i],
                    CentralMonitorHelper.computeScreenY(EnumFacing.EAST, spins[i], 6, 10, 20, 30, 13, 22, 34),
                    "EAST/" + spins[i]);
            assertEquals(westExpected[i],
                    CentralMonitorHelper.computeScreenY(EnumFacing.WEST, spins[i], 6, 10, 20, 30, 13, 22, 34),
                    "WEST/" + spins[i]);
        }
    }

    @Test
    void computeScreenYCoversZAxisFacingsAndSpins() {
        EnumFacing[] spins = {
                EnumFacing.SOUTH, EnumFacing.NORTH, EnumFacing.EAST,
                EnumFacing.WEST, EnumFacing.UP, EnumFacing.DOWN
        };
        int[] northExpected = { 4, 2, 3, 1, 2, 2 };
        int[] southExpected = { 4, 2, 1, 3, 2, 2 };
        for (int i = 0; i < spins.length; i++) {
            assertEquals(northExpected[i],
                    CentralMonitorHelper.computeScreenY(EnumFacing.NORTH, spins[i], 6, 10, 20, 30, 13, 22, 34),
                    "NORTH/" + spins[i]);
            assertEquals(southExpected[i],
                    CentralMonitorHelper.computeScreenY(EnumFacing.SOUTH, spins[i], 6, 10, 20, 30, 13, 22, 34),
                    "SOUTH/" + spins[i]);
        }
    }

    @Test
    void computeHitLocalCoordsCoversAllSixFacings() {
        EnumFacing[] sides = {
                EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH,
                EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST
        };
        double[] expectedX = { 0.8, 0.2, 0.8, 0.2, 0.7, 0.3 };
        double[] expectedY = { 0.7, 0.7, 0.6, 0.6, 0.6, 0.6 };
        for (int i = 0; i < sides.length; i++) {
            double[] actual = CentralMonitorHelper.computeHitLocalCoords(
                    sides[i], 10.2, 20.4, 30.7, 10, 20, 30);
            assertEquals(expectedX[i], actual[0], 1e-9, sides[i] + ".x");
            assertEquals(expectedY[i], actual[1], 1e-9, sides[i] + ".y");
        }
    }

    @Test
    void computeScaledHitXAndYHandleValidAndInvalidScales() {
        assertEquals(0.6, CentralMonitorHelper.computeScaledHitX(0.2, 1, 2.0f), 1e-9);
        assertEquals(0.6, CentralMonitorHelper.computeScaledHitY(0.4, 2, 4.0f), 1e-9);
        float[] invalidScales = { 0.0f, -0.0f, -1.5f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY };
        for (float scale : invalidScales) {
            assertTrue(Double.isNaN(CentralMonitorHelper.computeScaledHitX(0.5, 0, scale)));
            assertTrue(Double.isNaN(CentralMonitorHelper.computeScaledHitY(0.5, 0, scale)));
        }
        assertEquals(0.125, CentralMonitorHelper.computeScaledHitX(0.0, 1, 8.0f), 1e-9);
        assertEquals(0.125, CentralMonitorHelper.computeScaledHitY(1.0, 0, 8.0f), 1e-9);
    }

    @Test
    void isScreenCoordInBoundsChecksExactEdges() {
        assertTrue(CentralMonitorHelper.isScreenCoordInBounds(0, 0, 3, 4));
        assertTrue(CentralMonitorHelper.isScreenCoordInBounds(2, 3, 3, 4));
        assertFalse(CentralMonitorHelper.isScreenCoordInBounds(-1, 0, 3, 4));
        assertFalse(CentralMonitorHelper.isScreenCoordInBounds(3, 0, 3, 4));
        assertFalse(CentralMonitorHelper.isScreenCoordInBounds(0, -1, 3, 4));
        assertFalse(CentralMonitorHelper.isScreenCoordInBounds(0, 4, 3, 4));
        assertFalse(CentralMonitorHelper.isScreenCoordInBounds(0, 0, 0, 4));
        assertFalse(CentralMonitorHelper.isScreenCoordInBounds(0, 0, 3, 0));
        assertFalse(CentralMonitorHelper.isScreenCoordInBounds(0, 0, -1, 4));
        assertFalse(CentralMonitorHelper.isScreenCoordInBounds(0, 0, 3, -1));
    }

    @Test
    void isWithinNormalizedBoundsChecksExactEdges() {
        assertTrue(CentralMonitorHelper.isWithinNormalizedBounds(0.0, 0.0));
        assertTrue(CentralMonitorHelper.isWithinNormalizedBounds(1.0, 1.0));
        assertTrue(CentralMonitorHelper.isWithinNormalizedBounds(0.5, 0.25));
        assertFalse(CentralMonitorHelper.isWithinNormalizedBounds(-1e-6, 0.5));
        assertFalse(CentralMonitorHelper.isWithinNormalizedBounds(1.0 + 1e-6, 0.5));
        assertFalse(CentralMonitorHelper.isWithinNormalizedBounds(0.5, -1e-6));
        assertFalse(CentralMonitorHelper.isWithinNormalizedBounds(0.5, 1.0 + 1e-6));
        assertFalse(CentralMonitorHelper.isWithinNormalizedBounds(Double.NaN, 0.5));
        assertFalse(CentralMonitorHelper.isWithinNormalizedBounds(0.5, Double.NaN));
    }

    @Test
    void resolveSneakSlotDeltaChecksButtonsAndStrictBoundaries() {
        assertEquals(-1, CentralMonitorHelper.resolveSneakSlotDelta(2.5 / 16.0, 2.5 / 16.0));
        assertEquals(1, CentralMonitorHelper.resolveSneakSlotDelta(13.5 / 16.0, 2.5 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(8.0 / 16.0, 2.5 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(1.0 / 16.0, 2.5 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(4.0 / 16.0, 2.5 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(12.0 / 16.0, 2.5 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(15.0 / 16.0, 2.5 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(2.5 / 16.0, 1.0 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(2.5 / 16.0, 4.0 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(0.5 / 16.0, 2.5 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(15.5 / 16.0, 2.5 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(13.5 / 16.0, 0.5 / 16.0));
        assertEquals(0, CentralMonitorHelper.resolveSneakSlotDelta(13.5 / 16.0, 4.5 / 16.0));
    }
}
