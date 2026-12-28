package gregtech.common.mui.prospector;

public final class ProspectorGrid {

    public static final int VIEWPORT = 176;

    public final int originChunkX;
    public final int originChunkZ;
    public final int blockX;
    public final int blockZ;
    public final int side;
    public final int pixels;
    private final int firstX;
    private final int firstZ;

    public ProspectorGrid(int radius, double x, double z) {
        blockX = (int) Math.floor(x);
        blockZ = (int) Math.floor(z);
        originChunkX = blockX >> 4;
        originChunkZ = blockZ >> 4;
        firstX = originChunkX - radius;
        firstZ = originChunkZ - radius;
        side = 2 * radius + 1;
        pixels = side * 16;
    }

    public int chunkX(int index) {
        return firstX + index % side;
    }

    public int chunkZ(int index) {
        return firstZ + index / side;
    }

    public int pixelX(int x) {
        return x - firstX * 16;
    }

    public int pixelZ(int z) {
        return z - firstZ * 16;
    }

    public int index(int chunkX, int chunkZ) {
        int column = chunkX - firstX;
        int row = chunkZ - firstZ;
        if (column < 0 || column >= side || row < 0 || row >= side) return -1;
        return row * side + column;
    }

    public int pixelAt(int local) {
        return local < 0 || local >= VIEWPORT ? -1 : local * pixels / VIEWPORT;
    }

    public int indexAt(int mouseX, int mouseY) {
        int x = pixelAt(mouseX);
        int z = pixelAt(mouseY);
        return x < 0 || z < 0 ? -1 : z / 16 * side + x / 16;
    }
}
