package gregtech.loaders.recipe.handlers;

import org.jetbrains.annotations.NotNull;

final class OnceToolRecipeHelper {

    static final int MAX_OUTPUT_SLOTS = 9;
    static final int DEFAULT_MAX_STACK_SIZE = 64;

    private OnceToolRecipeHelper() {}

    static int computeToolOutputCount(int maxCraftingDurability, int cost) {
        if (cost <= 0 || maxCraftingDurability < cost) {
            return 0;
        }
        return maxCraftingDurability / cost;
    }

    static int @NotNull [] splitStackCounts(int totalCount, int maxStackSize) {
        if (totalCount <= 0 || maxStackSize <= 0) {
            return new int[0];
        }
        int fullStacks = totalCount / maxStackSize;
        int remainder = totalCount % maxStackSize;
        int length = remainder > 0 ? fullStacks + 1 : fullStacks;
        int[] chunks = new int[length];
        for (int i = 0; i < fullStacks; i++) {
            chunks[i] = maxStackSize;
        }
        if (remainder > 0) {
            chunks[fullStacks] = remainder;
        }
        return chunks;
    }

    static boolean fitsOutputLimit(int stackCount) {
        return stackCount > 0 && stackCount < MAX_OUTPUT_SLOTS;
    }
}
