package gregtech.common.metatileentities.multi.multiblockpart.qc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UncertaintyMatrixBalanceTest {

    private static short[] matrixWith(int... indexValuePairs) {
        short[] matrix = new short[16];
        for (int i = 0; i < indexValuePairs.length; i += 2) {
            matrix[indexValuePairs[i]] = (short) indexValuePairs[i + 1];
        }
        return matrix;
    }

    @Test
    void balanceCheckEnforcesStrictThresholdAcrossLengthsAndSigns() {
        assertFalse(UncertaintyMatrix.balanceCheck());
        assertTrue(UncertaintyMatrix.balanceCheck((short) 5));
        assertTrue(UncertaintyMatrix.balanceCheck((short) 10, (short) 7));
        assertFalse(UncertaintyMatrix.balanceCheck((short) 10, (short) 6));
        assertTrue(UncertaintyMatrix.balanceCheck((short) 0, (short) 3, (short) 0, (short) 4));
        assertFalse(UncertaintyMatrix.balanceCheck((short) 0, (short) 4, (short) 0, (short) 4));
        assertTrue(UncertaintyMatrix.balanceCheck((short) 4, (short) 0, (short) 3, (short) 0));
        assertFalse(UncertaintyMatrix.balanceCheck((short) 4, (short) 0, (short) 4, (short) 0));
        assertTrue(UncertaintyMatrix.balanceCheck((short) -4, (short) 0, (short) 0, (short) 3));
        assertFalse(UncertaintyMatrix.balanceCheck((short) -4, (short) 0, (short) 0, (short) 4));
        assertTrue(UncertaintyMatrix.balanceCheck((short) 10, (short) 0, (short) 0, (short) 10));
        assertTrue(UncertaintyMatrix.balanceCheck((short) 0, (short) 0, (short) 0, (short) 0,
                (short) 0, (short) 0, (short) 0, (short) 15));
        assertFalse(UncertaintyMatrix.balanceCheck((short) 0, (short) 0, (short) 0, (short) 0,
                (short) 0, (short) 0, (short) 0, (short) 16));
    }

    @Test
    void computeStatusHandlesInvalidModesAndModeOneBoundary() {
        short[] zeros = new short[16];
        short[] mode1Pass = { 4, 4, 4, 4, 4, 4, 4, 3, 0, 0, 0, 0, 0, 0, 0, 0 };
        short[] mode1Fail = { 4, 4, 4, 4, 4, 4, 4, 4, 0, 0, 0, 0, 0, 0, 0, 0 };
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus(Byte.MIN_VALUE, mode1Fail));
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) -1, mode1Fail));
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 0, mode1Fail));
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 6, mode1Fail));
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus(Byte.MAX_VALUE, mode1Fail));
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 1, zeros));
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 1, mode1Pass));
        assertEquals((byte) 1, UncertaintyMatrix.computeStatus((byte) 1, mode1Fail));
    }

    @Test
    void computeStatusModeTwoChecksExactSliceIndicesAndBits() {
        short[] symmetric = {
                0, 40, 60, 20, 20, 60, 40, 0,
                0, 40, 60, 20, 20, 60, 40, 0
        };
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 2, symmetric));
        assertEquals((byte) 1, UncertaintyMatrix.computeStatus((byte) 2, matrixWith(0, 16)));
        assertEquals((byte) 2, UncertaintyMatrix.computeStatus((byte) 2, matrixWith(8, 16)));
        assertEquals((byte) 3, UncertaintyMatrix.computeStatus((byte) 2, matrixWith(0, 16, 8, 16)));
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 2, matrixWith(4, 15)));
        assertEquals((byte) 1, UncertaintyMatrix.computeStatus((byte) 2, matrixWith(4, 16)));
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 2, matrixWith(12, 15)));
        assertEquals((byte) 2, UncertaintyMatrix.computeStatus((byte) 2, matrixWith(12, 16)));
    }

    @Test
    void computeStatusIsolatesEveryBitInModeThree() {
        short[] zeros = new short[16];
        short[] bit1 = matrixWith(4, 10, 12, 10);
        short[] bit2 = matrixWith(1, 9, 2, 9);
        short[] bit4 = matrixWith(13, 9, 14, 9);
        short[] bit8 = matrixWith(6, 10, 10, 10);
        short[] allBits = matrixWith(0, 16, 15, 16);
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 3, zeros));
        assertEquals((byte) 1, UncertaintyMatrix.computeStatus((byte) 3, bit1));
        assertEquals((byte) 2, UncertaintyMatrix.computeStatus((byte) 3, bit2));
        assertEquals((byte) 4, UncertaintyMatrix.computeStatus((byte) 3, bit4));
        assertEquals((byte) 8, UncertaintyMatrix.computeStatus((byte) 3, bit8));
        assertEquals((byte) 15, UncertaintyMatrix.computeStatus((byte) 3, allBits));
    }

    @Test
    void computeStatusIsolatesEveryBitInModeFour() {
        short[] zeros = new short[16];
        short[] nearEdge = matrixWith(0, 7);
        short[] bit1 = matrixWith(0, 8);
        short[] bit2 = matrixWith(8, 8);
        short[] bit4 = matrixWith(2, 8);
        short[] bit8 = matrixWith(10, 8);
        short[] allBits = matrixWith(0, 8, 8, 8, 2, 8, 10, 8);
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 4, zeros));
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 4, nearEdge));
        assertEquals((byte) 1, UncertaintyMatrix.computeStatus((byte) 4, bit1));
        assertEquals((byte) 2, UncertaintyMatrix.computeStatus((byte) 4, bit2));
        assertEquals((byte) 4, UncertaintyMatrix.computeStatus((byte) 4, bit4));
        assertEquals((byte) 8, UncertaintyMatrix.computeStatus((byte) 4, bit8));
        assertEquals((byte) 15, UncertaintyMatrix.computeStatus((byte) 4, allBits));
    }

    @Test
    void computeStatusIsolatesEveryBitInModeFive() {
        short[] zeros = new short[16];
        short[] bit1 = matrixWith(0, 4, 4, 4, 10, 4, 15, 4);
        short[] bit2 = matrixWith(8, 4, 12, 4, 2, 4, 7, 4);
        short[] bit4 = { 4, 4, 4, 4, 4, 4, 4, 4, 0, 0, 0, 0, 0, 0, 0, 0 };
        short[] bit8 = matrixWith(2, 4, 6, 4, 8, 4, 13, 4);
        short[] bit16 = matrixWith(10, 4, 14, 4, 0, 4, 5, 4);
        short[] allBits = matrixWith(0, 16, 8, 16, 2, 16, 10, 16);
        assertEquals((byte) 0, UncertaintyMatrix.computeStatus((byte) 5, zeros));
        assertEquals((byte) 1, UncertaintyMatrix.computeStatus((byte) 5, bit1));
        assertEquals((byte) 2, UncertaintyMatrix.computeStatus((byte) 5, bit2));
        assertEquals((byte) 4, UncertaintyMatrix.computeStatus((byte) 5, bit4));
        assertEquals((byte) 8, UncertaintyMatrix.computeStatus((byte) 5, bit8));
        assertEquals((byte) 16, UncertaintyMatrix.computeStatus((byte) 5, bit16));
        assertEquals((byte) 31, UncertaintyMatrix.computeStatus((byte) 5, allBits));
    }

    @Test
    void normalizeModeClampsOutOfRangeValuesToZero() {
        assertEquals((byte) 0, UncertaintyMatrix.normalizeMode(Integer.MIN_VALUE));
        assertEquals((byte) 0, UncertaintyMatrix.normalizeMode(-1));
        assertEquals((byte) 0, UncertaintyMatrix.normalizeMode(0));
        assertEquals((byte) 1, UncertaintyMatrix.normalizeMode(1));
        assertEquals((byte) 2, UncertaintyMatrix.normalizeMode(2));
        assertEquals((byte) 3, UncertaintyMatrix.normalizeMode(3));
        assertEquals((byte) 4, UncertaintyMatrix.normalizeMode(4));
        assertEquals((byte) 5, UncertaintyMatrix.normalizeMode(5));
        assertEquals((byte) 0, UncertaintyMatrix.normalizeMode(6));
        assertEquals((byte) 0, UncertaintyMatrix.normalizeMode(257));
        assertEquals((byte) 0, UncertaintyMatrix.normalizeMode(Integer.MAX_VALUE));
    }

    @Test
    void focalPointBitMatchesAllModesAndOutOfRangeIndices() {
        int[][] expected = {
                { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 },
                { 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0 },
                { 0, 0, 0, 0, 1, 0, 2, 0, 0, 0, 0 },
                { 0, 0, 1, 0, 2, 0, 4, 0, 8, 0, 0 },
                { 0, 1, 0, 2, 0, 0, 0, 4, 0, 8, 0 },
                { 0, 1, 0, 2, 0, 4, 0, 8, 0, 16, 0 },
                { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 }
        };
        for (int mode = 0; mode <= 6; mode++) {
            int[] actual = new int[11];
            for (int i = 0; i < actual.length; i++) {
                actual[i] = UncertaintyMatrix.focalPointBit(mode, i - 1);
            }
            assertArrayEquals(expected[mode], actual, "mode=" + mode);
        }
    }

    @Test
    void cellDotBrightnessClampsNegativeOverflowAndInvalidMax() {
        assertEquals(0f, UncertaintyMatrix.cellDotBrightness(0, 16), 0f);
        assertEquals(0f, UncertaintyMatrix.cellDotBrightness(-1, 16), 0f);
        assertEquals(1f / 16f, UncertaintyMatrix.cellDotBrightness(1, 16), 0f);
        assertEquals(0.5f, UncertaintyMatrix.cellDotBrightness(8, 16), 0f);
        assertEquals(1f, UncertaintyMatrix.cellDotBrightness(16, 16), 0f);
        assertEquals(1f, UncertaintyMatrix.cellDotBrightness(17, 16), 0f);
        assertEquals(0f, UncertaintyMatrix.cellDotBrightness(5, 0), 0f);
        assertEquals(0f, UncertaintyMatrix.cellDotBrightness(5, -4), 0f);
        assertEquals(0f, UncertaintyMatrix.cellDotBrightness(0, 0), 0f);
    }
}
