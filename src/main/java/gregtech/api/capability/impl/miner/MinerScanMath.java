package gregtech.api.capability.impl.miner;

/** Keep scan arithmetic and config parsing independent of Minecraft class initialization. */
public final class MinerScanMath {

    private static final int CHUNK_LENGTH = 16;
    private static final int MAX_BLOCK_META = 15;

    private MinerScanMath() {}

    /** Starts {@code radius / 16} chunks before the origin chunk without loading chunks. */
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

    /** Returns the block registry ID or {@code null} for a malformed spec. */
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

    /** Returns metadata in {@code [0, 15]} or {@code -1} for absent or invalid metadata. */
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

    public static boolean canMineThisTick(long timer, int speed) {
        return speed > 0 && timer % speed == 0L;
    }

    public static boolean shouldScanCell(int x, int z, int startX, int startZ, int radius) {
        long safeSpan = 2L * Math.max(0, radius);
        return x >= startX && z >= startZ && x <= (long) startX + safeSpan && z <= (long) startZ + safeSpan;
    }

    /** Wrap at {@link Integer#MAX_VALUE} to avoid stalling on one row. */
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

    /** Wrap at {@link Integer#MAX_VALUE} to avoid stalling on one layer. */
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

    public static int nextCursorY(int x, int y, int z, int startX, int startZ, int radius) {
        long safeSpan = 2L * Math.max(0, radius);
        boolean wrapZ = z > (long) startZ + safeSpan ||
                (z == Integer.MAX_VALUE && (x == Integer.MAX_VALUE || x > (long) startX + safeSpan));
        if (wrapZ) {
            return y <= 0 ? 0 : y - 1;
        }
        return y;
    }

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
