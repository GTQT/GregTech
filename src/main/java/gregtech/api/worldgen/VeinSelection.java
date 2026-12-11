package gregtech.api.worldgen;

import java.util.Random;

public final class VeinSelection {

    private VeinSelection() {}

    public static int query(long worldSeed, int x, int z) {
        // Match 1.12.2 Chunk#getRandomWithSeed exactly, including the intentional int overflow in each term.
        // Fetching a chunk just for its coordinates can synchronously generate distant terrain.
        long seed = worldSeed + (long) (x * x * 4987142) + (long) (x * 5947611) +
                (long) (z * z) * 4392871L + (long) (z * 389711);
        return new Random(seed ^ 90210L).nextInt();
    }

    public static int effectiveWeight(int weight, int modifier) {
        return Math.toIntExact(Math.max(0L, (long) weight + modifier));
    }
}
