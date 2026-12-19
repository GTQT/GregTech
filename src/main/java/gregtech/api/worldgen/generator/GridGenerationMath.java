package gregtech.api.worldgen.generator;

import java.util.Random;

/**
 * Pure, {@code <clinit>}-free math and packing helpers extracted from {@link CachedGridEntry}.
 */
public final class GridGenerationMath {

    /** Lean ore placement probability at the inner box surface. */
    public static final double LEAN_ORE_PROB_NEAR = 1.0 / 16.0;
    /** Lean ore placement probability at the outer box surface. */
    public static final double LEAN_ORE_PROB_FAR = 1.0 / 25.0;

    private GridGenerationMath() {}

    public static long packChunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    /**
     * Returns corner index {@code 0..3} for {@code (0,0), (15,0), (0,15), (15,15)} closest to the grid center.
     */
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

    /**
     * Computes {@code [minimumHeight, maximumHeight]} for vein placement, or {@code null} when empty.
     */
    public static int[] computeVeinHeightRange(int minLimit, int maxLimit, int topHeightOffset,
                                               int maxBottomHeight, int minY) {
        int maximumHeight = Math.min(maxBottomHeight, maxLimit - topHeightOffset);
        int minimumHeight = Math.max(minY + 3, minLimit);
        if (minimumHeight >= maximumHeight) {
            return null;
        }
        return new int[] { minimumHeight, maximumHeight };
    }

    public static boolean isChunkNearLeanShell(int veinX, int veinZ, int chunkBaseX, int chunkBaseZ,
                                               int outerHalfX, int outerHalfZ) {
        int dx = Math.abs(veinX - chunkBaseX);
        int dz = Math.abs(veinZ - chunkBaseZ);
        return dx <= outerHalfX + 16 && dz <= outerHalfZ + 16;
    }

    /**
     * Computes lean ore probability for non-negative axis distances from the vein center.
     * Returns {@code -1.0} when inside the inner box or when any outer half-extent is non-positive.
     */
    public static double computeLeanOreProbability(int ddx, int ddy, int ddz,
                                                   int outerHalfX, int outerHalfY, int outerHalfZ) {
        if (outerHalfX <= 0 || outerHalfY <= 0 || outerHalfZ <= 0) {
            return -1.0;
        }
        int innerHalfX = outerHalfX / 2;
        int innerHalfY = outerHalfY / 2;
        int innerHalfZ = outerHalfZ / 2;
        if (ddx <= innerHalfX && ddy <= innerHalfY && ddz <= innerHalfZ) {
            return -1.0;
        }
        double norm = Math.max(Math.max(ddx / (double) outerHalfX, ddy / (double) outerHalfY),
                ddz / (double) outerHalfZ);
        return LEAN_ORE_PROB_NEAR + (LEAN_ORE_PROB_FAR - LEAN_ORE_PROB_NEAR) * (2.0 * norm - 1.0);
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
