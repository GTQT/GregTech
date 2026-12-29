package gregtech.common.mui.monitor;

import net.minecraft.network.PacketBuffer;

import static gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor.MAX_HEIGHT;
import static gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor.MAX_WIDTH;
import static gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor.MIN_HEIGHT;
import static gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor.MIN_WIDTH;

final class CentralMonitorGrid {

    static final int VIEW_WIDTH = 160;
    static final int VIEW_HEIGHT = 99;
    private final boolean[] occupied = new boolean[MAX_WIDTH * MAX_HEIGHT];
    private final int[] colors = new int[MAX_WIDTH * MAX_HEIGHT];
    private int width;
    private int height;
    private boolean active;
    private long generation;

    private static boolean valid(int width, int height) {
        return width >= MIN_WIDTH && width <= MAX_WIDTH && height >= MIN_HEIGHT && height <= MAX_HEIGHT;
    }

    boolean resize(int width, int height, boolean active, long generation) {
        if (!valid(width, height)) {
            width = height = 0;
            active = false;
        }
        boolean changed = this.width != width || this.height != height || this.active != active ||
                this.generation != generation;
        this.width = width;
        this.height = height;
        this.active = active;
        this.generation = generation;
        return changed;
    }

    boolean set(int index, boolean present, int color) {
        if (occupied[index] == present && colors[index] == color) return false;
        occupied[index] = present;
        colors[index] = color;
        return true;
    }

    boolean active() {
        return active;
    }

    int size() {
        return width * height;
    }

    int column(int index) {
        return index % width;
    }

    int row(int index) {
        return index / width;
    }

    int cellSize() {
        return size() == 0 ? 0 : Math.min(28, Math.min(VIEW_WIDTH / width, VIEW_HEIGHT / height));
    }

    int left() {
        return (VIEW_WIDTH - cellSize() * width) / 2;
    }

    int top() {
        return (VIEW_HEIGHT - cellSize() * height) / 2;
    }

    int cellAt(int mouseX, int mouseY) {
        int x = mouseX - left();
        int y = mouseY - top();
        int size = cellSize();
        if (!active || x < 0 || y < 0 || x >= width * size || y >= height * size) return -1;
        return y / size * width + x / size;
    }

    boolean occupied(int index) {
        return index >= 0 && index < size() && occupied[index];
    }

    int color(int index) {
        return colors[index];
    }

    long generation() {
        return generation;
    }

    boolean accepts(int index, long requestedGeneration, int currentWidth, int currentHeight) {
        return active && generation == requestedGeneration && width == currentWidth && height == currentHeight &&
                occupied(index);
    }

    static <T> T cell(T[][] screens, int x, int y) {
        if (screens == null || x < 0 || x >= screens.length || screens[x] == null ||
                y < 0 || y >= screens[x].length) return null;
        return screens[x][y];
    }

    void write(PacketBuffer packet) {
        packet.writeLong(generation);
        packet.writeBoolean(active);
        packet.writeByte(width);
        packet.writeByte(height);
        for (int i = 0; i < size(); i++) {
            packet.writeBoolean(occupied[i]);
            packet.writeInt(colors[i]);
        }
    }

    void read(PacketBuffer packet) {
        if (packet.readableBytes() < 11) return;
        long generation = packet.readLong();
        boolean active = packet.readBoolean();
        int width = packet.readUnsignedByte();
        int height = packet.readUnsignedByte();
        if (!valid(width, height) && (active || width != 0 || height != 0)) return;
        if (packet.readableBytes() != width * height * 5) return;
        resize(width, height, active, generation);
        for (int i = 0; i < size(); i++) set(i, packet.readBoolean(), packet.readInt());
    }
}
