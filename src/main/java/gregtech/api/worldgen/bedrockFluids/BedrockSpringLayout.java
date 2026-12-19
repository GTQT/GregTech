package gregtech.api.worldgen.bedrockFluids;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import java.util.Random;

/**
 * Pure, {@code <clinit>}-free layout and sampling math for {@link BedrockFluidSpringGenerator}.
 */
public final class BedrockSpringLayout {

    public static final int VEIN_CHUNK_SIZE = 8;
    public static final int MIN_SPRINGS = 12;
    public static final int MAX_SPRINGS = 16;
    public static final int MAX_SPRING_DISTANCE = 7;
    public static final double SPRING_SIGMA = 3.0;

    private BedrockSpringLayout() {}

    public static boolean isCenterChunk(int chunkX, int chunkZ) {
        int veinX = Math.floorDiv(chunkX, VEIN_CHUNK_SIZE);
        int veinZ = Math.floorDiv(chunkZ, VEIN_CHUNK_SIZE);
        int centerChunkX = veinX * VEIN_CHUNK_SIZE + VEIN_CHUNK_SIZE / 2;
        int centerChunkZ = veinZ * VEIN_CHUNK_SIZE + VEIN_CHUNK_SIZE / 2;
        return chunkX == centerChunkX && chunkZ == centerChunkZ;
    }

    public static long springSeed(long worldSeed, int veinX, int veinZ) {
        return 31L * 31 * veinX + veinZ * 31L + Long.hashCode(worldSeed);
    }

    public static int sampleSpringCount(Random random) {
        return MIN_SPRINGS + random.nextInt(MAX_SPRINGS - MIN_SPRINGS + 1);
    }

    public static int sampleGaussianOffset(Random random) {
        int offset;
        do {
            offset = (int) Math.round(random.nextGaussian() * SPRING_SIGMA);
        } while (offset < -MAX_SPRING_DISTANCE || offset > MAX_SPRING_DISTANCE);
        return offset;
    }

    public static long[] generateUniqueOffsets(Random random, int count) {
        int side = MAX_SPRING_DISTANCE * 2 + 1;
        int maxCells = side * side;
        if (count < 0 || count > maxCells) {
            throw new IllegalArgumentException("Spring count out of range [0, " + maxCells + "]: " + count);
        }
        long[] offsets = new long[count];
        LongSet placed = new LongOpenHashSet(count);
        int index = 0;
        while (index < count) {
            int dx = sampleGaussianOffset(random);
            int dz = sampleGaussianOffset(random);
            long key = (long) dx << 32 | (dz & 0xFFFFFFFFL);
            if (placed.add(key)) {
                offsets[index++] = key;
            }
        }
        return offsets;
    }

    public static int unpackDx(long packed) {
        return (int) (packed >> 32);
    }

    public static int unpackDz(long packed) {
        return (int) packed;
    }
}
