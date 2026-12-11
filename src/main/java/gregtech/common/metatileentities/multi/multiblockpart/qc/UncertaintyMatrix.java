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
}
