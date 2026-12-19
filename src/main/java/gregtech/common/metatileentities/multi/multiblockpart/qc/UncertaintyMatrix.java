package gregtech.common.metatileentities.multi.multiblockpart.qc;

final class UncertaintyMatrix {

    private UncertaintyMatrix() {}

    static boolean validClick(int size, int selected, int index) {
        return index >= 0 && index < size && selected >= -1 && selected < size;
    }

    static byte normalizeSelection(int size, byte selected) {
        return selected < -1 || selected >= size ? (byte) -1 : selected;
    }

    static byte click(short[] cells, byte selected, int index) {
        if (selected == -1) return (byte) index;
        short previous = cells[selected];
        cells[selected] = cells[index];
        cells[index] = previous;
        return -1;
    }

    static boolean balanceCheck(short... masses) {
        int inequality = 0;
        for (int i = 0; i < masses.length >> 1; i++) {
            inequality += Math.abs(masses[i] - masses[masses.length - i - 1]);
        }
        return inequality < masses.length * 2;
    }

    static byte computeStatus(byte mode, short[] matrix) {
        int result = 0;
        switch (mode) {
            case 1:
                result = balanceCheck(matrix) ? 0 : 1;
                break;
            case 2:
                result += balanceCheck(
                        matrix[0], matrix[4], matrix[1], matrix[5],
                        matrix[2], matrix[6], matrix[3], matrix[7]) ? 0 : 1;
                result += balanceCheck(
                        matrix[8], matrix[12], matrix[9], matrix[13],
                        matrix[10], matrix[14], matrix[11], matrix[15]) ? 0 : 2;
                break;
            case 3:
                result += balanceCheck(
                        matrix[0], matrix[4], matrix[8], matrix[12],
                        matrix[1], matrix[5], matrix[9], matrix[13]) ? 0 : 1;
                result += balanceCheck(
                        matrix[0], matrix[4], matrix[1], matrix[5],
                        matrix[2], matrix[6], matrix[3], matrix[7]) ? 0 : 2;
                result += balanceCheck(
                        matrix[8], matrix[12], matrix[9], matrix[13],
                        matrix[10], matrix[14], matrix[11], matrix[15]) ? 0 : 4;
                result += balanceCheck(
                        matrix[2], matrix[6], matrix[10], matrix[14],
                        matrix[3], matrix[7], matrix[11], matrix[15]) ? 0 : 8;
                break;
            case 4:
                result += balanceCheck(matrix[0], matrix[4], matrix[1], matrix[5]) ? 0 : 1;
                result += balanceCheck(matrix[8], matrix[12], matrix[9], matrix[13]) ? 0 : 2;
                result += balanceCheck(matrix[2], matrix[6], matrix[3], matrix[7]) ? 0 : 4;
                result += balanceCheck(matrix[10], matrix[14], matrix[11], matrix[15]) ? 0 : 8;
                break;
            case 5:
                result += balanceCheck(matrix[0], matrix[4], matrix[1], matrix[5]) ? 0 : 1;
                result += balanceCheck(matrix[8], matrix[12], matrix[9], matrix[13]) ? 0 : 2;
                result += balanceCheck(matrix) ? 0 : 4;
                result += balanceCheck(matrix[2], matrix[6], matrix[3], matrix[7]) ? 0 : 8;
                result += balanceCheck(matrix[10], matrix[14], matrix[11], matrix[15]) ? 0 : 16;
                break;
            default:
                break;
        }
        return (byte) result;
    }

    static byte normalizeMode(int newMode) {
        return newMode < 1 || newMode > 5 ? 0 : (byte) newMode;
    }

    static int focalPointBit(int mode, int index) {
        switch (mode) {
            case 1:
                return index == 4 ? 1 : 0;
            case 2:
                if (index == 3) return 1;
                return index == 5 ? 2 : 0;
            case 3:
                if (index == 1) return 1;
                if (index == 3) return 2;
                if (index == 5) return 4;
                return index == 7 ? 8 : 0;
            case 4:
                if (index == 0) return 1;
                if (index == 2) return 2;
                if (index == 6) return 4;
                return index == 8 ? 8 : 0;
            case 5:
                if (index == 0) return 1;
                if (index == 2) return 2;
                if (index == 4) return 4;
                if (index == 6) return 8;
                return index == 8 ? 16 : 0;
            default:
                return 0;
        }
    }

    static float cellDotBrightness(int value, int maxValue) {
        if (maxValue <= 0 || value <= 0) {
            return 0f;
        }
        return Math.min(1f, value / (float) maxValue);
    }
}
