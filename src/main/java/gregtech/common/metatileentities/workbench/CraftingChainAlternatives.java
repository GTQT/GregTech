package gregtech.common.metatileentities.workbench;

import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainStep;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static gregtech.common.metatileentities.workbench.CraftingRecipeLogic.MAX_SHIFT_CRAFT;

/** Bounded alternatives for both the missing-item preview and an actual crafting round. */
final class CraftingChainAlternatives {

    private CraftingChainAlternatives() {}

    /** Only a null result requests a different plan. Rejected output or a failed commit is terminal. */
    static <T> @Nullable T tryReduced(List<ChainStep> steps, InventoryCrafting target, Function<List<ChainStep>, T> retry) {
        if (steps.isEmpty()) return null;
        int n = steps.size();
        long budget = MAX_SHIFT_CRAFT;
        boolean nested = false;
        for (ChainStep step : steps) {
            budget -= step.count;
            nested |= step.depth > 0;
        }
        if (n <= 9 && budget > 0) {
            long fullCost = MAX_SHIFT_CRAFT - budget;
            var tried = new LongOpenHashSet();
            int[] counts = new int[n];
            // Give each branch a chance before enumerating combinations of the first few batches.
            for (int variant = 0; variant < 2 * n + MAX_SHIFT_CRAFT && budget > 0; variant++) {
                int digits = variant < 2 * n ? 0 : variant - 2 * n + 1;
                for (int i = 0; i < n; i++) {
                    ChainStep step = steps.get(i);
                    int choices = step.hasConsumableDependencies ? 2 : step.count + 1;
                    int choice = digits % choices;
                    digits /= choices;
                    if (variant == i) choice = 1;
                    if (variant == n + i && choices > 2) choice = choices - 1;
                    counts[i] = choice == 0 ? step.count : choice == 1 ? 0 : choices - choice;
                }
                if (digits != 0) break;
                pruneUnused(steps, counts, target);
                int work = 0;
                long key = 0;
                boolean rootsOnly = nested;
                for (int i = 0; i < n; i++) {
                    work += counts[i];
                    // At most nine counts, each smaller than the 64-step budget.
                    key = (key << 6) | counts[i];
                    if (counts[i] != (steps.get(i).depth == 0 ? steps.get(i).count : 0)) rootsOnly = false;
                }
                if (work == 0 || work > budget || work == fullCost || !tried.add(key)) continue;
                if (rootsOnly) nested = false;
                budget -= work;
                var remaining = new ArrayList<ChainStep>(n);
                for (int i = 0; i < n; i++) {
                    if (counts[i] > 0) remaining.add(partialBatch(steps.get(i), counts[i]));
                }
                T result = retry.apply(remaining);
                if (result != null) return result;
            }
        }
        // Preserve the direct-input fallback even for plans outside the combinatorial search bound.
        if (nested) {
            var direct = new ArrayList<ChainStep>();
            for (ChainStep step : steps) {
                if (step.depth == 0) direct.add(step);
            }
            if (!direct.isEmpty()) return retry.apply(direct);
        }
        return null;
    }

    /** Post-order makes the next shallower node the parent. Surplus and tools can also feed a later branch. */
    private static void pruneUnused(List<ChainStep> steps, int[] counts, InventoryCrafting target) {
        for (int i = steps.size() - 2; i >= 0; i--) {
            ChainStep step = steps.get(i);
            if (counts[i] == 0 || step.depth == 0) continue;
            int parent = i + 1;
            while (parent < steps.size() && steps.get(parent).depth >= step.depth) parent++;
            if (parent < steps.size() && counts[parent] == 0 &&
                    !neededLater(step.recipe.getRecipeResult(), steps, counts, parent + 1, target)) {
                counts[i] = 0;
            }
        }
    }

    private static boolean neededLater(ItemStack output, List<ChainStep> steps, int[] counts, int start,
                                       InventoryCrafting target) {
        for (int i = start; i <= steps.size(); i++) {
            if (i < steps.size() && counts[i] == 0) continue;
            for (int slot = 0; slot < 9; slot++) {
                ItemStack input = i == steps.size() ? target.getStackInSlot(slot) :
                        steps.get(i).recipe.getCraftingMatrixSlot(slot);
                if (CraftingChainSolver.ITEM_STRATEGY.equals(output, input)) return true;
            }
        }
        return false;
    }

    static ChainStep partialBatch(ChainStep step, int count) {
        if (count == step.count) return step;
        var partial = new ChainStep(step.recipe, step.matchedRecipe, count);
        partial.depth = step.depth;
        partial.hasDependencies = step.hasDependencies;
        partial.hasConsumableDependencies = step.hasConsumableDependencies;
        return partial;
    }
}
