package gregtech.api.worldgen.generator;

import java.util.Random;

/** Grid calculations without {@link CachedGridEntry} initialization. */
public final class GridGenerationMath {

    private GridGenerationMath() {}

    public static long packChunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    /** Corner order is (0,0), (15,0), (0,15), (15,15). */
    public static int findOptimalCornerIndex(int gridX, int gridZ, int chunkX, int chunkZ,
                                             int gridSizeX, int gridSizeZ) {
        int gridCenterX = (gridX * gridSizeX + gridSizeX / 2) * 16 + 7;
        int gridCenterZ = (gridZ * gridSizeZ + gridSizeZ / 2) * 16 + 7;
        int chunkBaseX = chunkX * 16;
        int chunkBaseZ = chunkZ * 16;
        int bestIndex = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int index = 0; index < 4; index++) {
            int cornerX = (index & 1) == 0 ? 0 : 15;
            int cornerZ = (index & 2) == 0 ? 0 : 15;
            double diffX = (chunkBaseX + cornerX) - gridCenterX;
            double diffZ = (chunkBaseZ + cornerZ) - gridCenterZ;
            double distance = diffX * diffX + diffZ * diffZ;
            if (bestDistance > distance) {
                bestDistance = distance;
                bestIndex = index;
            }
        }
        return bestIndex;
    }

    public static long packBlockIndex(int localX, int worldY, int localZ, int minY, int index) {
        int xzValue = (localX & 0xFF) | ((localZ & 0xFF) << 8) | (((worldY - minY) & 0xFFFF) << 16);
        return (long) xzValue << 32 | index & 0xFFFFFFFFL;
    }

    public static int unpackLocalX(long blockIndex) {
        return (byte) (int) (blockIndex >> 32);
    }

    public static int unpackLocalZ(long blockIndex) {
        return (byte) ((int) (blockIndex >> 32) >> 8);
    }

    public static int unpackWorldY(long blockIndex, int minY) {
        return (((int) (blockIndex >> 32) >>> 16) & 0xFFFF) + minY;
    }

    public static int unpackBlockIndex(long blockIndex) {
        return (int) blockIndex;
    }

    public static int computeMaxCycles(int minVeins, int additionalVeins, Random random) {
        return minVeins + (additionalVeins == 0 ? 0 : random.nextInt(additionalVeins + 1));
    }

    public static int computeVeinCenterCoord(int gridCoord, int gridSizeBlocks, boolean centerOfChunk,
                                             boolean isVein, Random random) {
        int offset = (centerOfChunk && isVein) ? gridSizeBlocks / 2 : random.nextInt(gridSizeBlocks);
        return gridCoord * gridSizeBlocks + offset;
    }

    /** Computes {@code [minimumHeight, maximumHeight]} for vein placement, or {@code null} when empty. */
    public static int[] computeVeinHeightRange(int minLimit, int maxLimit, int topHeightOffset,
                                               int maxBottomHeight, int minY) {
        int maximumHeight = Math.min(maxBottomHeight, maxLimit - topHeightOffset);
        int minimumHeight = Math.max(minY + 3, minLimit);
        if (minimumHeight >= maximumHeight) {
            return null;
        }
        return new int[] { minimumHeight, maximumHeight };
    }

    public static int compareDepositPriorityDesc(int p1, String name1, int p2, String name2) {
        int cmp = Integer.compare(p2, p1);
        if (cmp != 0) {
            return cmp;
        }
        return name1.compareTo(name2);
    }

    public static boolean isDirectWriteSafe(int oldOpacity, int newOpacity, int oldLight, int newLight,
                                              boolean oldHasTe, boolean newHasTe) {
        return oldOpacity == newOpacity && oldLight == newLight && !oldHasTe && !newHasTe;
    }
}
