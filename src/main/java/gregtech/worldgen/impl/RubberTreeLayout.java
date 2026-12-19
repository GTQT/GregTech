package gregtech.worldgen.impl;

import net.minecraft.util.EnumFacing;

import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

/**
 * Pure, {@code <clinit>}-free layout and selection helpers for rubber tree generation.
 */
public final class RubberTreeLayout {

    private RubberTreeLayout() {}

    public static boolean fitsVertically(int posY, int requiredAbove, int maxWorldHeight) {
        return posY > 1 && (long) posY + requiredAbove < maxWorldHeight;
    }

    public static int clearanceRadius(int y, int posY, int leafStartY) {
        if (y == posY) {
            return 0;
        }
        if (y < leafStartY) {
            return 1;
        }
        return 2;
    }

    public static boolean shouldPlaceLeavesAtHeight(int trunkHeight, int cHeight) {
        return trunkHeight < 4 || (trunkHeight < 7 && cHeight > 1) || cHeight > 2;
    }

    public static boolean shouldPlaceSmallLeaf(int dx, int dz, int chance, Random rand) {
        return dx <= 1 && dz <= 1 || dx <= 1 && rand.nextInt(chance) == 0 || dz <= 1 && rand.nextInt(chance) == 0;
    }

    public static int bigLeafLayerRadius(int leafLayers, int layer) {
        return 1 + (leafLayers - layer);
    }

    public static boolean shouldPlaceBigLeaf(int dx, int dz, int currentRadius, Random rand) {
        int manhattanDist = Math.abs(dx) + Math.abs(dz);
        if (manhattanDist > currentRadius + 1) {
            return false;
        }
        return manhattanDist != currentRadius + 1 || rand.nextFloat() >= 0.5f;
    }

    /**
     * Returns a freshly cloned and shuffled copy of {@link EnumFacing#HORIZONTALS} without mutating the global array.
     */
    public static EnumFacing[] shuffledHorizontals(Random rand) {
        EnumFacing[] copy = EnumFacing.HORIZONTALS.clone();
        Collections.shuffle(Arrays.asList(copy), rand);
        return copy;
    }

    public static int computeRubberTreeAmount(boolean isSwamp, boolean isForestOrJungle,
                                              double rateIncrease, Random rand) {
        int amount = 0;
        if (isSwamp) {
            amount += rand.nextInt(10) + 5;
        }
        if (isForestOrJungle) {
            amount += rand.nextInt(5) + 1;
        }
        return (int) (amount * rateIncrease / 2);
    }
}
