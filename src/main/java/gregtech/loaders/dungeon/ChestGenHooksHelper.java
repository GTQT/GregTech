package gregtech.loaders.dungeon;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Random;
import java.util.Set;

final class ChestGenHooksHelper {

    private ChestGenHooksHelper() {}

    static boolean isValidLootEntry(boolean hasTable, boolean stackMissingOrEmpty, boolean hasRegistryName,
                                    int minAmount, int maxAmount, int weight) {
        return hasTable && !stackMissingOrEmpty && hasRegistryName &&
                weight > 0 && minAmount >= 0 && maxAmount >= minAmount;
    }

    static boolean isValidRollAddition(boolean hasTable, int minAdd, int maxAdd) {
        return hasTable && minAdd >= 0 && maxAdd >= minAdd;
    }

    static float @NotNull [] mergeRollBounds(float baseMin, float baseMax, float addMin, float addMax) {
        return new float[] { baseMin + addMin, baseMax + addMax };
    }

    static @NotNull String formatEntryName(int stackHash, @NotNull String modid, int weight,
                                           int minAmount, int maxAmount) {
        int hashCode = Objects.hash(stackHash, modid, weight, minAmount, maxAmount);
        return String.format("#%s:loot_%s", modid, hashCode);
    }

    static @NotNull String resolveUniqueEntryName(@NotNull String baseName, @Nullable Set<String> existingNames) {
        if (existingNames == null || !existingNames.contains(baseName)) {
            return baseName;
        }
        int suffix = existingNames.size();
        String candidate = baseName + "_" + suffix;
        while (existingNames.contains(candidate)) {
            suffix++;
            candidate = baseName + "_" + suffix;
        }
        return candidate;
    }

    static int rollStackSize(@NotNull Random random, int minAmount, int maxAmount, int stackLimit) {
        if (minAmount < 0 || maxAmount < minAmount) {
            throw new IllegalArgumentException("Invalid loot amount range: " + minAmount + ".." + maxAmount);
        }
        if (stackLimit <= 0) {
            return 0;
        }
        if (minAmount == maxAmount) {
            return Math.min(minAmount, stackLimit);
        }
        long choices = (long) maxAmount - minAmount + 1L;
        int offset = choices > Integer.MAX_VALUE ? (random.nextInt() & Integer.MAX_VALUE) :
                random.nextInt((int) choices);
        long rolled = (long) minAmount + offset;
        return (int) Math.min(rolled, stackLimit);
    }
}
