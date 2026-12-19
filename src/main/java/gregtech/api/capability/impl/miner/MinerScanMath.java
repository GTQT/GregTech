package gregtech.api.capability.impl.miner;

/**
 * Pure, side-independent math and parsing helpers for block miners.
 * Kept free of class initialization side effects and Minecraft/GregTech references.
 */
public final class MinerScanMath {

    private static final int CHUNK_LENGTH = 16;
    private static final int MAX_BLOCK_META = 15;

    private MinerScanMath() {}

    /**
     * Computes the starting block coordinate of the chunk offset {@code radius / 16} chunks below
     * the chunk containing {@code originBlockCoord}, without forcing chunk loads.
     */
    public static int chunkOriginCoord(int originBlockCoord, int radius) {
        int safeRadius = Math.max(0, radius);
        int originChunk = originBlockCoord >> 4;
        int chunkOffset = safeRadius / CHUNK_LENGTH;
        long startChunk = (long) originChunk - (long) chunkOffset;
        long minChunk = Integer.MIN_VALUE >> 4;
        if (startChunk < minChunk) {
            startChunk = minChunk;
        }
        return ((int) startChunk) << 4;
    }

    /**
     * Extracts the {@code domain:path} block registry ID from a miner replacement config string,
     * returning {@code null} when missing or malformed.
     */
    public static String parseBlockSpecId(String spec) {
        if (spec == null || spec.isEmpty()) {
            return null;
        }
        int firstColon = spec.indexOf(':');
        if (firstColon <= 0 || firstColon == spec.length() - 1) {
            return null;
        }
        int secondColon = spec.indexOf(':', firstColon + 1);
        int pathEnd = secondColon < 0 ? spec.length() : secondColon;
        if (pathEnd <= firstColon + 1) {
            return null;
        }
        return spec.substring(0, pathEnd);
    }

    /**
     * Extracts an optional block metadata value in {@code [0, 15]} from a {@code domain:path:meta} spec.
     * Returns {@code -1} when omitted, empty, non-numeric, or out of range.
     */
    public static int parseBlockSpecMeta(String spec) {
        if (spec == null || spec.isEmpty()) {
            return -1;
        }
        int firstColon = spec.indexOf(':');
        if (firstColon <= 0) {
            return -1;
        }
        int secondColon = spec.indexOf(':', firstColon + 1);
        if (secondColon <= firstColon + 1 || secondColon == spec.length() - 1) {
            return -1;
        }
        int thirdColon = spec.indexOf(':', secondColon + 1);
        String metaPart = thirdColon < 0 ? spec.substring(secondColon + 1) : spec.substring(secondColon + 1, thirdColon);
        if (metaPart.isEmpty()) {
            return -1;
        }
        try {
            int meta = Integer.parseInt(metaPart);
            return meta >= 0 && meta <= MAX_BLOCK_META ? meta : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /**
     * Returns whether a miner should mine a queued block on {@code timer} for {@code speed} ticks per block.
     */
    public static boolean canMineThisTick(long timer, int speed) {
        return speed > 0 && timer % speed == 0L;
    }

    /**
     * Returns whether {@code (x, z)} lies inside the square scan window starting at {@code (startX, startZ)}.
     */
    public static boolean shouldScanCell(int x, int z, int startX, int startZ, int radius) {
        long safeSpan = 2L * Math.max(0, radius);
        return x >= startX && z >= startZ && x <= (long) startX + safeSpan && z <= (long) startZ + safeSpan;
    }

    /**
     * Advances the X cursor one step matching {@link MinerLogic}'s scan order without {@code int} wraparound.
     * Wraps {@link Integer#MAX_VALUE} back to {@code startX} so scans never stall on a single row.
     */
    public static int nextCursorX(int x, int z, int startX, int startZ, int radius) {
        long safeSpan = 2L * Math.max(0, radius);
        if (z > (long) startZ + safeSpan) {
            return x;
        }
        if (x < Integer.MAX_VALUE && x <= (long) startX + safeSpan) {
            return x + 1;
        }
        return startX;
    }

    /**
     * Advances the Z cursor one step matching {@link MinerLogic}'s scan order without {@code int} wraparound.
     * Wraps {@link Integer#MAX_VALUE} back to {@code startZ} so scans never stall on a single layer.
     */
    public static int nextCursorZ(int x, int z, int startX, int startZ, int radius) {
        long safeSpan = 2L * Math.max(0, radius);
        if (z > (long) startZ + safeSpan) {
            return startZ;
        }
        if (x == Integer.MAX_VALUE || x > (long) startX + safeSpan) {
            return z < Integer.MAX_VALUE ? z + 1 : startZ;
        }
        return z;
    }

    /**
     * Advances the Y cursor one step matching {@link MinerLogic}'s scan order without {@code int} underflow.
     */
    public static int nextCursorY(int x, int y, int z, int startX, int startZ, int radius) {
        long safeSpan = 2L * Math.max(0, radius);
        boolean wrapZ = z > (long) startZ + safeSpan ||
                (z == Integer.MAX_VALUE && (x == Integer.MAX_VALUE || x > (long) startX + safeSpan));
        if (wrapZ) {
            return y <= 0 ? 0 : y - 1;
        }
        return y;
    }

    /**
     * Computes {@code base + base * bonus} clamped to {@code [0, Integer.MAX_VALUE]}.
     */
    public static int clampedDropCount(int base, int bonus) {
        if (base <= 0) {
            return 0;
        }
        if (bonus <= 0) {
            return base;
        }
        long total = (long) base + (long) base * (long) bonus;
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }
}
